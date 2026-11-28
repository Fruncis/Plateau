package com.plateau.app.ui.photo.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.plateau.app.domain.model.Pose
import com.plateau.app.domain.service.CaptureTimer
import com.plateau.app.domain.service.LightingChecker
import com.plateau.app.domain.service.LightingResult
import com.plateau.app.domain.service.PhotoThresholds
import com.plateau.app.domain.service.TiltChecker
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.photo.CaptureContext
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Cattura guidata: preview con la sagoma fantasma della foto precedente della stessa posa, indicatori di luce e
 * livella (con testo, non solo colore), timer da 10 secondi annullabile, fotocamera frontale o posteriore.
 */
@Composable
fun CaptureScreen(
    pose: Pose,
    ghostPath: String?,
    onCaptured: (CapturedImage, CaptureContext) -> Unit,
    onCancel: () -> Unit,
    onError: () -> Unit
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var deniedOnce by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) deniedOnce = true
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onCancel)

    if (!granted) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Text("Serve la fotocamera", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Le foto restano solo su questo telefono e vengono analizzate qui, senza invio a server.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (deniedOnce) {
                    PlateauButton("Apri impostazioni", onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) { Text("Riprova") }
                } else {
                    PlateauButton("Consenti fotocamera", onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth())
                }
                TextButton(onClick = onCancel) { Text("Annulla") }
            }
        }
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var front by rememberSaveable { mutableStateOf(true) }
    val controller = remember { CameraXController(context.applicationContext) }
    val luma by controller.lumaFlow().collectAsState(initial = 128.0)
    val roll by remember { TiltSensor.rollDegrees(context) }.collectAsState(initial = 0.0)
    var countdown by remember { mutableStateOf<Int?>(null) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val lighting = LightingChecker.evaluate(luma)
    val level = TiltChecker.isLevel(roll)

    BackHandler(enabled = timerJob != null) { timerJob?.cancel(); timerJob = null; countdown = null }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val previewView = remember { PreviewView(context) }
        LaunchedEffect(front) { controller.bind(lifecycleOwner, previewView, front) }
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (ghostPath != null) {
            AsyncImage(
                model = File(ghostPath),
                contentDescription = "Sagoma della foto precedente",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().alpha(PhotoThresholds.GHOST_ALPHA)
            )
        }
        Column(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Indicator(
                    when (lighting) {
                        LightingResult.OK -> "Luce ok"
                        LightingResult.TOO_DARK -> "Poca luce"
                        LightingResult.TOO_BRIGHT -> "Troppa luce o controluce"
                    },
                    ok = lighting == LightingResult.OK
                )
                Indicator(if (level) "Telefono dritto" else "Raddrizza il telefono", ok = level)
            }
            Text(
                "Posa ${pose.label.lowercase()}: figura intera, braccia leggermente staccate" +
                    if (ghostPath != null) ", allineati alla sagoma" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), MaterialTheme.shapes.small).padding(Spacing.sm)
            )
        }
        countdown?.let {
            Text("$it", style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.align(Alignment.Center))
        }
        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilterChip(selected = front, onClick = { front = true }, label = { Text("Frontale") })
                FilterChip(selected = !front, onClick = { front = false }, label = { Text("Posteriore") })
            }
            if (timerJob == null) {
                PlateauButton("Scatta tra ${PhotoThresholds.TIMER_SECONDS} secondi", onClick = {
                    timerJob = scope.launch {
                        CaptureTimer.countdown().collect { countdown = it }
                        countdown = null
                        try {
                            val image = controller.capture()
                            onCaptured(image, CaptureContext(luma, roll))
                        } catch (e: Exception) {
                            onError()
                        } finally {
                            timerJob = null
                        }
                    }
                }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = onCancel) { Text("Annulla") }
            } else {
                OutlinedButton(onClick = { timerJob?.cancel(); timerJob = null; countdown = null }, modifier = Modifier.fillMaxWidth()) {
                    Text("Annulla timer")
                }
            }
        }
    }
}

@Composable
private fun Indicator(text: String, ok: Boolean) {
    Text(
        (if (ok) "✓ " else "! ") + text,
        style = MaterialTheme.typography.labelLarge,
        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        modifier = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), MaterialTheme.shapes.small).padding(Spacing.sm)
    )
}
