package com.velocompanion.primary.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.velocompanion.primary.R

/**
 * Оболочка `primary` — телефон в кармане.
 *
 * На этой истории экран только доказывает, что приложение собирается и
 * запускается: поездка, связь, уведомления и журнал приходят в s02..s09.
 * Текст берётся из ресурсов, а не из кода: строки локализуются с первого дня.
 */
class PrimaryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = stringResource(R.string.shell_placeholder))
                    }
                }
            }
        }
    }
}
