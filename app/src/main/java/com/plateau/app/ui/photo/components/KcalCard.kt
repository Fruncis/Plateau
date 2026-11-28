package com.plateau.app.ui.photo.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.plateau.app.domain.model.KcalTarget
import com.plateau.app.domain.service.BlockReason
import com.plateau.app.domain.service.KcalAdvice
import com.plateau.app.ui.photo.ReportFormat
import com.plateau.app.ui.theme.NumberDisplay
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Spacing

/** Obiettivo calorico globale (mai per una parte del corpo), sempre con l'avviso accanto ai numeri. */
@Composable
fun KcalCard(advice: KcalAdvice, onEnterWeight: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("Kcal giornaliere", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            when (advice) {
                is KcalAdvice.Allowed -> Allowed(advice.target)
                KcalAdvice.NeedsWeight -> {
                    Text("Serve il peso di oggi per calcolare l'obiettivo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onEnterWeight) { Text("Inserisci il peso") }
                }
                is KcalAdvice.Blocked -> Text(blockMessage(advice.reason), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Allowed(t: KcalTarget) {
    Text("${ReportFormat.kcal(t.targetKcal)} kcal", style = NumberDisplay, color = MaterialTheme.colorScheme.onSurface)
    Text(ReportFormat.DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Macro("Proteine", t.proteinGrams); Macro("Carboidrati", t.carbGrams); Macro("Grassi", t.fatGrams)
    }
    Text(
        "Metabolismo basale ${ReportFormat.kcal(t.bmr)} kcal · dispendio stimato ${ReportFormat.kcal(t.tdee)} kcal",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Macro(label: String, grams: Double) = Column {
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(ReportFormat.grams(grams), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

internal fun blockMessage(reason: BlockReason): String = when (reason) {
    BlockReason.UNDER_18 -> "Per chi ha meno di 18 anni non diamo obiettivi calorici: parlane con un medico o un nutrizionista."
    BlockReason.LOW_BMI_FOR_CUT -> "Con il tuo indice di massa corporea non proponiamo un deficit calorico. Valuta l'obiettivo Volume o chiedi a un professionista."
    BlockReason.MISSING_PROFILE -> "Completa il profilo (sesso, anno di nascita, altezza) per calcolare l'obiettivo."
}

private val PreviewTarget = KcalAdvice.Allowed(KcalTarget(1780.0, 2759.0, 2345.0, 176.0, 266.0, 65.0, "CUT"))

@Preview(name = "Kcal scuro")
@Composable
private fun KcalDark() = PlateauTheme(darkTheme = true) { KcalCard(PreviewTarget) {} }

@Preview(name = "Kcal chiaro")
@Composable
private fun KcalLight() = PlateauTheme(darkTheme = false) { KcalCard(KcalAdvice.Blocked(BlockReason.UNDER_18)) {} }
