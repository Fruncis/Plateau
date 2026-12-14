package com.plateau.app.ui.photo.gallery

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import coil.compose.AsyncImage
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.repository.PhotoReport
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.GlowMood
import com.plateau.app.ui.components.ScreenHeader
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Filters = listOf("Tutte", "Fronte", "Lato", "Schiena")
private val FilterPoses = listOf(null, CapturePose.FRONT, CapturePose.SIDE, CapturePose.BACK)
private val Italian = Locale.ITALIAN

internal fun poseLabel(pose: String): String = when (pose.lowercase()) {
    "side" -> "Lato"
    "back" -> "Schiena"
    else -> "Fronte"
}

private fun monthLabel(m: YearMonth): String =
    m.format(DateTimeFormatter.ofPattern("LLLL yyyy", Italian)).replaceFirstChar { it.titlecase(Italian) }

private fun dayLabel(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEE d", Italian)).replaceFirstChar { it.titlecase(Italian) }

@Composable
fun PhotoGalleryScreen(viewModel: PhotoGalleryViewModel, onBack: () -> Unit, onOpen: (photoId: String) -> Unit) {
    val groups by viewModel.groups.collectAsState()
    GalleryContent(groups, onBack, onOpen)
}

@Composable
internal fun GalleryContent(
    groups: List<Pair<YearMonth, List<PhotoReport>>>,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val pose = FilterPoses[filter]
    val shown = remember(groups, pose) {
        groups.map { (m, list) -> m to list.filter { pose == null || it.photo.pose.equals(pose.name, ignoreCase = true) } }
            .filter { it.second.isNotEmpty() }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    GlowBackdrop(mood = GlowMood.Studio) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = top + Spacing.sm, bottom = bottom + Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row { CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { ScreenHeader(title = "Le tue", accent = "foto") }
            item(span = { GridItemSpan(maxLineSpan) }) { SegmentedPill(Filters, filter, onSelect = { filter = it }) }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState("Nessuna foto qui", "Le foto che scatti compaiono in questa pagina, divise per mese.", Modifier.padding(vertical = Spacing.lg))
                }
            }
            shown.forEach { (month, list) ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "m-$month") {
                    Text(
                        monthLabel(month), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = Spacing.md),
                    )
                }
                items(list, key = { it.photo.id }) { r -> Thumb(r.photo, onClick = { onOpen(r.photo.id) }) }
            }
        }
    }
}

@Composable
private fun Thumb(photo: BodyPhoto, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val day = dayLabel(photo.date)
    val pose = poseLabel(photo.pose)
    val exists = remember(photo.filePath) { File(photo.filePath).exists() }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(shape)
                .border(Size.hairline, MaterialTheme.colorScheme.outline, shape)
                .clickable(onClickLabel = "Apri la foto", onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (exists) AsyncImage(model = File(photo.filePath), contentDescription = "$pose, $day", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(PlateauIcons.BodyOutline, contentDescription = "$pose, $day", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.bodyOutlineWidth, Size.bodyOutlineHeight))
            Text(
                pose, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.xs).glass(MaterialTheme.shapes.extraSmall).padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
            )
        }
        Text(day, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun sampleGroups(): List<Pair<YearMonth, List<PhotoReport>>> {
    fun r(id: String, pose: String) = PhotoReport(BodyPhoto(id, 1_765_700_000_000, pose, "/none/$id.jpg", 0.9, "BULK"), null)
    return listOf(
        YearMonth.of(2026, 12) to listOf(r("a", "front"), r("b", "side"), r("c", "back"), r("d", "front")),
        YearMonth.of(2026, 11) to listOf(r("e", "front"), r("f", "side")),
    )
}

@Preview(name = "Galleria chiaro")
@Composable
private fun GalleryLightPreview() = PlateauTheme(darkTheme = false) { GalleryContent(sampleGroups(), {}, {}) }

@Preview(name = "Galleria scuro")
@Composable
private fun GalleryDarkPreview() = PlateauTheme(darkTheme = true) { GalleryContent(sampleGroups(), {}, {}) }
