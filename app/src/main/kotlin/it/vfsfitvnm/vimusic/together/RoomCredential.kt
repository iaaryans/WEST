package it.vfsfitvnm.vimusic.together

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Short-lived membership recovery for a single production room. */
internal object RoomCredential {
    private const val alias = "west.together.member.v1"
    private const val provider = "AndroidKeyStore"
    private const val cipherName = "AES/GCM/NoPadding"

    private fun storedKey() = KeyStore.getInstance(provider).apply { load(null) }
        .getKey(alias, null) as? SecretKey

    fun seal(member: JSONObject): String? {
        if (Build.VERSION.SDK_INT < 23) return null
        return runCatching {
            val key = storedKey() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, provider).run {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
            val cipher = Cipher.getInstance(cipherName).apply { init(Cipher.ENCRYPT_MODE, key) }
            val bytes = cipher.doFinal(member.toString().toByteArray(Charsets.UTF_8))
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun open(encryptedMember: String): JSONObject {
        require(Build.VERSION.SDK_INT >= 23)
        val parts = encryptedMember.split('.', limit = 2)
        require(parts.size == 2)
        val cipher = Cipher.getInstance(cipherName)
        cipher.init(Cipher.DECRYPT_MODE, requireNotNull(storedKey()), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        return JSONObject(String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8))
    }
}
