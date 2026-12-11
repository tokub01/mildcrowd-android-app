package de.velwebsolutions.mildcrowd.staff.api

import de.velwebsolutions.mildcrowd.core.network.MildcrowdInstant
import kotlinx.serialization.Serializable

/**
 * One entry of „Interessenten“ (`GET staff/admin/interested`, InterestedResource): an address from the start list with
 * its app, store account and what has happened to it.
 */
@Serializable
data class InterestedEntry(
    val id: Int,
    val email: String,
    /** Signed up to test an app (with a known app). */
    val tester: Boolean = false,
    /** "ios" or "android"; null for news only. */
    val platform: String? = null,
    val platformLabel: String? = null,
    val storeEmail: String? = null,
    val group: String? = null,
    val createdAt: MildcrowdInstant? = null,
    val confirmedAt: MildcrowdInstant? = null,
    val invitedAt: MildcrowdInstant? = null,
    /** The address is on the list „Kostenloser Zugang“. */
    val free: Boolean = false,
    /** The account with this address, if there is one. */
    val username: String? = null,
    /** Confirmed with an app: „Freischalten“ is possible (InviteTester's rule). */
    val canInvite: Boolean = false
) {
    /** What „Store-Adresse kopieren“ puts on the clipboard: the store account, or the address without one. */
    val addressToCopy: String get() = storeEmail ?: email
}

/** One view of the list („Möchten testen“, „Eingeladen“, …) with its count. */
@Serializable
data class InterestedFilter(val value: String, val label: String, val count: Int = 0)

/** A page of 50 entries with the views and the links to App Store Connect and the Play Console. */
@Serializable
data class InterestedPage(val data: List<InterestedEntry>, val meta: Meta = Meta()) {
    @Serializable
    data class Meta(
        val currentPage: Int = 1,
        val lastPage: Int = 1,
        val views: List<InterestedFilter> = emptyList(),
        val testflightUrl: String? = null,
        val playConsoleUrl: String? = null
    )

    val hasMore: Boolean get() = meta.currentPage < meta.lastPage
}

/** „Bearbeiten“: app ("ios", "android" or null for news only) and store account (null for none). */
@Serializable
data class InterestedInput(val platform: String?, val storeEmail: String?)

/** `POST staff/admin/interested/{id}/free`. */
@Serializable
data class FreeAccessInput(val free: Boolean)
