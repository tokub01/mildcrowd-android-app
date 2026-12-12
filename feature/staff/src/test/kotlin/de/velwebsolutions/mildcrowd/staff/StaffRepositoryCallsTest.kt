package de.velwebsolutions.mildcrowd.staff

import de.velwebsolutions.mildcrowd.core.network.MildcrowdJson
import de.velwebsolutions.mildcrowd.staff.Fixtures.lastObject
import de.velwebsolutions.mildcrowd.staff.Fixtures.lastQuery
import de.velwebsolutions.mildcrowd.staff.api.ComplaintReview
import de.velwebsolutions.mildcrowd.staff.api.IdeaStatusInput
import de.velwebsolutions.mildcrowd.staff.api.InterestedInput
import de.velwebsolutions.mildcrowd.staff.api.NewBreach
import de.velwebsolutions.mildcrowd.staff.api.QueueFilter
import de.velwebsolutions.mildcrowd.staff.api.StatementOfReasons
import de.velwebsolutions.mildcrowd.testing.StubTransport.Stub
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every staff call goes to its route with the body and query the Laravel API expects. */
class StaffRepositoryCallsTest {
    /** `{"message": …, "data": <first element of the fixture's data list>}`. */
    private fun confirmedFirst(fixture: String, message: String = "OK."): String {
        val first = MildcrowdJson.verbatim.parseToJsonElement(fixture).jsonObject.getValue("data").jsonArray.first()
        return """{"message":"$message","data":$first}"""
    }

    private val mollie = """{"data":{"mollie":{"kind":"payment","payment":{"id":"tr_1","status":"paid"}},"error":null}}"""
    private val statement = StatementOfReasons("content_removed", "community_rules", "Regel 2", "Tatsachen", "Begründung")

    private fun field(body: JsonObject?, name: String) = (body?.get(name) as? JsonPrimitive)?.content

    @Test
    fun `case actions post their bodies`() = runTest {
        val confirmed = Fixtures.confirmed(Fixtures.caseDetail, "Gespeichert.")
        val (repository, transport) = Fixtures.repository(
            Stub("GET", "staff/moderation/cases", json = Fixtures.cases),
            Stub("POST", "staff/moderation/cases/2/assign", json = confirmed),
            Stub("POST", "staff/moderation/cases/2/decision", json = confirmed),
            Stub("POST", "staff/moderation/cases/2/escalate", json = confirmed),
            Stub("POST", "staff/moderation/cases/2/authority-report", json = confirmed),
            Stub("POST", "staff/moderation/cases/2/evidence/extend", json = confirmed),
            Stub("DELETE", "staff/moderation/cases/2/evidence", json = confirmed),
            Stub("DELETE", "staff/moderation/cases/2/quarantine", json = confirmed)
        )
        repository.cases(QueueFilter(status = "open", search = "  "))
        assertEquals(mapOf("status" to "open", "prioritaet" to "all", "page" to "1"), transport.lastQuery())
        repository.cases(QueueFilter(mine = true, search = "drop", source = "chat_report"), page = 2)
        assertEquals("1", transport.lastQuery()["meine"])
        assertEquals("drop", transport.lastQuery()["suche"])
        assertEquals("chat_report", transport.lastQuery()["art"])

        assertEquals("Gespeichert.", repository.assign(2, 7).message)
        assertEquals("7", field(transport.lastObject("staff/moderation/cases/2/assign"), "assigned_to"))
        repository.decide(2, statement)
        assertEquals("Regel 2", field(transport.lastObject("staff/moderation/cases/2/decision"), "rule_reference"))
        assertNull("no duration without a lock", transport.lastObject("staff/moderation/cases/2/decision")?.get("suspension_days"))
        repository.decide(2, statement.copy(outcome = "account_suspended", suspensionDays = 7))
        assertEquals("7", field(transport.lastObject("staff/moderation/cases/2/decision"), "suspension_days"))
        assertEquals("account_suspended", field(transport.lastObject("staff/moderation/cases/2/decision"), "outcome"))
        repository.escalate(2, "terror")
        assertEquals("terror", field(transport.lastObject("staff/moderation/cases/2/escalate"), "type"))
        repository.recordAuthorityReport(2, "LKA 1/26")
        assertEquals("LKA 1/26", field(transport.lastObject("staff/moderation/cases/2/authority-report"), "reference"))
        repository.extendEvidence(2)
        repository.deleteEvidence(2)
        repository.liftQuarantine(2)
        assertEquals(listOf("POST", "DELETE", "DELETE"), transport.requests.takeLast(3).map { it.request.method })
    }

    @Test
    fun `complaints, roles and locks`() = runTest {
        val (repository, transport) = Fixtures.repository(
            Stub("POST", "staff/moderation/complaints/1/review", json = Fixtures.confirmed(Fixtures.complaint, "Geprüft.")),
            Stub("PUT", "staff/moderation/roles/3", json = confirmedFirst(Fixtures.roles, "Rolle geändert.")),
            Stub("POST", "staff/moderation/suspensions/1/release", json = """{"message":"Freigegeben."}"""),
            Stub("POST", "staff/moderation/roles/3/email-confirmation", json = confirmedFirst(Fixtures.roles, "Bestätigt.")),
            Stub("POST", "staff/moderation/roles/3/password-link", json = confirmedFirst(Fixtures.roles, "Link gesendet.")),
            Stub("PUT", "staff/moderation/roles/3/password", json = confirmedFirst(Fixtures.roles, "Gesetzt.")),
            Stub("DELETE", "staff/moderation/roles/3/two-factor", json = confirmedFirst(Fixtures.roles, "2FA aus."))
        )
        assertEquals("Geprüft.", repository.review(1, "upheld", "Bleibt.", statement).message)
        assertEquals("Bleibt.", field(transport.lastObject("staff/moderation/complaints/1/review"), "explanation"))
        assertEquals("Rolle geändert.", repository.changeRole(3, "moderator").message)
        assertEquals("moderator", field(transport.lastObject("staff/moderation/roles/3"), "role"))
        assertEquals("Freigegeben.", repository.release(1))
        assertEquals("Bestätigt.", repository.confirmEmail(3).message)
        assertEquals(true, repository.confirmEmail(3).data.emailVerified)
        assertEquals("Link gesendet.", repository.sendPasswordLink(3).message)
        assertEquals("Gesetzt.", repository.setPassword(3, "geheim-123").message)
        assertEquals("geheim-123", field(transport.lastObject("staff/moderation/roles/3/password"), "password"))
        assertEquals("2FA aus.", repository.disableTwoFactor(3, "Antwort von der Konto-E-Mail").message)
        assertEquals("Antwort von der Konto-E-Mail", field(transport.lastObject("staff/moderation/roles/3/two-factor"), "check"))
    }

    @Test
    fun `a complaint review sends only the chosen branch`() {
        assertEquals(ComplaintReview("upheld", explanation = "Bleibt."), ComplaintReview.of("upheld", "Bleibt.", statement))
        val overturned = ComplaintReview.of("overturned", "ignored", statement)
        assertEquals("Begründung", overturned.explanation)
        assertEquals("content_removed", overturned.outcome)
        assertEquals("Tatsachen", overturned.facts)
        assertNull(overturned.suspensionDays)
        val lock = ComplaintReview.of("overturned", "ignored", statement.copy(outcome = "account_suspended", suspensionDays = 30))
        assertEquals(30, lock.suspensionDays)
        assertEquals(ComplaintReview(""), ComplaintReview.of("", "ignored", statement))
    }

    @Test
    fun `ideas, payments and Mollie`() = runTest {
        val payment = confirmedFirst(Fixtures.payments, "Abgeglichen.")
        val (repository, transport) = Fixtures.repository(
            Stub("GET", "ideas", json = Fixtures.ideas),
            Stub("PUT", "staff/admin/ideas/7/status", json = confirmedFirst(Fixtures.ideas, "Gespeichert.")),
            Stub("GET", "staff/admin/payments", json = Fixtures.payments),
            Stub("POST", "staff/admin/payments/2/check-payment", json = mollie),
            Stub("POST", "staff/admin/payments/2/check-customer", json = mollie),
            Stub("POST", "staff/admin/payments/mollie-search", json = mollie),
            Stub("POST", "staff/admin/payments/2/sync", json = payment),
            Stub("POST", "staff/admin/payments/2/refund", json = payment)
        )
        assertEquals(listOf(7, 8), repository.ideas("new", 2).data.map { it.id })
        assertEquals(mapOf("sort" to "new", "page" to "2"), transport.lastQuery())
        assertEquals("Gespeichert.", repository.setIdeaStatus(7, IdeaStatusInput("planned", "Bald.")).message)
        assertEquals("planned", field(transport.lastObject("staff/admin/ideas/7/status"), "status"))
        assertEquals("Bald.", field(transport.lastObject("staff/admin/ideas/7/status"), "reply"))
        repository.payments("", "", 1)
        assertNull(transport.lastQuery()["suche"])
        repository.payments("#12", "paid", 2)
        assertEquals(mapOf("suche" to "#12", "status" to "paid", "page" to "2"), transport.lastQuery())
        assertEquals("tr_1", repository.checkPayment(2).mollie?.payment?.id)
        assertEquals("paid", repository.checkCustomer(2).mollie?.payment?.status)
        repository.searchMollie("tr_1")
        assertEquals("tr_1", field(transport.lastObject("staff/admin/payments/mollie-search"), "q"))
        assertEquals("Abgeglichen.", repository.syncPayment(2).message)
        repository.refund(2, "5,00", "Doppelt bezahlt")
        assertEquals("5,00", field(transport.lastObject("staff/admin/payments/2/refund"), "amount"))
        assertEquals("Doppelt bezahlt", field(transport.lastObject("staff/admin/payments/2/refund"), "reason"))
    }

    @Test
    fun `breach steps and the system status`() = runTest {
        val stored = Fixtures.breachStore
        val (repository, transport) = Fixtures.repository(
            Stub("POST", "staff/admin/breaches", json = stored),
            Stub("POST", "staff/admin/breaches/1/authority-report", json = stored),
            Stub("POST", "staff/admin/breaches/1/people-notified", json = stored),
            Stub("POST", "staff/admin/breaches/1/notes", json = stored),
            Stub("POST", "staff/admin/breaches/1/close", json = stored),
            Stub("GET", "staff/admin/system", json = Fixtures.system),
            Stub("GET", "staff/admin/dashboard", json = Fixtures.dashboard),
            Stub("GET", "staff/admin/issues", json = Fixtures.issues),
            Stub("POST", "staff/admin/issues/12/resolve", json = confirmedFirst(Fixtures.issues)),
            Stub("POST", "staff/admin/issues/resolve-all", json = """{"message":"2 Einträge erledigt."}"""),
            Stub(
                "PUT",
                "staff/moderation/push",
                json = """{"message":"Pushes zur Moderation sind für dich aus.","data":{"moderation_push":false}}"""
            )
        )
        repository.recordBreach(NewBreach(title = "Panne"))
        repository.recordBreachReport(1, "BfDI 1/26")
        assertEquals("BfDI 1/26", field(transport.lastObject("staff/admin/breaches/1/authority-report"), "reference"))
        repository.recordPeopleNotified(1)
        repository.addBreachNote(1, "Nachtrag")
        assertEquals("Nachtrag", field(transport.lastObject("staff/admin/breaches/1/notes"), "note"))
        repository.closeBreach(1)
        assertEquals("database", repository.system().checks.first().key)
        repository.dashboard(90, "2026-09")
        assertEquals(mapOf("tage" to "90", "monat" to "2026-09"), transport.lastQuery())

        val issues = repository.issues(withResolved = false)
        assertEquals(mapOf("page" to "1"), transport.lastQuery())
        assertEquals(2, issues.meta.open)
        assertEquals(true, issues.hasMore)
        assertEquals("In der Play Console öffnen", issues.data.first().linkLabel)
        repository.issues(withResolved = true, page = 2)
        assertEquals(mapOf("erledigt" to "1", "page" to "2"), transport.lastQuery())
        repository.issues(withResolved = false, source = "android_app")
        assertEquals(mapOf("quelle" to "android_app", "page" to "1"), transport.lastQuery())
        assertEquals(12, repository.resolveIssue(12).id)
        assertEquals("2 Einträge erledigt.", repository.resolveAllIssues())
        val push = repository.setModerationPush(false)
        assertEquals("false", field(transport.lastObject("staff/moderation/push"), "enabled"))
        assertEquals(false, push.data.moderationPush)
    }

    @Test
    fun `the interested list reads, edits, unlocks, frees and deletes an entry`() = runTest {
        val entry = confirmedFirst(Fixtures.interested, "Gespeichert.")
        val (repository, transport) = Fixtures.repository(
            Stub("GET", "staff/admin/interested", json = Fixtures.interested),
            Stub("PATCH", "staff/admin/interested/7", json = entry),
            Stub("POST", "staff/admin/interested/7/invite", json = entry),
            Stub("POST", "staff/admin/interested/7/free", json = entry),
            Stub("DELETE", "staff/admin/interested/7", json = """{"message":"lena@example.tld ist von der Liste gelöscht."}""")
        )
        val page = repository.interested("test", "  ", 1)
        assertEquals(mapOf("ansicht" to "test", "page" to "1"), transport.lastQuery())
        assertEquals(3, page.meta.views.size)
        repository.interested("alle", " lena ", 2)
        assertEquals(mapOf("ansicht" to "alle", "suche" to "lena", "page" to "2"), transport.lastQuery())

        assertEquals(7, repository.updateInterested(7, InterestedInput("android", null)).id)
        val sent = transport.lastObject("staff/admin/interested/7")
        assertEquals("android", field(sent, "platform"))
        assertNull("no store account is left out; the server reads it as none", sent?.get("store_email"))
        assertEquals(7, repository.inviteInterested(7).id)
        assertEquals(7, repository.setInterestedFree(7, true).id)
        assertEquals("true", field(transport.lastObject("staff/admin/interested/7/free"), "free"))
        repository.setInterestedFree(7, false)
        assertEquals("false", field(transport.lastObject("staff/admin/interested/7/free"), "free"))
        assertEquals("lena@example.tld ist von der Liste gelöscht.", repository.deleteInterested(7))
    }
}
