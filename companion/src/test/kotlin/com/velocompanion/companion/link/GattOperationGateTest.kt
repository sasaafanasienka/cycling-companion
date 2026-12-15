package com.velocompanion.companion.link

import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.pairing.GATT_SUCCESS
import com.velocompanion.companion.pairing.IdentityStep
import com.velocompanion.companion.pairing.PairingClientFixture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** `BluetoothGatt.GATT_FAILURE`, without touching the Android class in a JVM test. */
private const val GATT_FAILURE: Int = 257

/**
 * The one-GATT-request rule of the companion client (bug 1.12).
 *
 * The 0.3.9 failure was an operation overlap: the frame `CCCD` descriptor write
 * was issued outside the lock, its callback had not arrived yet, and the identity
 * loop wrote `ANNOUNCE` in the same window. Android allows one outstanding GATT
 * request, so it refused the characteristic write, the model retried at once and
 * collided again. These tests keep the fake phone refusing a second request while
 * one is in flight, exactly the stack the two phones exposed.
 */
class GattOperationGateTest {

    @Test
    fun `an announce is not issued until the descriptor callback releases the gate`() = runBlocking {
        val gate = GattOperationGate()
        val events = mutableListOf<String>()
        val descriptorStarted = CompletableDeferred<Unit>()
        val finishDescriptor = CompletableDeferred<Unit>()

        val descriptorJob = launch {
            gate.run(5_000) {
                events += "descriptor start"
                descriptorStarted.complete(Unit)
                finishDescriptor.await()
                events += "descriptor end"
            }
        }
        descriptorStarted.await()

        val announceJob = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.run(5_000) {
                events += "announce start"
            }
        }
        // UNDISPATCHED ran the announce until it suspended on the occupied gate.
        assertEquals(listOf("descriptor start"), events)

        finishDescriptor.complete(Unit)
        descriptorJob.join()
        announceJob.join()

        assertEquals(
            listOf("descriptor start", "descriptor end", "announce start"),
            events,
        )
    }

    @Test
    fun `a timed out operation releases the gate for the next request`() = runBlocking {
        val gate = GattOperationGate()

        val stuck = gate.run(50) { CompletableDeferred<Unit>().await() }
        assertEquals(GattOperationGate.Outcome.TimedOut, stuck)
        assertEquals(
            GattOperationGate.Outcome.Completed("announce"),
            gate.run(1_000) { "announce" },
        )
    }

    @Test
    fun `a cancelled operation releases the gate for the next request`() = runBlocking {
        val gate = GattOperationGate()
        val started = CompletableDeferred<Unit>()

        val job = launch {
            gate.run(10_000) {
                started.complete(Unit)
                CompletableDeferred<Unit>().await()
            }
        }
        started.await()
        job.cancelAndJoin()

        assertEquals(
            GattOperationGate.Outcome.Completed("next"),
            gate.run(1_000) { "next" },
        )
    }

    @Test
    fun `existing bond - announce waits for the CCCD write and the identity flow reaches connected`() = runBlocking {
        val fixture = PairingClientFixture()
        fixture.client.startSearch(nowMillis = 0)
        val steps = fixture.client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 10)
        assertEquals(listOf(IdentityStep.WriteAnnounce), steps)

        val phone = OneRequestGattPhone(identity = fixture.primary.identity())
        val descriptorJob = launch {
            assertEquals(GATT_SUCCESS, phone.writeCccd())
        }
        phone.descriptorStarted.await()

        val driveJob = launch(start = CoroutineStart.UNDISPATCHED) {
            driveIdentity(fixture, phone, steps)
        }
        // The descriptor is still waiting for its callback; the announce may not
        // have been issued, because the fake phone would refuse it.
        assertEquals(listOf("descriptor"), phone.calls)
        assertEquals(1, fixture.client.announceWrites)
        assertFalse(fixture.client.isIdentityConfirmed)
        assertEquals(
            CompanionPairingState.CheckingIdentity(fixture.primary.peer()),
            fixture.client.state.value,
        )

        phone.finishDescriptor.complete(Unit)
        descriptorJob.join()
        driveJob.join()

        assertEquals(listOf("descriptor", "announce", "identity read"), phone.calls)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertEquals(1, fixture.client.announceWrites)
        assertEquals(1, fixture.client.identityReads)
        val record = assertNotNull(fixture.store.record)
        assertContentEquals(fixture.primary.primaryId, record.deviceIdPrimary)
        assertContentEquals(fixture.primary.companionId, record.deviceIdCompanion)
        assertEquals(fixture.primary.address, record.peerAddress)

        // The subscription is its own fact: the identity is already confirmed.
        fixture.client.onSubscriptionChanged(subscribed = true, failureCode = null)
        assertEquals(
            CompanionPairingState.Connected(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }

    @Test
    fun `a failed descriptor write still releases the gate for the identity exchange`() = runBlocking {
        val fixture = PairingClientFixture()
        fixture.client.startSearch(nowMillis = 0)
        val steps = fixture.client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 10)

        val phone = OneRequestGattPhone(identity = fixture.primary.identity())
        val descriptorJob = launch {
            assertEquals(GATT_FAILURE, phone.writeCccd(status = GATT_FAILURE))
        }
        phone.descriptorStarted.await()

        val driveJob = launch(start = CoroutineStart.UNDISPATCHED) {
            driveIdentity(fixture, phone, steps)
        }
        assertEquals(listOf("descriptor"), phone.calls)

        phone.finishDescriptor.complete(Unit)
        descriptorJob.join()
        driveJob.join()

        assertEquals(listOf("descriptor", "announce", "identity read"), phone.calls)
        assertTrue(fixture.client.isIdentityConfirmed)
        assertNotNull(fixture.store.record)
        assertEquals(
            CompanionPairingState.Connected(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }

    @Test
    fun `the unsynchronized 0-3-9 collision ends in no response after two announce attempts`() {
        val fixture = PairingClientFixture()
        fixture.client.startSearch(nowMillis = 0)
        val steps = fixture.client.onPeerFound(fixture.primary.peer(), bonded = true, nowMillis = 0)
        assertEquals(listOf(IdentityStep.WriteAnnounce), steps)

        // The same refusal twice is what the 0.3.9 journal counted: two
        // ANNOUNCE attempts per link, zero IDENTITY reads.
        assertEquals(
            listOf(IdentityStep.WriteAnnounce),
            fixture.client.onAnnounceWritten(GATT_FAILURE, nowMillis = 1),
        )
        assertTrue(fixture.client.onAnnounceWritten(GATT_FAILURE, nowMillis = 2).isEmpty())

        assertEquals(2, fixture.client.announceWrites)
        assertEquals(0, fixture.client.identityReads)
        assertEquals(
            CompanionPairingState.NoResponse(fixture.primary.peer()),
            fixture.client.state.value,
        )
    }

    /** Drive the identity steps against the fake phone, updating the model after each GATT answer. */
    private suspend fun driveIdentity(
        fixture: PairingClientFixture,
        phone: OneRequestGattPhone,
        initialSteps: List<IdentityStep>,
    ) {
        var steps = initialSteps
        var now = 20L
        while (steps.isNotEmpty()) {
            steps = when (val step = steps.first()) {
                IdentityStep.WriteAnnounce -> {
                    val status = phone.writeAnnounce()
                    fixture.client.onAnnounceWritten(status, now)
                }

                IdentityStep.ReadIdentity -> {
                    val (status, value) = phone.readIdentity()
                    fixture.client.onIdentityRead(value, status, now)
                }
            }
            now += 10
        }
    }
}

/**
 * A GATT client with the phone's central rule: one request at a time.
 *
 * Like Android, an operation is accepted only while no other request is in
 * flight; the operation holds the slot until the fake callback completes. A
 * serialized transport never sees a refusal here — the old overlapping sequence
 * would be refused twice and end in `NoResponse`.
 */
private class OneRequestGattPhone(private val identity: ByteArray) {

    private val gate = GattOperationGate()
    val calls = mutableListOf<String>()
    val descriptorStarted = CompletableDeferred<Unit>()
    val finishDescriptor = CompletableDeferred<Unit>()
    private var busy: String? = null

    suspend fun writeCccd(status: Int = GATT_SUCCESS): Int {
        val outcome = gate.run(5_000) {
            if (busy != null) return@run GATT_FAILURE
            busy = "descriptor"
            calls += "descriptor"
            descriptorStarted.complete(Unit)
            finishDescriptor.await()
            busy = null
            status
        }
        return (outcome as? GattOperationGate.Outcome.Completed)?.value ?: GATT_FAILURE
    }

    suspend fun writeAnnounce(): Int {
        val outcome = gate.run(5_000) {
            if (busy != null) return@run GATT_FAILURE
            busy = "announce"
            calls += "announce"
            busy = null
            GATT_SUCCESS
        }
        return (outcome as? GattOperationGate.Outcome.Completed)?.value ?: GATT_FAILURE
    }

    suspend fun readIdentity(): Pair<Int, ByteArray?> {
        val outcome = gate.run(5_000) {
            if (busy != null) return@run (GATT_FAILURE to null)
            busy = "identity"
            calls += "identity read"
            busy = null
            GATT_SUCCESS to identity
        }
        return when (val completed = outcome) {
            is GattOperationGate.Outcome.Completed -> completed.value
            GattOperationGate.Outcome.TimedOut -> GATT_FAILURE to null
        }
    }
}
