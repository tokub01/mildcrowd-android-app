package de.velwebsolutions.mildcrowd.core.diagnostics

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Sends error reports to `POST /api/v1/client-errors` ([ClientErrors]). A crash ends the process, so the crash handler
 * only writes the report into [folder]; [sendKept] sends it on the next start and deletes it once the server answered
 * (a refusal too: it would be refused again). Without a connection the file waits for the start after. Sending never
 * reports a failure of its own.
 */
class ClientErrorReporter(
    private val client: OkHttpClient,
    private val url: HttpUrl,
    private val device: DeviceInfo,
    private val folder: File,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + io)

    /** Keeps every uncaught exception before the system's handler ends the app, and sends the ones of earlier runs. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { keep(error) }
            previous?.uncaughtException(thread, error)
        }
        scope.launch { sendKept() }
    }

    /** Sends a caught error right away. */
    fun report(error: Throwable) {
        val body = body(error, "error")
        scope.launch { post(body) }
    }

    /** Writes a crash for the next start. */
    internal fun keep(error: Throwable) {
        folder.mkdirs()
        File(folder, "${System.currentTimeMillis()}-${System.nanoTime()}.json").writeText(body(error, "crash"))
    }

    /** Sends the kept crashes, oldest first. */
    internal suspend fun sendKept() {
        folder.listFiles().orEmpty().sortedBy { it.name }.forEach { if (post(it.readText())) it.delete() }
    }

    /** Whether the server answered; false without a connection. */
    private suspend fun post(body: String): Boolean = withContext(io) {
        val request = Request.Builder().url(url).header("Accept", "application/json").post(body.toRequestBody(JSON)).build()
        runCatching { client.newCall(request).execute().close() }.isSuccess
    }

    /** The report as the server takes it; texts cut to its limits. */
    internal fun body(error: Throwable, kind: String): String = buildJsonObject {
        put("platform", "android")
        put("kind", kind)
        put("type", error.javaClass.name.take(TYPE_LENGTH))
        put("message", error.message?.take(MESSAGE_LENGTH))
        put("location", location(error))
        put("stacktrace", error.stackTraceToString().take(TRACE_LENGTH))
        put("app_version", device.appVersion)
        put("os_version", device.osVersion)
        put("device", device.model)
    }.toString()

    /** The first frame of Mildcrowd's own code in the error or its causes, like „ChatAttachments.kt:89“. */
    private fun location(error: Throwable): String? = generateSequence(error) { it.cause }
        .flatMap { it.stackTrace.asSequence() }
        .firstOrNull { it.className.startsWith(OWN_CODE) }
        ?.let { "${it.fileName}:${it.lineNumber}" }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val OWN_CODE = "de.velwebsolutions.mildcrowd"
        const val TYPE_LENGTH = 200
        const val MESSAGE_LENGTH = 2000
        const val TRACE_LENGTH = 30000
    }
}
