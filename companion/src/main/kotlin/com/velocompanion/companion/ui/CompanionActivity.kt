package com.velocompanion.companion.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.velocompanion.companion.R
import com.velocompanion.companion.app.CompanionPairingGraph
import com.velocompanion.companion.link.CompanionBondState
import com.velocompanion.companion.link.LinkStartFailure
import com.velocompanion.companion.pairing.CompanionDegradation
import com.velocompanion.companion.pairing.CompanionPairingState
import com.velocompanion.companion.ride.RideSourceProvider

/**
 * Экран `companion` в этой истории: поиск `primary`, ввод шестизначного PIN и
 * состояние пары.
 *
 * Ни одно состояние не блокирует экран и не открывает диалог (INV-5): отказ в
 * разрешении, выключенный Bluetooth, закрытое окно и «пара не подтверждена» —
 * строки в колонке, а экран поездки (E02) остаётся достижимым.
 */
class CompanionActivity : ComponentActivity() {

    private lateinit var graph: CompanionPairingGraph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = CompanionPairingGraph(this)
        graph.start()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PairingScreen(
                        graph = graph,
                        // Кнопка есть только когда источник кадров зарегистрирован:
                        // в release до E01 s08 экрана поездки нет (INV-13).
                        onOpenRide = if (RideSourceProvider.isAvailable) {
                            { openRide() }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    /**
     * Экран поездки — вторая поверхность оболочки (E02). Сопряжение не
     * заменяется и не перестраивается: кнопка только открывает её.
     */
    private fun openRide() {
        startActivity(Intent(this, RideActivity::class.java))
    }

    override fun onDestroy() {
        graph.stop()
        super.onDestroy()
    }
}

@Composable
private fun PairingScreen(graph: CompanionPairingGraph, onOpenRide: (() -> Unit)?) {
    val state by graph.client.state.collectAsState()
    val degradation by graph.client.degradation.collectAsState()
    val refusal by graph.linkRefusal.collectAsState()
    val bond by graph.bond.collectAsState()
    var pin by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = stringResource(R.string.pairing_title), style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.pairing_intro), style = MaterialTheme.typography.bodyMedium)

        degradation?.let { Text(text = degradationText(it), style = MaterialTheme.typography.bodyMedium) }
        refusal?.let { Text(text = refusalText(it), style = MaterialTheme.typography.bodyMedium) }
        bondText(bond)?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }

        OutlinedTextField(
            value = pin,
            onValueChange = { value -> pin = value.filter { it.isDigit() }.take(6) },
            label = { Text(stringResource(R.string.pairing_pin_field)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                if (graph.submitPin(pin)) pin = ""
            },
            enabled = pin.length == 6,
        ) {
            Text(text = stringResource(R.string.pairing_pin_submit))
        }
        Button(onClick = { graph.rescan() }) {
            Text(text = stringResource(R.string.pairing_search))
        }

        Text(text = stateText(state), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = stringResource(R.string.shell_placeholder),
            style = MaterialTheme.typography.bodySmall,
        )
        onOpenRide?.let { openRide ->
            Button(onClick = openRide) {
                Text(text = stringResource(R.string.ride_open))
            }
        }
    }
}

@Composable
private fun stateText(state: CompanionPairingState): String = when (state) {
    CompanionPairingState.Idle -> stringResource(R.string.pairing_state_idle)
    CompanionPairingState.Scanning -> stringResource(R.string.pairing_state_scanning)
    is CompanionPairingState.BondRequired -> stringResource(R.string.pairing_state_bond)
    CompanionPairingState.PinEntry -> stringResource(R.string.pairing_state_pin_entry)
    is CompanionPairingState.PairingInProgress ->
        stringResource(R.string.pairing_state_in_progress, state.failures)

    is CompanionPairingState.Paired -> stringResource(R.string.pairing_state_paired, state.sessionId)
    is CompanionPairingState.WrongPin -> stringResource(R.string.pairing_state_wrong_pin, state.attemptsLeft)
    CompanionPairingState.WindowClosed -> stringResource(R.string.pairing_state_window_closed)
    CompanionPairingState.PairNotConfirmed -> stringResource(R.string.pairing_state_not_confirmed)
    CompanionPairingState.PairAgainNeeded -> stringResource(R.string.pairing_state_pair_again)
    CompanionPairingState.ForeignPeer -> stringResource(R.string.pairing_state_foreign_peer)
}

@Composable
private fun bondText(bond: CompanionBondState): String? = when (bond) {
    CompanionBondState.Unknown, CompanionBondState.Bonded -> null
    CompanionBondState.Bonding -> stringResource(R.string.pairing_bond_bonding)
    is CompanionBondState.Required -> if (bond.encryptionRequiredByOs) {
        stringResource(R.string.pairing_bond_required_encrypted)
    } else {
        stringResource(R.string.pairing_bond_required)
    }
}

@Composable
private fun degradationText(degradation: CompanionDegradation): String = when (degradation) {
    is CompanionDegradation.PermissionDenied ->
        stringResource(R.string.degradation_permission, degradation.reason)

    CompanionDegradation.BluetoothOff -> stringResource(R.string.degradation_bluetooth_off)
    CompanionDegradation.BluetoothUnavailable -> stringResource(R.string.degradation_bluetooth_unavailable)
}

@Composable
private fun refusalText(failure: LinkStartFailure): String = when (failure) {
    LinkStartFailure.PERMISSION_DENIED -> stringResource(R.string.link_refused_permission)
    LinkStartFailure.BLUETOOTH_OFF -> stringResource(R.string.link_refused_bluetooth_off)
    LinkStartFailure.NO_ADAPTER -> stringResource(R.string.link_refused_no_adapter)
    LinkStartFailure.NO_LE_ADVERTISER -> stringResource(R.string.link_refused_no_advertiser)
    LinkStartFailure.START_FAILED -> stringResource(R.string.link_refused_start)
}
