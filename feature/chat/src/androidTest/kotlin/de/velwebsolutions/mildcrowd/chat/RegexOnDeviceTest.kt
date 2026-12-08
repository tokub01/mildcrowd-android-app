package de.velwebsolutions.mildcrowd.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.velwebsolutions.mildcrowd.chat.core.ChatSpam
import de.velwebsolutions.mildcrowd.chatcrypto.MessagePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * The chat's patterns on Android's ICU regex: the unit tests run the JDK's, which accepts what ICU refuses (the `(?U)`
 * flag made every chat crash on opening, 08.12.2026). Loading [MessagePayload] and [ChatSpam] compiles all their
 * patterns; the white space of JavaScript's `\s` (Unicode spaces, the byte order mark) reads the same as on the JVM.
 *
 * Try it: `./gradlew :feature:chat:connectedDebugAndroidTest` with an emulator or device attached (CI: emulator job).
 */
@RunWith(AndroidJUnit4::class)
class RegexOnDeviceTest {
    @Test
    fun aReplyCollapsesUnicodeWhiteSpaceOnTheDevice() {
        val reply = MessagePayload.replyTo("s", "1", Instant.EPOCH, " Hallo  Welt﻿! ", emptyList(), viewOnce = false)

        assertEquals("Hallo Welt !", reply.excerpt)
    }

    @Test
    fun theSpamChecksWorkOnTheDevice() {
        assertTrue(ChatSpam.isShouting("DAS　IST VIEL ZU LAUT HIER"))
        assertTrue(ChatSpam.isRepetitive("ja ja ja ja"))
        assertFalse(ChatSpam.isRepetitive("1 2 3 4 5 6 7 8 9 1 2 3 4"))
    }
}
