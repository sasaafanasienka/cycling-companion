package com.velocompanion.protocol

import com.velocompanion.protocol.crypto.EcdhP256
import com.velocompanion.protocol.crypto.KeyConfirmation
import com.velocompanion.protocol.crypto.PairingKey
import com.velocompanion.protocol.crypto.PairingTranscript
import com.velocompanion.protocol.crypto.PinKdf
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Вывод ключей и транскрипты сопряжения (E01-REQ-45, E01-REQ-47, E01-REQ-98).
 *
 * Все ожидания — литералы из [PairingVectors], посчитанные независимой
 * реализацией; тест не пересчитывает их тем же кодом, иначе он доказывал бы
 * только самосогласованность.
 */
class PairingCryptoTest {

    private val deviceIdPrimary = PairingVectors.deviceIdPrimary()
    private val deviceIdCompanion = PairingVectors.deviceIdCompanion()
    private val companionPrivate = PairingVectors.companionPrivate()
    private val primaryPrivate = PairingVectors.primaryPrivate()
    private val companionPublic = PairingVectors.companionPublic()
    private val primaryPublic = PairingVectors.primaryPublic()

    @Test
    fun `pinned vector literals keep their shape`() {
        assertTrue(PairingVectors.assertShape(), "литералы должны остаться 65 и 8 байт")
        assertEquals(16, PairingVectors.pairSalt().size, "соль пары — два deviceId")
    }

    @Test
    fun `public key derived from the pinned scalar matches the companion point`() {
        assertEquals(
            PairingVectors.COMPANION_PUBLIC_HEX,
            Hex.encode(EcdhP256.publicKeyFromPrivateForTests(companionPrivate)),
        )
    }

    @Test
    fun `public key derived from the pinned scalar matches the primary point`() {
        assertEquals(
            PairingVectors.PRIMARY_PUBLIC_HEX,
            Hex.encode(EcdhP256.publicKeyFromPrivateForTests(primaryPrivate)),
        )
    }

    @Test
    fun `shared secret is symmetric and matches the pinned value`() {
        val fromCompanion = EcdhP256.sharedSecret(companionPrivate, primaryPublic)
        val fromPrimary = EcdhP256.sharedSecret(primaryPrivate, companionPublic)

        assertEquals(PairingVectors.SHARED_SECRET_HEX, Hex.encode(fromCompanion))
        assertEquals(Hex.encode(fromPrimary), Hex.encode(fromCompanion))
    }

    @Test
    fun `a point with a flipped coordinate is off the curve and refused`() {
        val mutated = companionPublic.copyOf().also { it[it.lastIndex] = (it[it.lastIndex] + 1).toByte() }

        assertFalse(EcdhP256.isValidPublicKey(mutated), "подменённая точка не лежит на P-256")
        assertFailsWith<IllegalArgumentException> {
            EcdhP256.sharedSecret(primaryPrivate, mutated)
        }
    }

    @Test
    fun `a compressed or truncated point is refused before any key agreement`() {
        val compressed = companionPublic.copyOf().also { it[0] = 0x02 }
        val truncated = companionPublic.copyOfRange(0, 64)

        assertFalse(EcdhP256.isValidPublicKey(compressed))
        assertFalse(EcdhP256.isValidPublicKey(truncated))
        assertTrue(EcdhP256.isValidPublicKey(companionPublic))
    }

    @Test
    fun `pin key matches the pinned PBKDF2 vector`() {
        val derived = PinKdf.derive(PairingVectors.PIN.toCharArray(), PairingVectors.pairSalt())

        assertEquals(PairingVectors.PIN_KEY_HEX, Hex.encode(derived))
    }

    @Test
    fun `pairing key matches the pinned vector`() {
        val shared = EcdhP256.sharedSecret(companionPrivate, primaryPublic)
        val key = PairingKey.derive(
            ecdhSharedSecret = shared,
            pinKey = PairingVectors.pinKey(),
            deviceIdPrimary = deviceIdPrimary,
            deviceIdCompanion = deviceIdCompanion,
        )

        assertEquals(PairingVectors.PAIRING_KEY_HEX, Hex.encode(key))
        assertEquals(PairingKey.KEY_BYTES, key.size)
    }

    @Test
    fun `pairing key changes with the pin, the device ids and the shared secret`() {
        val shared = EcdhP256.sharedSecret(companionPrivate, primaryPublic)
        val base = PairingKey.derive(shared, PairingVectors.pinKey(), deviceIdPrimary, deviceIdCompanion)

        val otherPinKey = PinKdf.derive("654321".toCharArray(), PairingVectors.pairSalt())
        val otherPin = PairingKey.derive(shared, otherPinKey, deviceIdPrimary, deviceIdCompanion)
        val swappedIds = PairingKey.derive(shared, PairingVectors.pinKey(), deviceIdCompanion, deviceIdPrimary)
        val otherShared = EcdhP256.sharedSecret(companionPrivate, EcdhP256.publicKeyFromPrivateForTests(primaryPrivate))
        val foreignShared = EcdhP256.sharedSecret(
            companionPrivate,
            EcdhP256.publicKeyFromPrivateForTests(ByteArray(32) { 0x33 }),
        )
        val foreignKey = PairingKey.derive(
            foreignShared,
            PairingVectors.pinKey(),
            deviceIdPrimary,
            deviceIdCompanion,
        )
        val sameKeyOnOtherSide = PairingKey.derive(
            EcdhP256.sharedSecret(primaryPrivate, companionPublic),
            PairingVectors.pinKey(),
            deviceIdPrimary,
            deviceIdCompanion,
        )

        assertNotEquals(Hex.encode(base), Hex.encode(otherPin), "другой PIN — другой ключ")
        assertNotEquals(Hex.encode(base), Hex.encode(swappedIds), "порядок id входит в ключ")
        assertNotEquals(Hex.encode(base), Hex.encode(foreignKey), "чужой одноразовый ключ — другой ключ")
        assertEquals(Hex.encode(base), Hex.encode(sameKeyOnOtherSide), "обе стороны выводят один ключ")
        assertEquals(Hex.encode(shared), Hex.encode(otherShared), "общий секрет не зависит от стороны")
    }

    @Test
    fun `request proof matches the pinned vector`() {
        val proof = PairingTranscript.requestProof(
            pinKey = PairingVectors.pinKey(),
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            deviceIdCompanion = deviceIdCompanion,
            deviceIdPrimary = deviceIdPrimary,
            ephemeralPublicCompanion = companionPublic,
        )

        assertEquals(PairingVectors.REQUEST_PROOF_HEX, Hex.encode(proof))
        assertEquals(PairingTranscript.PROOF_BYTES, proof.size)
        assertTrue(
            PairingTranscript.verifyRequestProof(
                PairingVectors.pinKey(),
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                companionPublic,
                proof,
            ),
        )
    }

    @Test
    fun `request proof rejects a mutated transcript`() {
        val pinKey = PairingVectors.pinKey()
        val proof = Hex.decode(PairingVectors.REQUEST_PROOF_HEX)

        assertFalse(
            PairingTranscript.verifyRequestProof(
                pinKey,
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                companionPublic,
                ByteArray(8),
            ),
            "чужое доказательство не проходит",
        )
        assertFalse(
            PairingTranscript.verifyRequestProof(
                PinKdf.derive("000000".toCharArray(), PairingVectors.pairSalt()),
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                companionPublic,
                proof,
            ),
            "неверный PIN даёт другой ключ доказательства",
        )
        assertFalse(
            PairingTranscript.verifyRequestProof(
                pinKey,
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                primaryPublic,
                proof,
            ),
            "чужой одноразовый ключ меняет транскрипт",
        )
        assertFalse(
            PairingTranscript.verifyRequestProof(
                pinKey,
                Version.V1_0,
                Version.V1_0,
                deviceIdPrimary,
                deviceIdCompanion,
                companionPublic,
                proof,
            ),
            "перестановка id меняет транскрипт",
        )
    }

    @Test
    fun `reply confirm matches the pinned vector`() {
        val confirm = PairingTranscript.replyConfirm(
            pinKey = PairingVectors.pinKey(),
            protoMin = Version.V1_0,
            protoMax = Version.V1_0,
            deviceIdCompanion = deviceIdCompanion,
            deviceIdPrimary = deviceIdPrimary,
            ephemeralPublicCompanion = companionPublic,
            ephemeralPublicPrimary = primaryPublic,
        )

        assertEquals(PairingVectors.REPLY_CONFIRM_HEX, Hex.encode(confirm))
        assertTrue(
            PairingTranscript.verifyReplyConfirm(
                PairingVectors.pinKey(),
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                companionPublic,
                primaryPublic,
                confirm,
            ),
        )
    }

    @Test
    fun `reply confirm rejects a transcript with a foreign ephemeral key`() {
        val confirm = Hex.decode(PairingVectors.REPLY_CONFIRM_HEX)

        assertFalse(
            PairingTranscript.verifyReplyConfirm(
                PairingVectors.pinKey(),
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                companionPublic,
                companionPublic,
                confirm,
            ),
            "confirm обязан включать оба одноразовых ключа",
        )
        assertFalse(
            PairingTranscript.verifyReplyConfirm(
                PairingVectors.pinKey(),
                Version.V1_0,
                Version.V1_0,
                deviceIdCompanion,
                deviceIdPrimary,
                companionPublic,
                primaryPublic,
                ByteArray(8) { 0x7F },
            ),
            "испорченный confirm не проходит",
        )
    }

    @Test
    fun `proof tag matches the pinned vector and binding is to the session`() {
        val pairingKey = Hex.decode(PairingVectors.PAIRING_KEY_HEX)
        val nonce = PairingVectors.nonce()
        val tag = KeyConfirmation.pairProofTag(pairingKey, PairingVectors.SESSION_ID, nonce)

        assertEquals(PairingVectors.PROOF_TAG_HEX, Hex.encode(tag))
        assertTrue(
            KeyConfirmation.verifyPairProofTag(
                pairingKey,
                PairingVectors.SESSION_ID,
                nonce,
                tag,
            ),
        )
        assertFalse(
            KeyConfirmation.verifyPairProofTag(
                pairingKey,
                PairingVectors.SESSION_ID + 1,
                nonce,
                tag,
            ),
            "тег привязан к номеру сессии",
        )
        assertFalse(
            KeyConfirmation.verifyPairProofTag(
                pairingKey,
                PairingVectors.SESSION_ID,
                ByteArray(8),
                tag,
            ),
            "тег привязан к nonce",
        )
    }
}
