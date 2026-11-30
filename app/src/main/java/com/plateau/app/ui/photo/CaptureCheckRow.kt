package com.plateau.app.ui.photo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing

/** Un controllo dello scatto (luce, ombre, inquadratura...): icona di stato, nome e dettaglio. Fotocamera e report. */
@Composable
fun CaptureCheckRow(check: CaptureCheck, modifier: Modifier = Modifier) {
    val extras = PlateauTheme.extras
    val ok = check.status == CheckStatus.OK
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
        Icon(
            if (ok) PlateauIcons.Check else PlateauIcons.Info,
            contentDescription = when (check.status) {
                CheckStatus.OK -> "Va bene"
                CheckStatus.WARN -> "Da migliorare"
                CheckStatus.FAIL -> "Da correggere"
            },
            tint = if (ok) extras.progressText else extras.accentText,
            modifier = Modifier.size(Size.icon),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(check.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
