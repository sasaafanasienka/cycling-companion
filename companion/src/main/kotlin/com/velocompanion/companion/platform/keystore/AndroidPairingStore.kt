package com.velocompanion.companion.platform.keystore

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.velocompanion.companion.pairing.PairingRecord
import com.velocompanion.companion.pairing.PairingStore
import com.velocompanion.companion.platform.PlatformCapabilities
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Хранилище пары на `AndroidKeyStore` (ADR-006, E01-REQ-46).
 *
 * На диск попадают только две вещи: метаданные записи (`deviceId`, `sessionId`,
 * дата, версия схемы) и **шифртекст** `pairingKey` вместе с IV. Сам ключ
 * обёрнут неэкспортируемым AES/GCM-ключом в `AndroidKeyStore` — извлечь его из
 * приложения нельзя, и в `SharedPreferences` открытых байтов нет ни в один
 * момент (INV-6).
 *
 * StrongBox — необязательный апгрейд (API 28+): если он недоступен, ключ просто
 * остаётся в TEE, и это не ошибка (ADR-006, AS-9). Нечитаемый блоб трактуется
 * как «пары нет»: приложение покажет «нужно сопряжение снова», а не упадёт.
 */
class AndroidPairingStore(
    context: Context,
    private val capabilities: PlatformCapabilities,
) : PairingStore {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun loadRecord(): PairingRecord? {
        val primary = prefs.getString(KEY_DEVICE_PRIMARY, null) ?: return null
        val companion = prefs.getString(KEY_DEVICE_COMPANION, null) ?: return null
        return try {
            val primaryId = Base64.getDecoder().decode(primary)
            val companionId = Base64.getDecoder().decode(companion)
            if (primaryId.size != PairingRecord.DEVICE_ID_BYTES ||
                companionId.size != PairingRecord.DEVICE_ID_BYTES
            ) {
                return null
            }
            PairingRecord(
                deviceIdPrimary = primaryId,
                deviceIdCompanion = companionId,
                sessionId = prefs.getLong(KEY_SESSION, 0L),
                pairedAtMillis = prefs.getLong(KEY_PAIRED_AT, 0L),
                schemaVersion = prefs.getInt(KEY_SCHEMA, PairingRecord.SCHEMA_VERSION),
                peerAddress = prefs.getString(KEY_PEER_ADDRESS, null),
            )
        } catch (malformed: IllegalArgumentException) {
            null
        }
    }

    override fun loadKey(): ByteArray? {
        val blob = prefs.getString(KEY_BLOB, null) ?: return null
        val iv = prefs.getString(KEY_IV, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                wrappingKey(),
                GCMParameterSpec(GCM_TAG_BITS, Base64.getDecoder().decode(iv)),
            )
            cipher.doFinal(Base64.getDecoder().decode(blob))
        } catch (unreadable: GeneralSecurityException) {
            null
        } catch (malformed: IllegalArgumentException) {
            null
        } catch (missingKey: ProviderException) {
            null
        }
    }

    override fun save(record: PairingRecord, pairingKey: ByteArray) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        val blob = cipher.doFinal(pairingKey)
        prefs.edit()
            .putString(
                KEY_DEVICE_PRIMARY,
                Base64.getEncoder().encodeToString(record.deviceIdPrimary),
            )
            .putString(
                KEY_DEVICE_COMPANION,
                Base64.getEncoder().encodeToString(record.deviceIdCompanion),
            )
            .putLong(KEY_SESSION, record.sessionId)
            .putLong(KEY_PAIRED_AT, record.pairedAtMillis)
            .putInt(KEY_SCHEMA, record.schemaVersion)
            .putString(KEY_PEER_ADDRESS, record.peerAddress)
            .putString(KEY_BLOB, Base64.getEncoder().encodeToString(blob))
            .putString(KEY_IV, Base64.getEncoder().encodeToString(cipher.iv))
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    /**
     * Ключ-обёртка: AES-256/GCM в `AndroidKeyStore`, неэкспортируемый и
     * создающийся один раз. StrongBox пробуется и молча откатывается в TEE.
     */
    private fun wrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        return try {
            generator.init(keySpec(strongBox = capabilities.supportsStrongBox))
            generator.generateKey()
        } catch (providerFailure: ProviderException) {
            // StrongBox недоступен (API 28+ бросает StrongBoxUnavailableException,
            // это подкласс ProviderException) — молча откатываемся в TEE.
            generator.init(keySpec(strongBox = false))
            generator.generateKey()
        }
    }

    /**
     * Спецификация ключа-обёртки.
     *
     * `setIsStrongBoxBacked` — API 28, поэтому вызов закрыт локальным
     * подавлением: решение принимает фасад (`PlatformCapabilities.supportsStrongBox`),
     * который и держит `SDK_INT`; без его согласия ветка недостижима (F-12).
     */
    @SuppressLint("NewApi")
    private fun keySpec(strongBox: Boolean): KeyGenParameterSpec {
        val builder = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .setRandomizedEncryptionRequired(true)
        if (strongBox) {
            builder.setIsStrongBoxBacked(true)
        }
        return builder.build()
    }

    private companion object {
        const val ANDROID_KEYSTORE: String = "AndroidKeyStore"
        const val TRANSFORMATION: String = "AES/GCM/NoPadding"
        const val ALIAS: String = "velocompanion.pairing.wrap.v1"
        const val KEY_BITS: Int = 256
        const val GCM_TAG_BITS: Int = 128

        const val PREFS: String = "velocompanion.pairing"
        const val KEY_DEVICE_PRIMARY: String = "device_id_primary"
        const val KEY_DEVICE_COMPANION: String = "device_id_companion"
        const val KEY_SESSION: String = "session_id"
        const val KEY_PAIRED_AT: String = "paired_at"
        const val KEY_SCHEMA: String = "schema_version"
        const val KEY_PEER_ADDRESS: String = "peer_address"
        const val KEY_BLOB: String = "pairing_key_blob"
        const val KEY_IV: String = "pairing_key_iv"
    }
}
