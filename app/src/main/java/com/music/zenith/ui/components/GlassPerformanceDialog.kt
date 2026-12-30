package com.music.zenith.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Peringatan performa saat Liquid Glass dan Rockly Flow aktif bersamaan.
 * Menutup dialog (tap di luar atau back) sama dengan [onKeepBoth].
 */
@Composable
fun GlassPerformanceDialog(
    onUseRecommended: () -> Unit,
    onKeepBoth: () -> Unit,
) {
    GlassAlertDialog(onDismiss = onKeepBoth) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Heavy combination",
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Liquid Glass together with Rockly Flow is demanding and may cause lag on some devices. " +
                    "If it stutters, we recommend Glass outside nav bar instead.",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AlertRule()
        AlertAction(label = "Use glass outside nav bar", emphasised = true, onClick = onUseRecommended)
        AlertRule()
        AlertAction(label = "Keep both", emphasised = false, onClick = onKeepBoth)
    }
}