package de.velwebsolutions.mildcrowd.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goterl.lazysodium.SodiumAndroid
import de.velwebsolutions.mildcrowd.chat.core.AndroidSodium
import de.velwebsolutions.mildcrowd.chat.di.ChatModule
import de.velwebsolutions.mildcrowd.chatcrypto.SodiumConstants.AEAD_XCHACHA20POLY1305_IETF_KEYBYTES
import de.velwebsolutions.mildcrowd.chatcrypto.SodiumConstants.AEAD_XCHACHA20POLY1305_IETF_NPUBBYTES
import de.velwebsolutions.mildcrowd.chatcrypto.SodiumConstants.PWHASH_MEMLIMIT_MIN
import de.velwebsolutions.mildcrowd.chatcrypto.SodiumConstants.PWHASH_OPSLIMIT_MIN
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real libsodium binding on a device: lazysodium-android with JNA's native dispatch, as the chat creates it when it
 * opens for the first time ([ChatModule.crypto]). The unit tests replace it with lazysodium-java on the JVM, so only
 * this test sees a missing native library, an unregistered function or a wrong `size_t` on Android.
 *
 * Try it: `./gradlew :feature:chat:connectedDebugAndroidTest` with an emulator or device attached (CI: emulator job).
 */
@RunWith(AndroidJUnit4::class)
class SodiumOnDeviceTest {
    @Test
    fun theChatsCryptoCoreStartsOnTheDevice() {
        assertNotNull(ChatModule.crypto())
    }

    @Test
    fun everyCallOfTheChatWorksOnTheDevice() {
        val sodium = AndroidSodium(SodiumAndroid())
        val message = "Hallo Mildcrowd".toByteArray()

        val bytes = sodium.randomBytes(32)
        assertEquals(32, bytes.size)
        assertTrue(sodium.memcmp(bytes, bytes.copyOf()))
        assertArrayEquals(bytes, sodium.fromBase64(sodium.toBase64(bytes)))

        val key = sodium.randomBytes(AEAD_XCHACHA20POLY1305_IETF_KEYBYTES)
        val nonce = sodium.randomBytes(AEAD_XCHACHA20POLY1305_IETF_NPUBBYTES)
        val sealed = sodium.aeadEncrypt(message, byteArrayOf(1), nonce, key)
        assertArrayEquals(message, sodium.aeadDecrypt(sealed, byteArrayOf(1), nonce, key))

        val box = sodium.boxKeyPair()
        assertArrayEquals(box.publicKey, sodium.scalarMultBase(box.secretKey))
        assertArrayEquals(message, sodium.boxSealOpen(sodium.boxSeal(message, box.publicKey), box.publicKey, box.secretKey))

        val sign = sodium.signKeyPair()
        assertTrue(sodium.signVerifyDetached(sodium.signDetached(message, sign.secretKey), message, sign.publicKey))
        assertArrayEquals(sign.publicKey, sodium.signEd25519SecretKeyToPublicKey(sign.secretKey))

        assertEquals(32, sodium.genericHash(message, 32).size)
        val salt = sodium.randomBytes(16)
        assertEquals(32, sodium.pwhashArgon2id(32, message, salt, PWHASH_OPSLIMIT_MIN, PWHASH_MEMLIMIT_MIN)?.size)
    }
}
