package br.com.lumen.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DeviceConfiguration(
    val ip: String,
    val deviceId: String,
    val localKey: String
)

/**
 * Stores the device profile as AES-GCM ciphertext. The wrapping key is generated
 * and kept by Android Keystore; it is never serialized or uploaded.
 */
class SecureDeviceStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun save(configuration: DeviceConfiguration) {
        require(configuration.ip.isNotBlank()) { "Informe o IP da lâmpada." }
        require(configuration.deviceId.isNotBlank()) { "Informe o Device ID." }
        require(configuration.localKey.length == 16) { "A Local Key Tuya deve ter 16 caracteres." }

        val json = JSONObject()
            .put("ip", configuration.ip.trim())
            .put("deviceId", configuration.deviceId.trim())
            .put("localKey", configuration.localKey)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(json)
        val envelope = cipher.iv + encrypted
        val encoded = Base64.encodeToString(envelope, Base64.NO_WRAP)

        check(preferences.edit().putString(ENCRYPTED_PROFILE_KEY, encoded).commit()) {
            "Não foi possível salvar a configuração protegida."
        }
    }

    fun load(): DeviceConfiguration? {
        val encoded = preferences.getString(ENCRYPTED_PROFILE_KEY, null) ?: return null
        val envelope = Base64.decode(encoded, Base64.NO_WRAP)
        require(envelope.size >= IV_LENGTH + GCM_TAG_LENGTH_BYTES) {
            "O perfil salvo está incompleto. Salve a configuração novamente."
        }

        val iv = envelope.copyOfRange(0, IV_LENGTH)
        val ciphertext = envelope.copyOfRange(IV_LENGTH, envelope.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        )
        val json = JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        return DeviceConfiguration(
            ip = json.getString("ip"),
            deviceId = json.getString("deviceId"),
            localKey = json.getString("localKey")
        )
    }

    fun clear() {
        check(preferences.edit().remove(ENCRYPTED_PROFILE_KEY).commit()) {
            "Não foi possível apagar o perfil salvo."
        }
        val keyStore = java.security.KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "lumen_private_device_profile"
        const val ENCRYPTED_PROFILE_KEY = "encrypted_profile_v1"
        const val KEY_ALIAS = "lumen_device_profile_key_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val GCM_TAG_LENGTH_BITS = 128
        const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
    }
}
