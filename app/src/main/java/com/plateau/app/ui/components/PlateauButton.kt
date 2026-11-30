package com.plateau.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import com.plateau.app.ui.theme.pressScale

/**
 * Azione principale della schermata: una sola per schermata. Pillola piena nel colore d'azione con il suo bagliore.
 * Passa Modifier.fillMaxWidth() per la versione a tutta larghezza.
 * Movimento: mentre è premuto scende a 0.97 con una molla rapida e torna a 1 al rilascio.
 */
@Composable
fun PlateauButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val primary = MaterialTheme.colorScheme.primary
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier
            .pressScale(interaction)
            .heightIn(min = Size.buttonHeight)
            .shadow(
                elevation = if (enabled) Size.glow else Size.none,
                shape = PillShape,
                ambientColor = primary.copy(alpha = 0.2f),
                spotColor = primary.copy(alpha = 0.45f),
            ),
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = Spacing.xxl),
        colors = ButtonDefaults.buttonColors(
            containerColor = primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = PlateauTheme.extras.glassChip,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) { ButtonContent(text, icon) }
}

/** Azione secondaria: pillola di vetro con bordo nel colore d'azione. Usala quando la schermata ha già (o non deve avere) un'azione piena. */
@Composable
fun PlateauSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.pressScale(interaction).heightIn(min = Size.minTouch),
        shape = PillShape,
        border = BorderStroke(Size.hairline, MaterialTheme.colorScheme.primary),
        contentPadding = PaddingValues(horizontal = Spacing.lg),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = PlateauTheme.extras.glass,
            contentColor = PlateauTheme.extras.accentText,
        ),
    ) { ButtonContent(text, icon, small = true) }
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector?, small: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(if (small) Size.iconSmall else Size.icon))
        Text(text, style = if (small) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge)
    }
}
