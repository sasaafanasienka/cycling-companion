package com.velocompanion.companion.link

import com.velocompanion.companion.platform.BluetoothStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Auto-connect policy on the JVM (R51, R52, E01-REQ-52..54, ADR-010).
 *
 * Time is an argument and jitter is injected, so the schedule, the scan budget
 * and the lifecycle stops are checked with a virtual clock and no radio.
 */
class AutoConnectSupervisorTest {

    private val address = "AA:BB:CC:DD:EE:01"

    private fun supervisor(
        config: AutoConnectPolicyConfig = AutoConnectPolicyConfig(),
        jitter: () -> Double = { 0.0 },
    ): AutoConnectSupervisor = AutoConnectSupervisor(config, jitter)

    private fun AutoConnectSupervisor.startNow(now: Long = 0L): List<AutoConnectCommand> = update(
        nowMillis = now,
        address = address,
        bonded = true,
        bluetooth = BluetoothStatus.ON,
        permissionsGranted = true,
        foreground = true,
        rideEnded = false,
    )

    private fun AutoConnectSupervisor.foreground(now: Long, value: Boolean): List<AutoConnectCommand> = update(
        nowMillis = now,
        address = address,
        bonded = true,
        bluetooth = BluetoothStatus.ON,
        permissionsGranted = true,
        foreground = value,
        rideEnded = false,
    )

    // --- startup and the schedule ------------------------------------------

    @Test
    fun `a recorded pair with a bond starts immediately without a scan`() {
        val supervisor = supervisor()

        val commands = supervisor.startNow()

        assertEquals(listOf(AutoConnectCommand.Connect(address)), commands)
        assertIs<AutoConnectPhase.Connecting>(supervisor.snapshot.phase)
        assertTrue(supervisor.snapshot.attemptInFlight)
        assertEquals(1, supervisor.snapshot.attempt)
    }

    @Test
    fun `the pending attempt is re-armed on the one two four eight fifteen series`() {
        val supervisor = supervisor()
        supervisor.startNow()

        // A pending autoConnect is not a failed GATT callback: it is re-armed at
        // the next interval. Connect times are 0, 1, 3, 7 and 15 s; the 15 s
        // interval ends at 30 s, where the 30 s outage opens the scan window.
        val connectTimes = mutableListOf(0L)
        for (now in listOf(1_000L, 3_000L, 7_000L, 15_000L)) {
            assertEquals(emptyList(), supervisor.tick(now - 1L))
            assertEquals(listOf(AutoConnectCommand.Connect(address)), supervisor.tick(now))
            connectTimes += now
        }
        assertEquals(listOf(0L, 1_000L, 3_000L, 7_000L, 15_000L), connectTimes)

        assertEquals(emptyList(), supervisor.tick(29_999L))
        val commands = supervisor.tick(30_000L)
        assertEquals(listOf(AutoConnectCommand.StopCurrent, AutoConnectCommand.Scan(address)), commands)
        assertIs<AutoConnectPhase.Scanning>(supervisor.snapshot.phase)
        assertTrue(!supervisor.snapshot.attemptInFlight)
        assertEquals(1, supervisor.snapshot.scanWindowsUsed)
    }

    @Test
    fun `explicit failures use the same one two four eight fifteen steps`() {
        val supervisor = supervisor()
        supervisor.startNow()

        // Failure at 0 waits 1 s; failure after the 1 s retry waits 2 s; ...
        supervisor.onAttemptFailed(0)
        assertEquals(1_000L, supervisor.snapshot.nextAttemptAtMillis)
        assertEquals(emptyList(), supervisor.tick(999))
        assertEquals(listOf(AutoConnectCommand.Connect(address)), supervisor.tick(1_000))
        supervisor.onAttemptFailed(1_000)
        assertEquals(3_000L, supervisor.snapshot.nextAttemptAtMillis)
        assertEquals(listOf(AutoConnectCommand.Connect(address)), supervisor.tick(3_000))
        supervisor.onAttemptFailed(3_000)
        // Three failures: the scan fallback starts instead of the next wait.
        assertIs<AutoConnectPhase.Scanning>(supervisor.snapshot.phase)
        assertEquals(3, supervisor.snapshot.failures)
    }

    @Test
    fun `jitter is inside plus or minus twenty percent and never above the ceiling`() {
        val config = AutoConnectPolicyConfig(jitterFraction = 0.20)
        // Use the schedule directly for the per-step bounds.
        val lowSchedule = ReconnectSchedule(config) { -0.2 }
        val highSchedule = ReconnectSchedule(config) { 0.2 }
        assertEquals(
            listOf(800L, 1_600L, 3_200L, 6_400L, 12_000L),
            List(5) { lowSchedule.consumeDelayMillis() },
        )
        assertEquals(
            listOf(1_200L, 2_400L, 4_800L, 9_600L, 15_000L),
            List(5) { highSchedule.consumeDelayMillis() },
        )
    }

    // --- one attempt in flight ---------------------------------------------

    @Test
    fun `only one attempt is in flight and a duplicate failure is ignored`() {
        val supervisor = supervisor()
        supervisor.startNow()

        assertEquals(emptyList(), supervisor.tick(100))
        assertTrue(supervisor.snapshot.attemptInFlight)

        supervisor.onAttemptFailed(0)
        supervisor.onAttemptFailed(1) // duplicate callback: no second count
        assertEquals(1, supervisor.snapshot.failures)
        assertEquals(1_000L, supervisor.snapshot.nextAttemptAtMillis)
        assertEquals(emptyList(), supervisor.tick(999))
        assertEquals(listOf(AutoConnectCommand.Connect(address)), supervisor.tick(1_000))
        assertEquals(2, supervisor.snapshot.attempt)
    }

    // --- 30 s stable link resets the schedule ------------------------------

    @Test
    fun `a short connection keeps the next backoff step`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)
        supervisor.tick(1_000) // attempt 2
        supervisor.onLinkUp(1_000)
        supervisor.onLinkDown(2_000) // 1 s stable: not enough

        // The 2 s step was the attempt's dwell; the drop waits it again.
        assertEquals(4_000L, supervisor.snapshot.nextAttemptAtMillis)
    }

    @Test
    fun `thirty seconds of stable link resets the schedule to one second`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)
        supervisor.tick(1_000)
        supervisor.onLinkUp(1_000)

        assertEquals(emptyList(), supervisor.tick(30_999))
        assertEquals(emptyList(), supervisor.tick(31_000)) // exactly 30 s

        supervisor.onLinkDown(31_000)
        assertEquals(32_000L, supervisor.snapshot.nextAttemptAtMillis)
    }

    // --- scan fallback and its budget --------------------------------------

    @Test
    fun `scan windows are ten seconds and start no more than once per sixty seconds`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)
        supervisor.tick(1_000)
        supervisor.onAttemptFailed(1_000)
        supervisor.tick(3_000)
        supervisor.onAttemptFailed(3_000)
        assertEquals(AutoConnectPhase.Scanning(3_000L), supervisor.snapshot.phase)
        assertEquals(13_000L, supervisor.snapshot.nextAttemptAtMillis)

        assertEquals(emptyList(), supervisor.tick(12_999))
        assertEquals(emptyList(), supervisor.tick(13_000).filterIsInstance<AutoConnectCommand.Scan>())
        assertIs<AutoConnectPhase.Waiting>(supervisor.snapshot.phase)
        assertEquals(AutoConnectMode.SCAN, supervisor.snapshot.nextMode)
        assertEquals(63_000L, supervisor.snapshot.nextAttemptAtMillis)

        assertEquals(emptyList(), supervisor.tick(62_999).filterIsInstance<AutoConnectCommand.Scan>())
        assertEquals(
            listOf(AutoConnectCommand.Scan(address)),
            supervisor.tick(63_000).filterIsInstance<AutoConnectCommand.Scan>(),
        )
        assertEquals(2, supervisor.snapshot.scanWindowsUsed)
    }

    @Test
    fun `three scan windows in a row end with autoConnect and no fourth window`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)
        supervisor.tick(1_000)
        supervisor.onAttemptFailed(1_000)
        supervisor.tick(3_000)
        supervisor.onAttemptFailed(3_000) // window 1 starts at 3 s

        supervisor.tick(13_000) // window 1 ends, next at 63 s
        supervisor.tick(63_000) // window 2 starts
        supervisor.tick(73_000) // window 2 ends, next at 123 s
        supervisor.tick(123_000) // window 3 starts
        val afterThird = supervisor.tick(133_000)
        assertEquals(listOf(AutoConnectCommand.StopCurrent, AutoConnectCommand.Connect(address)), afterThird)
        assertEquals(3, supervisor.snapshot.scanWindowsUsed)
        assertIs<AutoConnectPhase.Connecting>(supervisor.snapshot.phase)

        var scansAfter = 0
        var now = 133_000L
        while (now <= 300_000L) {
            now += 1_000L
            scansAfter += supervisor.tick(now).count { it is AutoConnectCommand.Scan }
        }
        assertEquals(0, scansAfter, "after three windows the schedule stays on autoConnect")
    }

    @Test
    fun `a scan never runs together with an in-flight connect`() {
        val supervisor = supervisor()
        supervisor.startNow()

        val commands = supervisor.tick(30_000)

        assertEquals(listOf(AutoConnectCommand.StopCurrent, AutoConnectCommand.Scan(address)), commands)
        assertIs<AutoConnectPhase.Scanning>(supervisor.snapshot.phase)
        assertTrue(commands.none { it is AutoConnectCommand.Connect })
        assertTrue(!supervisor.snapshot.attemptInFlight)
    }

    // --- blocked and stopped states ----------------------------------------

    @Test
    fun `bluetooth off means no attempts and back on attempts immediately`() {
        val supervisor = supervisor()
        supervisor.update(
            nowMillis = 0,
            address = address,
            bonded = true,
            bluetooth = BluetoothStatus.OFF,
            permissionsGranted = true,
            foreground = true,
            rideEnded = false,
        )
        assertIs<AutoConnectPhase.Blocked>(supervisor.snapshot.phase)
        assertEquals(AutoConnectBlockReason.BLUETOOTH_OFF, (supervisor.snapshot.phase as AutoConnectPhase.Blocked).reason)
        assertEquals(emptyList(), supervisor.tick(1_000))

        val resumed = supervisor.update(
            nowMillis = 2_000,
            address = address,
            bonded = true,
            bluetooth = BluetoothStatus.ON,
            permissionsGranted = true,
            foreground = true,
            rideEnded = false,
        )
        assertEquals(listOf(AutoConnectCommand.Connect(address)), resumed)
        assertIs<AutoConnectPhase.Connecting>(supervisor.snapshot.phase)
    }

    @Test
    fun `missing permissions mean no attempts and a grant attempts immediately`() {
        val supervisor = supervisor()
        supervisor.update(0, address, true, BluetoothStatus.ON, false, true, false)
        assertIs<AutoConnectPhase.Blocked>(supervisor.snapshot.phase)
        assertEquals(emptyList(), supervisor.tick(1_000))

        val resumed = supervisor.update(2_000, address, true, BluetoothStatus.ON, true, true, false)
        assertEquals(listOf(AutoConnectCommand.Connect(address)), resumed)
    }

    @Test
    fun `a missing bond asks for pairing and never connects`() {
        val supervisor = supervisor()
        supervisor.update(0, address, false, BluetoothStatus.ON, true, true, false)
        assertIs<AutoConnectPhase.NeedsPairing>(supervisor.snapshot.phase)
        assertEquals(emptyList(), supervisor.tick(5_000))

        val resumed = supervisor.update(6_000, address, true, BluetoothStatus.ON, true, true, false)
        assertEquals(listOf(AutoConnectCommand.Connect(address)), resumed)
    }

    @Test
    fun `a rider tap attempts immediately instead of waiting for the schedule`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)
        assertEquals(1_000L, supervisor.snapshot.nextAttemptAtMillis)

        val commands = supervisor.onConnectTapped(500)

        assertEquals(listOf(AutoConnectCommand.Connect(address)), commands)
        assertIs<AutoConnectPhase.Connecting>(supervisor.snapshot.phase)
    }

    @Test
    fun `a diagnosis retry forces a fresh autoConnect even while the link was live`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onLinkUp(0)
        assertIs<AutoConnectPhase.Connected>(supervisor.snapshot.phase)

        val commands = supervisor.reconnectNow(1_000)

        assertEquals(listOf(AutoConnectCommand.Connect(address)), commands)
        assertIs<AutoConnectPhase.Connecting>(supervisor.snapshot.phase)
        assertTrue(supervisor.snapshot.attemptInFlight)
    }

    @Test
    fun `more than ten minutes in the background stops and foreground resumes`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)
        supervisor.foreground(100, false)

        supervisor.tick(599_999)
        assertTrue(supervisor.snapshot.phase !is AutoConnectPhase.Stopped)
        val stopped = supervisor.tick(600_100)
        assertEquals(listOf(AutoConnectCommand.StopCurrent), stopped)
        assertIs<AutoConnectPhase.Stopped>(supervisor.snapshot.phase)

        assertEquals(emptyList(), supervisor.tick(700_000))
        val resumed = supervisor.foreground(700_000, true)
        assertEquals(listOf(AutoConnectCommand.Connect(address)), resumed)
    }

    @Test
    fun `less than ten minutes in the background keeps the schedule alive`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.foreground(100, false)
        supervisor.onAttemptFailed(100)

        // The 1 s retry is still allowed inside the ten-minute window.
        assertEquals(listOf(AutoConnectCommand.Connect(address)), supervisor.tick(1_100))
    }

    @Test
    fun `ride end stops attempts and a new ride resumes`() {
        val supervisor = supervisor()
        supervisor.startNow()
        val stopped = supervisor.update(500, address, true, BluetoothStatus.ON, true, true, true)
        assertEquals(listOf(AutoConnectCommand.StopCurrent), stopped)
        assertIs<AutoConnectPhase.Stopped>(supervisor.snapshot.phase)
        assertEquals(emptyList(), supervisor.tick(1_000))

        val resumed = supervisor.update(2_000, address, true, BluetoothStatus.ON, true, true, false)
        assertEquals(listOf(AutoConnectCommand.Connect(address)), resumed)
    }

    @Test
    fun `forgetting the pair clears the schedule and the next retry`() {
        val supervisor = supervisor()
        supervisor.startNow()
        supervisor.onAttemptFailed(0)

        val commands = supervisor.update(500, null, false, BluetoothStatus.ON, true, true, false)

        assertEquals(listOf(AutoConnectCommand.StopCurrent), commands)
        assertIs<AutoConnectPhase.Inactive>(supervisor.snapshot.phase)
        assertNull(supervisor.snapshot.nextAttemptAtMillis)
        assertEquals(emptyList(), supervisor.tick(10_000))
    }
}
