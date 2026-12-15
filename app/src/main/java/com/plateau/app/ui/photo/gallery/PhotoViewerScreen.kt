package com.plateau.app.ui.photo.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import coil.compose.AsyncImage
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.repository.PhotoReport
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.FilterSheet
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val Italian = Locale.ITALIAN

/** "lunedì 14 dicembre": nella conferma di eliminazione resta minuscolo. */
internal fun longDay(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Italian))

/** Testo fisso della conferma (spec). */
internal fun deleteQuestion(epochMs: Long) = "Eliminare la foto di ${longDay(epochMs)}? Non si può annullare."

@Composable
fun PhotoViewerScreen(
    viewModel: PhotoGalleryViewModel,
    photoId: String,
    onBack: () -> Unit,
    onRetake: (photoId: String, pose: CapturePose) -> Unit,
    openReplace: Boolean = false,
) {
    val groups by viewModel.groups.collectAsState()
    val error by viewModel.error.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val photos = remember(groups) { groups.flatMap { g -> g.second } }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = pending
        pending = null
        if (uri != null && id != null) viewModel.replaceFromGallery(id, uri)
    }
    ViewerContent(
        photos = photos,
        startId = photoId,
        openReplace = openReplace,
        busy = busy,
        error = error,
        onBack = onBack,
        onRetake = onRetake,
        onPickFromGallery = { id ->
            pending = id
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onDelete = viewModel::delete,
        onDismissError = viewModel::dismissError,
    )
}

@Composable
internal fun ViewerContent(
    photos: List<PhotoReport>,
    startId: String,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRetake: (String, CapturePose) -> Unit,
    onPickFromGallery: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismissError: () -> Unit,
    openReplace: Boolean = false,
) {
    var loaded by remember { mutableStateOf(photos.isNotEmpty()) }
    // Lista ancora vuota al primo frame: si aspetta il caricamento; vuota dopo un'eliminazione: si torna indietro.
    LaunchedEffect(photos.isEmpty()) {
        if (photos.isNotEmpty()) loaded = true else if (loaded) onBack()
    }
    if (photos.isEmpty()) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val found = remember(photos.isEmpty()) { photos.indexOfFirst { it.photo.id == startId } }
    // foto già eliminata (es. da un'altra schermata): si torna indietro invece di mostrarne un'altra
    if (found < 0) {
        LaunchedEffect(Unit) { onBack() }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val start = found
    val pager = rememberPagerState(initialPage = start) { photos.size }
    val current = photos[pager.currentPage.coerceIn(0, photos.lastIndex)].photo
    var sheet by rememberSaveable { mutableStateOf(if (openReplace) "replace" else null) } // "replace" | "delete"
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { photos[it].photo.id }) { page ->
            FullPhoto(photos[page].photo)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
            Column(Modifier.glass(MaterialTheme.shapes.medium).padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                Text(longDay(current.date).replaceFirstChar { it.titlecase(Italian) }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${poseLabel(current.pose)} · qualità ${(current.qualityScore * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, bottom = bottom + Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (error != null) {
                Text(
                    error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(Spacing.md),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                if (busy) CircularProgressIndicator(Modifier.size(Size.statusBadge), color = MaterialTheme.colorScheme.primary)
                PlateauSecondaryButton("Sostituisci", icon = PlateauIcons.Swap, enabled = !busy, onClick = { onDismissError(); sheet = "replace" }, modifier = Modifier.weight(1f))
                PlateauSecondaryButton("Elimina", icon = PlateauIcons.Trash, enabled = !busy, onClick = { onDismissError(); sheet = "delete" }, modifier = Modifier.weight(1f))
            }
        }
    }

    when (sheet) {
        "replace" -> FilterSheet(title = "Sostituisci la foto", onDismiss = { sheet = null }) {
            Text(
                "Data e posa restano quelle di ${longDay(current.date)}. L'analisi si rifà sulla foto nuova.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PlateauSecondaryButton("Scatta adesso", icon = PlateauIcons.Camera, onClick = { sheet = null; onRetake(current.id, CapturePose.entries.firstOrNull { it.name.equals(current.pose, ignoreCase = true) } ?: CapturePose.FRONT) }, modifier = Modifier.fillMaxWidth())
            PlateauSecondaryButton("Dalla galleria", icon = PlateauIcons.Gallery, onClick = { sheet = null; onPickFromGallery(current.id) }, modifier = Modifier.fillMaxWidth())
        }
        "delete" -> FilterSheet(title = "Eliminare la foto?", onDismiss = { sheet = null }) {
            Text(deleteQuestion(current.date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PlateauSecondaryButton("Annulla", onClick = { sheet = null }, modifier = Modifier.weight(1f))
                PlateauSecondaryButton("Elimina", icon = PlateauIcons.Trash, onClick = { sheet = null; onDelete(current.id) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FullPhoto(photo: BodyPhoto) {
    val exists = remember(photo.filePath) { File(photo.filePath).exists() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (exists) AsyncImage(model = File(photo.filePath), contentDescription = "Foto di ${longDay(photo.date)}", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        else Icon(PlateauIcons.BodyOutline, contentDescription = "Foto di ${longDay(photo.date)}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight))
    }
}

private val SamplePhotos = listOf(
    PhotoReport(BodyPhoto("a", 1_765_700_000_000, "front", "/none/a.jpg", 0.92, "BULK"), null),
    PhotoReport(BodyPhoto("b", 1_765_100_000_000, "side", "/none/b.jpg", 0.8, "BULK"), null),
)

@Preview(name = "Foto chiaro")
@Composable
private fun ViewerLightPreview() = PlateauTheme(darkTheme = false) { ViewerContent(SamplePhotos, "a", false, null, {}, { _, _ -> }, {}, {}, {}) }

@Preview(name = "Foto scuro")
@Composable
private fun ViewerDarkPreview() = PlateauTheme(darkTheme = true) { ViewerContent(SamplePhotos, "a", false, null, {}, { _, _ -> }, {}, {}, {}) }
