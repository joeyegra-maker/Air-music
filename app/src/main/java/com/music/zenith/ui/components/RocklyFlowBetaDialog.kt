package com.music.zenith.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private const val ZENITH_REPO_URL = "https://github.com/rezapranata089-bit/Zenith"

/**
 * Popup Beta saat Rockly Flow dinyalakan.
 *
 * [locked] (hanya sekali, pertama kali): tidak bisa ditutup lewat back, tap di luar, atau
 * tombol lain. Satu-satunya jalan keluar adalah tombol Star, yang membuka repo Zenith; begitu
 * user kembali ke aplikasi, [onStarred] dipanggil. Setelah itu popup bisa ditutup biasa.
 */
@Composable
fun RocklyFlowBetaDialog(
    locked: Boolean,
    onStarred: () -> Unit,
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var awaitingReturn by rememberSaveable { mutableStateOf(false) }
    val currentOnStarred by rememberUpdatedState(onStarred)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            // Kembali dari halaman repo: popup selesai.
            if (event == Lifecycle.Event.ON_RESUME && awaitingReturn) {
                awaitingReturn = false
                currentOnStarred()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val openRepo: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(ZENITH_REPO_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onSuccess {
            awaitingReturn = true
        }.onFailure {
            // Tidak ada aplikasi untuk membuka link: jangan kunci user selamanya.
            Toast.makeText(context, ZENITH_REPO_URL, Toast.LENGTH_SHORT).show()
            currentOnStarred()
        }
    }

    GlassAlertDialog(onDismiss = onDismiss, dismissible = !locked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Rockly Flow (Beta)",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Still in beta, so expect a few rough edges. Star Zenith on GitHub to make it work.",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (locked) {
                Text(
                    text = "Tap Star to continue.",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        AlertRule()
        AlertAction(label = "Star on GitHub", emphasised = true, onClick = openRepo)
        if (!locked) {
            AlertRule()
            AlertAction(label = "Turn on", emphasised = false, onClick = onEnable)
            AlertRule()
            AlertAction(label = "Cancel", emphasised = false, onClick = onDismiss)
        }
    }
}
