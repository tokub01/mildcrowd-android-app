package de.velwebsolutions.mildcrowd.core.diagnostics

import android.content.Context
import android.os.Build
import de.velwebsolutions.mildcrowd.core.network.ApiClient
import de.velwebsolutions.mildcrowd.core.network.ApiError
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Error reports of the test builds (staging and Google Play testing; web docs/mildcrowd-operations.md, „Error reports
 * of the test builds“): crashes and unexpected errors go to the staging server, which lists them in Admin → Fehler and
 * logs them to Nightwatch. Only builds with `CLIENT_ERRORS` start it; in the store build for production [caught] does
 * nothing, since the privacy policy there describes no such reports.
 */
object ClientErrors {
    /** Where the crashes of a run wait for the next start. */
    const val FOLDER = "client-errors"

    @Volatile
    internal var reporter: ClientErrorReporter? = null

    /**
     * Starts reporting when [enabled]: crashes from now on are kept and sent on the next start, the ones of earlier runs
     * are sent now. [appVersion] like „1.0.0 (263421712)“.
     */
    fun start(context: Context, enabled: Boolean, api: ApiClient, appVersion: String) {
        if (!enabled) return
        val device = DeviceInfo(
            appVersion = appVersion,
            osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            model = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
        reporter = ClientErrorReporter(api.okHttp, api.url("client-errors"), device, File(context.filesDir, FOLDER)).also { it.install() }
    }

    /**
     * An error a screen only shows as a general message („Keine Verbindung“, „Da ist etwas schiefgegangen“). A missing
     * connection, a cancelled call or an answer of the server is no error of the app, so only the rest is reported.
     */
    fun caught(error: Throwable) {
        if (error is ApiError || error is IOException || error is CancellationException) return
        reporter?.report(error)
    }
}

/** What a report says about the build and the phone: no account, no content. */
data class DeviceInfo(val appVersion: String, val osVersion: String, val model: String)
