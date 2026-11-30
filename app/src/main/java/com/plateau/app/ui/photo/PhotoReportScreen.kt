package com.plateau.app.ui.photo

import com.plateau.app.ui.components.GlowBackdrop
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plateau.app.domain.model.Pose
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.photo.capture.CaptureScreen
import com.plateau.app.ui.photo.components.KcalCard
import com.plateau.app.ui.session.parseDecimal
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

@Composable
fun PhotoReportScreen(viewModel: PhotoReportViewModel, goalToggle: @Composable () -> Unit = {}, onOpenDiscover: (String) -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    var pose by rememberSaveable { mutableStateOf(Pose.FRONT) }
    var askWeight by rememberSaveable { mutableStateOf(false) }

    val s = state
    if (s is PhotoReportUiState.Capturing) {
        CaptureScreen(
            pose = s.pose,
            ghostPath = overview.lastPhotoPath[s.pose],
            onCaptured = viewModel::onCaptured,
            onCancel = viewModel::onDismiss,
            onError = viewModel::onCameraError
        )
        return
    }

    GlowBackdrop {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = Spacing.xl, top = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl + Size.tabBarHeight),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Text("Foto e report", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            goalToggle()
            when (s) {
                PhotoReportUiState.Idle -> {
                    Text("Posa", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Pose.entries.forEach { p -> FilterChip(pose == p, { pose = p }, { Text(p.label) }) }
                    }
                    Text(
                        "Stessa posa, distanza e luce della foto precedente: la sagoma ti aiuta ad allinearti.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PlateauButton("Scatta foto", onClick = { viewModel.onStartCapture(pose) }, modifier = Modifier.fillMaxWidth())
                    overview.kcal?.let { KcalCard(it) { askWeight = true } }
                    PrivacySettings(overview.photoCount, viewModel::deleteAll)
                }
                PhotoReportUiState.NeedsConsent -> ConsentContent(viewModel::onAcceptConsent, viewModel::onDismiss)
                PhotoReportUiState.Analyzing -> Text("Analisi della foto sul telefono…", style = MaterialTheme.typography.bodyLarge)
                is PhotoReportUiState.Report -> {
                    ReportContent(s, onEnterWeight = { askWeight = true }, onOpenDiscover = onOpenDiscover)
                    PlateauButton("Fatto", onClick = viewModel::onDismiss, modifier = Modifier.fillMaxWidth())
                }
                is PhotoReportUiState.Error -> {
                    Text(errorMessage(s.reason), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    PlateauButton("Riscatta", onClick = viewModel::onRetake, modifier = Modifier.fillMaxWidth())
                    if (s.reason == PhotoError.LOW_QUALITY) {
                        OutlinedButton(onClick = viewModel::onSaveAnyway, modifier = Modifier.fillMaxWidth()) { Text("Salva senza confronto") }
                    }
                    TextButton(onClick = viewModel::onDismiss) { Text("Annulla") }
                }
                is PhotoReportUiState.Capturing -> Unit
            }
        }
    }

    if (askWeight) {
        var text by rememberSaveable { mutableStateOf("") }
        val value = parseDecimal(text)
        AlertDialog(
            onDismissRequest = { askWeight = false },
            title = { Text("Peso di oggi") },
            text = {
                OutlinedTextField(
                    text, { text = it.take(6) }, label = { Text("kg") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                TextButton(onClick = { value?.let(viewModel::onEnterWeight); askWeight = false }, enabled = value != null && value in 30.0..300.0) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { askWeight = false }) { Text("Annulla") } }
        )
    }
}
