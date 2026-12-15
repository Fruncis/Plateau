package com.plateau.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.pressScale

/** Superficie di vetro del brand: velo traslucido + bordo chiaro da 1 dp. */
@Composable
fun Modifier.glass(shape: Shape = MaterialTheme.shapes.medium): Modifier {
    val extras = PlateauTheme.extras
    return this.clip(shape).background(extras.glass).border(Size.hairline, extras.glassBorder, shape)
}

/**
 * Card di vetro, raggio 22 dp. Con onClick diventa premibile e scende a 0.985 (Motion: card o riga premuta).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    shape: Shape = MaterialTheme.shapes.medium,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.md + Spacing.xxs, vertical = Spacing.md), // 14 × 12 come nel brand
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.sm),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val base = modifier.fillMaxWidth()
    val clickable = if (onClick != null) {
        base.pressScale(interaction, pressedScale = 0.985f).glass(shape)
            .clickable(interactionSource = interaction, indication = null, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else base.glass(shape)
    Column(clickable.padding(contentPadding), verticalArrangement = verticalArrangement, content = content)
}

/** Bottone tondo di vetro da 44 dp (indietro, aggiungi, filtri, altro). */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    badge: Int = 0,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(modifier) {
        Box(
            Modifier
                .size(Size.iconButton)
                .pressScale(interaction, pressedScale = 0.92f)
                .glass(PillShape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(Size.icon)) }
        if (badge > 0) {
            Text(
                badge.toString(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing),
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(PillShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = Spacing.xs + Spacing.xxs, vertical = Spacing.xxs),
            )
        }
    }
}

/** Etichetta maiuscola spaziata sopra titoli e gruppi ("Progressi", "Archivio"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

/**
 * Intestazione di schermata come nel brand: titolo serif, azione tonda a destra.
 * [eyebrow] solo quando aggiunge un'informazione che il titolo non dà ("Scheda attiva", il muscolo dell'esercizio):
 * la tab bar dice già in che sezione sei. [accent] è la firma in corsivo: usala dove la frase la regge, non su ogni titolo.
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    accent: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val accentColor = PlateauTheme.extras.accentText
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (eyebrow != null) SectionLabel(eyebrow)
            Text(
                buildAnnotatedString {
                    append(title)
                    if (accent != null) {
                        append(" ")
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = accentColor)) { append(accent) }
                    }
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (trailing != null) Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), content = trailing)
    }
}

/** Campo di ricerca a pillola di vetro, con icona e un'azione a destra (es. filtri). */
@Composable
fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Size.buttonHeight)
            .glass(PillShape)
            .padding(start = Spacing.lg, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(PlateauIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.icon))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = color),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    inner()
                }
            },
        )
        trailing?.invoke()
    }
}

/** Selettore a pillola con voci di pari peso (es. Bulk / Cut / Mantenimento). La voce attiva è piena nel colore del testo. */
@Composable
fun SegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().glass(PillShape).padding(Spacing.xs).selectableGroup()) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, Motion.standard(Motion.Duration.short), label = "segBg")
            val fg by animateColorAsState(if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant, Motion.standard(Motion.Duration.short), label = "segFg")
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = Size.minTouch)
                    .clip(PillShape)
                    .background(bg)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.titleSmall, color = fg) }
        }
    }
}

/** Campo di testo di vetro a una riga (nomi di scheda e giorni). */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    singleLine: Boolean = true,
) {
    // Più righe (testo incollato): testo più piccolo e in alto
    val style = if (singleLine) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = keyboardOptions,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Size.minTouch)
            .glass(MaterialTheme.shapes.small),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.md), contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                if (value.isEmpty()) Text(placeholder, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        },
    )
}
