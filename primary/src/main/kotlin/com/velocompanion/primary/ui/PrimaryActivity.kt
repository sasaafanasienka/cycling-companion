package com.velocompanion.primary.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.velocompanion.primary.R
import com.velocompanion.primary.app.PrimaryPairingGraph
import com.velocompanion.primary.link.LinkStartFailure
import com.velocompanion.primary.pairing.PairingDegradation
import com.velocompanion.primary.pairing.PairingLimits
import com.velocompanion.primary.pairing.PairingState

/**
 * Экран `primary` в этой истории: показать PIN и состояние сопряжения.
 *
 * Ни одно состояние не блокирует экран и не открывает диалог (INV-5): отказ в
 * разрешении, выключенный Bluetooth и закрытое окно — это строки в колонке, а
 * экран поездки остаётся достижимым (его вёрстка — E02).
 */
class PrimaryActivity : ComponentActivity() {

    private lateinit var graph: PrimaryPairingGraph

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        graph = PrimaryPairingGraph(this)
        graph.start()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PairingScreen(graph)
                }
            }
        }
    }

    override fun onDestroy() {
        graph.stop()
        super.onDestroy()
    }
}

@Composable
private fun PairingScreen(graph: PrimaryPairingGraph) {
    val state by graph.coordinator.state.collectAsState()
    val degradation by graph.coordinator.degradation.collectAsState()
    val refusal by graph.linkRefusal.collectAsState()
    // Минуты окна берутся из лимитов, а не из строки: лимит настраиваемый.
    val windowMinutes = (PairingLimits.DEFAULT_WINDOW_MILLIS / 60_000L).toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = stringResource(R.string.pairing_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            text = stringResource(R.string.pairing_hint, windowMinutes),
            style = MaterialTheme.typography.bodyMedium,
        )

        degradation?.let { Text(text = degradationText(it), style = MaterialTheme.typography.bodyMedium) }
        refusal?.let { Text(text = refusalText(it), style = MaterialTheme.typography.bodyMedium) }

        when (val current = state) {
            is PairingState.WindowOpen -> {
                Text(text = stringResource(R.string.pairing_pin_label), style = MaterialTheme.typography.bodyMedium)
                Text(text = current.pin, style = MaterialTheme.typography.displayMedium)
                Text(
                    text = stringResource(R.string.pairing_window_open, windowMinutes),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (current.failures > 0) {
                    Text(
                        text = stringResource(R.string.pairing_failures, current.failures),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            is PairingState.WindowExpired -> Text(stringResource(R.string.pairing_window_expired))
            is PairingState.WindowClosed -> Text(
                text = stringResource(R.string.pairing_window_closed, current.failures),
                style = MaterialTheme.typography.bodyMedium,
            )

            is PairingState.Paired -> Text(
                text = stringResource(R.string.pairing_paired),
                style = MaterialTheme.typography.bodyMedium,
            )

            PairingState.PairAgainNeeded -> Text(
                text = stringResource(R.string.pairing_pair_again),
                style = MaterialTheme.typography.bodyMedium,
            )

            PairingState.ForeignPeer -> Text(
                text = stringResource(R.string.pairing_foreign_peer),
                style = MaterialTheme.typography.bodyMedium,
            )

            PairingState.Idle -> Unit
        }

        Button(onClick = { graph.startPairing() }) {
            Text(text = stringResource(R.string.pairing_open_window))
        }

        Text(
            text = stringResource(R.string.shell_placeholder),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun degradationText(degradation: PairingDegradation): String = when (degradation) {
    is PairingDegradation.PermissionDenied ->
        stringResource(R.string.degradation_permission, degradation.reason)

    PairingDegradation.BluetoothOff -> stringResource(R.string.degradation_bluetooth_off)
    PairingDegradation.BluetoothUnavailable -> stringResource(R.string.degradation_bluetooth_unavailable)
}

@Composable
private fun refusalText(failure: LinkStartFailure): String = when (failure) {
    LinkStartFailure.PERMISSION_DENIED -> stringResource(R.string.link_refused_permission)
    LinkStartFailure.BLUETOOTH_OFF -> stringResource(R.string.link_refused_bluetooth_off)
    LinkStartFailure.NO_ADAPTER -> stringResource(R.string.link_refused_no_adapter)
    LinkStartFailure.NO_LE_ADVERTISER -> stringResource(R.string.link_refused_no_advertiser)
    LinkStartFailure.START_FAILED -> stringResource(R.string.link_refused_start)
}
