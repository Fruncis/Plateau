package com.plateau.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.ui.navigation.Destination
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Barra a cinque voci; [selected] deriva dal back stack (vedi [Destination.tabFor]). */
@Composable
fun BottomNavBar(selected: Destination?, onDestinationClick: (Destination) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(Size.tabBarHeight),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Destination.tabs.forEach { destination ->
                BottomNavItem(destination, destination == selected) { onDestinationClick(destination) }
            }
        }
    }
}

@Composable
private fun RowScope.BottomNavItem(destination: Destination, isSelected: Boolean, onClick: () -> Unit) {
    val icon = when (destination) {
        Destination.Plans -> Icons.Filled.Description
        Destination.Discover -> Icons.Filled.Search
        Destination.Progress -> Icons.AutoMirrored.Filled.TrendingUp
        Destination.Photo -> Icons.Filled.CameraAlt
        else -> Icons.Filled.Event
    }
    // Il tab attivo ha colore e testo in grassetto (non solo il colore).
    val color = if (isSelected) PlateauTheme.extras.accentText else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .padding(Spacing.xs),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(Spacing.xxl), tint = color)
            Text(
                text = destination.label,
                style = if (isSelected) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}

@Preview(name = "Barra scuro")
@Composable
private fun BottomNavDark() = PlateauTheme(darkTheme = true) { BottomNavBar(Destination.Home) {} }

@Preview(name = "Barra chiaro")
@Composable
private fun BottomNavLight() = PlateauTheme(darkTheme = false) { BottomNavBar(Destination.Plans) {} }
