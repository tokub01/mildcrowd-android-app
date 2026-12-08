package de.velwebsolutions.mildcrowd.core

import de.velwebsolutions.mildcrowd.core.diagnostics.ClientErrorReporter
import de.velwebsolutions.mildcrowd.core.diagnostics.ClientErrors
import de.velwebsolutions.mildcrowd.core.diagnostics.DeviceInfo
import de.velwebsolutions.mildcrowd.core.network.ApiError
import de.velwebsolutions.mildcrowd.testing.StubTransport
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The error reports of the test builds: what they send, when, and what they leave out. */
@RunWith(RobolectricTestRunner::class)
class ClientErrorsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val stub = StubTransport(StubTransport.Stub("POST", "client-errors", 204, ""))
    private val device = DeviceInfo("1.0.0 (7)", "Android 16 (API 36)", "Google Pixel 9")
    private val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

    private fun reporter(folder: File = temp.root, transport: StubTransport = stub) =
        ClientErrorReporter(transport.client.okHttp, transport.client.url("client-errors"), device, folder, UnconfinedTestDispatcher())

    private fun sent() = stub.requests.filter { it.path == "client-errors" }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        ClientErrors.reporter = null
    }

    @Test
    fun `reports a caught error with its own frame and the device but nothing else`() {
        reporter().report(IllegalStateException("Key was already used"))

        val body = stub.lastBody("client-errors")!!.jsonObject
        assertEquals("android", body["platform"]!!.jsonPrimitive.content)
        assertEquals("error", body["kind"]!!.jsonPrimitive.content)
        assertEquals("java.lang.IllegalStateException", body["type"]!!.jsonPrimitive.content)
        assertEquals("Key was already used", body["message"]!!.jsonPrimitive.content)
        assertTrue(body["location"]!!.jsonPrimitive.content.startsWith("ClientErrorsTest.kt:"))
        assertTrue(body["stacktrace"]!!.jsonPrimitive.content.contains("ClientErrorsTest"))
        assertEquals("1.0.0 (7)", body["app_version"]!!.jsonPrimitive.content)
        assertEquals("Android 16 (API 36)", body["os_version"]!!.jsonPrimitive.content)
        assertEquals("Google Pixel 9", body["device"]!!.jsonPrimitive.content)
        assertEquals(9, body.size)
    }

    @Test
    fun `finds the own frame in a cause and leaves out what the error does not have`() {
        val foreign = RuntimeException().apply { stackTrace = arrayOf(StackTraceElement("androidx.compose.Foo", "bar", "Foo.kt", 3)) }
        reporter().report(foreign)
        val withoutFrame = stub.lastBody("client-errors")!!.jsonObject
        assertEquals(JsonNull, withoutFrame["message"])
        assertEquals(JsonNull, withoutFrame["location"])

        val wrapped = RuntimeException("outer", IllegalArgumentException("inner")).apply { stackTrace = foreign.stackTrace }
        reporter().report(wrapped)
        assertTrue(stub.lastBody("client-errors")!!.jsonObject["location"]!!.jsonPrimitive.content.startsWith("ClientErrorsTest.kt:"))
    }

    @Test
    fun `keeps a crash for the next start and deletes it once sent`() = runTest {
        val folder = File(temp.root, "client-errors")
        val reporter = reporter(folder)
        reporter.keep(IllegalStateException("one"))
        reporter.keep(IllegalStateException("two"))
        assertEquals(2, folder.listFiles()!!.size)
        assertTrue(sent().isEmpty())

        reporter.sendKept()

        assertEquals(listOf("one", "two"), sent().map { it.body!!.substringAfter("\"message\":\"").substringBefore('"') })
        assertTrue(sent().all { it.body!!.contains("\"kind\":\"crash\"") })
        assertEquals(0, folder.listFiles()!!.size)
    }

    @Test
    fun `without a connection the crash waits for the start after`() = runTest {
        val offline = StubTransport()
        val reporter = reporter(transport = offline)
        reporter.keep(IllegalStateException("one"))

        reporter.sendKept()

        assertEquals(1, offline.requests.size)
        assertEquals(1, temp.root.listFiles()!!.size)
    }

    @Test
    fun `nothing kept nothing sent`() = runTest {
        reporter(File(temp.root, "missing")).sendKept()
        assertTrue(sent().isEmpty())
    }

    @Test
    fun `the crash handler keeps the crash and hands it on to the system`() {
        var handedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, error -> handedOn = error }
        val folder = File(temp.root, "crashes")
        reporter(folder).install()
        val crash = IllegalStateException("boom")

        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), crash)

        assertSame(crash, handedOn)
        assertEquals(1, folder.listFiles()!!.size)
    }

    @Test
    fun `the crash handler also works without a handler before it and survives a folder it cannot write`() {
        Thread.setDefaultUncaughtExceptionHandler(null)
        val blocked = temp.newFile("not-a-folder")
        reporter(blocked).install()

        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), IllegalStateException("boom"))

        assertTrue(blocked.isFile)
    }

    @Test
    fun `caught reports only faults of the app and only once started`() {
        ClientErrors.caught(IllegalStateException("before start"))
        ClientErrors.reporter = reporter()

        ClientErrors.caught(ApiError.NotFound)
        ClientErrors.caught(IOException("offline"))
        ClientErrors.caught(CancellationException("left the screen"))
        assertTrue(sent().isEmpty())

        ClientErrors.caught(IllegalStateException("fault"))
        assertEquals(1, sent().size)
    }

    @Test
    fun `starts only in the test builds`() {
        val context = RuntimeEnvironment.getApplication()

        ClientErrors.start(context, enabled = false, api = stub.client, appVersion = "1.0.0 (7)")
        assertNull(ClientErrors.reporter)

        ClientErrors.start(context, enabled = true, api = stub.client, appVersion = "1.0.0 (7)")
        assertNotNull(ClientErrors.reporter)
    }
}
