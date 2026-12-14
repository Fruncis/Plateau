package com.plateau.app.ui.photo.capture

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.domain.service.CheckAdvice
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.delay

private const val TooltipMillis = 4_000L
private const val DiamondDegrees = 45f

/**
 * Controlli dal vivo sopra l'anteprima: una colonna di icone con il segno di stato
 * (spunta = ok, rombo = da migliorare, croce = da correggere). Il tocco apre il fumetto
 * con cosa indica e cosa fare; si chiude toccando fuori o da solo dopo 4 secondi.
 */
@Composable
fun CheckOverlay(checks: List<CaptureCheck>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf<String?>(null) }
    val selected = checks.firstOrNull { it.id == open }
    LaunchedEffect(open) {
        if (open != null) {
            delay(TooltipMillis)
            open = null
        }
    }
    Box(modifier.fillMaxSize()) {
        if (selected != null) {
            // tocco fuori dal fumetto: lo chiude
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Chiudi il consiglio",
                ) { open = null },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                checks.forEach { check ->
                    CheckChip(check, active = check.id == open) { open = if (open == check.id) null else check.id }
                }
            }
            val index = checks.indexOf(selected)
            AnimatedVisibility(
                visible = selected != null,
                enter = fadeIn(Motion.enter()),
                exit = fadeOut(Motion.exit()),
                modifier = Modifier.offset(y = (Size.checkChip + Spacing.md) * index.coerceAtLeast(0)),
            ) {
                if (selected != null) CheckTooltip(selected)
            }
        }
    }
}

@Composable
private fun CheckChip(check: CaptureCheck, active: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(Size.checkChip)
            .glass(CircleShape)
            .then(if (active) Modifier.border(Size.choiceBorder, primary, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = "Cosa indica", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            iconFor(check.id),
            contentDescription = "${check.label}: ${statusWord(check.status)}",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(Size.icon),
        )
        StatusBadge(check.status, Modifier.align(Alignment.TopEnd))
    }
}

/** Forma + colore, così lo stato si legge anche senza distinguere i colori. */
@Composable
private fun StatusBadge(status: CheckStatus, modifier: Modifier = Modifier) {
    val extras = PlateauTheme.extras
    val scheme = MaterialTheme.colorScheme
    val (color, icon, onColor) = when (status) {
        CheckStatus.OK -> Triple(extras.progress, PlateauIcons.Check, extras.onProgress)
        CheckStatus.WARN -> Triple(scheme.primary, PlateauIcons.Exclaim, scheme.onPrimary)
        CheckStatus.FAIL -> Triple(scheme.error, PlateauIcons.Close, scheme.onError)
    }
    val diamond = status == CheckStatus.WARN
    Box(
        modifier
            .size(Size.statusBadge)
            .then(if (diamond) Modifier.rotate(DiamondDegrees) else Modifier)
            .clip(if (diamond) RoundedCornerShape(Spacing.xs) else CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = onColor,
            modifier = Modifier.size(Size.statusBadge - Spacing.xs).then(if (diamond) Modifier.rotate(-DiamondDegrees) else Modifier),
        )
    }
}

@Composable
private fun CheckTooltip(check: CaptureCheck) {
    Column(
        Modifier
            .widthIn(max = Size.tooltipWidth)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surface)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(check.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (check.status != CheckStatus.OK) {
            Text(CheckAdvice.advice(check), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** La frase grande sopra l'anteprima: cosa sistemare per primo. */
@Composable
fun CheckHeadline(checks: List<CaptureCheck>, modifier: Modifier = Modifier) {
    Text(
        CheckAdvice.headline(checks),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .glass(MaterialTheme.shapes.medium)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    )
}

private fun statusWord(status: CheckStatus) = when (status) {
    CheckStatus.OK -> "va bene"
    CheckStatus.WARN -> "da migliorare"
    CheckStatus.FAIL -> "da correggere"
}

private fun iconFor(id: String): ImageVector = when (id) {
    "framing" -> PlateauIcons.Framing
    "distance" -> PlateauIcons.Distance
    "light" -> PlateauIcons.Sun
    "exposure" -> PlateauIcons.Exposure
    "shadows" -> PlateauIcons.Shadow
    "pose" -> PlateauIcons.User
    "time" -> PlateauIcons.Clock
    else -> PlateauIcons.Info
}

private val PreviewChecks = listOf(
    CaptureCheck("framing", "Corpo intero nell'inquadratura", CheckStatus.OK, "Il corpo occupa l'82% dell'altezza"),
    CaptureCheck("distance", "Stessa distanza dell'ultima foto", CheckStatus.OK, "Differenza 3%"),
    CaptureCheck("light", "Luce frontale e uniforme", CheckStatus.OK, "Equilibrio tra i due lati 91%"),
    CaptureCheck("exposure", "Esposizione", CheckStatus.WARN, "Luminosità del corpo 71%"),
    CaptureCheck("shadows", "Niente ombre dure", CheckStatus.FAIL, "Bordi duri sul 24% del corpo"),
)

@Preview(name = "Controlli · scuro", widthDp = 360, heightDp = 420)
@Composable
private fun CheckOverlayDarkPreview() = PlateauTheme(darkTheme = true) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(Spacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            CheckHeadline(PreviewChecks)
            CheckOverlay(PreviewChecks)
        }
    }
}

@Preview(name = "Controlli · chiaro", widthDp = 360, heightDp = 420)
@Composable
private fun CheckOverlayLightPreview() = PlateauTheme(darkTheme = false) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(Spacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            CheckHeadline(PreviewChecks)
            CheckOverlay(PreviewChecks)
        }
    }
}
