package com.plateau.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.plateau.app.ui.theme.PillShape
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

/**
 * Chip a pillola: gruppo muscolare, filtro o stato. emphasized = true per il gruppo primario o il filtro attivo:
 * accento al 20% con testo accentText, mai Ember pieno (il pieno è riservato all'azione principale).
 * Con onClick diventa un filtro: area di tocco minima 48 dp, il disegno resta piccolo.
 */
@Composable
fun MuscleChip(
    label: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val extras = PlateauTheme.extras
    val bg = if (emphasized) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else extras.glassChip
    val fg = if (emphasized) extras.accentText else MaterialTheme.colorScheme.onSurface
    val base = if (onClick != null) {
        modifier.minimumInteractiveComponentSize().semantics { selected = emphasized }
    } else modifier
    Box(base, contentAlignment = Alignment.Center) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier
                .clip(PillShape)
                .background(bg)
                .then(if (onClick != null) Modifier.clickable(role = Role.Checkbox, onClick = onClick) else Modifier)
                .padding(horizontal = Spacing.md, vertical = Spacing.xs + Spacing.xxs),
        )
    }
}
