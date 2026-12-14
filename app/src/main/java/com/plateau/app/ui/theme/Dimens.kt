package com.plateau.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object Spacing { // griglia da 4/8 dp
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp // margine laterale delle schermate (come nel brand)
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

object Size {
    val none = 0.dp
    val hairline = 1.dp      // bordo del vetro, divisori
    val glow = 14.dp         // ombra colorata del bottone primario
    val glowLarge = 18.dp    // ombra della tab bar
    val glowSmall = 6.dp     // ombra dell'orb
    val minTouch = 44.dp
    val buttonHeight = 52.dp
    val workoutBarInset = 72.dp // spazio in più quando c'è la barra "Allenamento in corso" sopra la tab bar
    val tabBarHeight = 96.dp // spazio riservato in fondo alle schermate per la tab bar flottante (pillola + margini)
    val tabBarPill = 64.dp   // altezza della pillola di vetro
    val tabBarItem = 48.dp   // cerchio di ogni voce

    val icon = 20.dp
    val iconSmall = 16.dp
    val iconButton = 44.dp   // bottone tondo di vetro
    val avatar = 40.dp

    val orb = 40.dp          // OrbIcon nelle card metriche
    val orbSmall = 28.dp     // OrbIcon nelle righe
    val orbLarge = 56.dp     // OrbIcon nella pillola grande del carosello
    val dot = 10.dp          // pallino del giorno nelle schede

    val weekRing = 32.dp
    val weekRingStroke = 4.dp
    val timerRing = 64.dp
    val timerRingStroke = 6.dp
    val check = 24.dp

    val setRowMin = 48.dp
    val chipMinHeight = 28.dp
    val sparkWidth = 72.dp
    val sparkHeight = 26.dp
    val chartHeight = 88.dp
    val photoFrame = 140.dp
    val carouselSmallWidth = 60.dp
    val carouselSmallHeight = 92.dp
    val carouselLargeWidth = 104.dp
    val carouselLargeHeight = 150.dp
    val emptyArt = 120.dp
    val recommendTile = 168.dp // card del carosello "Consigliati per te"
    val trendChart = 140.dp    // grafico e1RM grande in Progressi
    val compareHandle = 36.dp  // maniglia del confronto prima/dopo in Foto
    val compareHeight = 220.dp // cornice del confronto prima/dopo
    val bodyOutlineWidth = 48.dp
    val bodyOutlineHeight = 72.dp
    val ringSize = 120.dp           // anello di completamento
    val ringStroke = 12.dp          // spessore dell'anello
    val chartHeightCompact = 160.dp // grafico volume
    val chartLine = 2.dp            // linea dati e linea target
    val chartPoint = 4.dp           // raggio dei punti
    val chartGrid = 1.dp            // linee della griglia
    val chartDash = 6.dp            // trattino della linea target
    val choiceBorder = 1.5.dp     // bordo delle scelte (continuo se scelto, tratteggiato se no)
    val levelBars = 20.dp         // barrette del livello
    val levelBarsHeight = 14.dp
    val reliabilityDot = 6.dp     // pallino dell'affidabilità
    val compareCompact = 160.dp   // confronto prima/dopo nel report compatto
    val regionTile = 76.dp        // riquadro di una regione nella griglia Muscoli
    val countdown = 96.dp    // cerchio del conto alla rovescia sulla fotocamera
    val checkChip = 48.dp    // icona di un controllo sopra l'anteprima
    val statusBadge = 18.dp  // segno di stato (spunta, rombo, croce) sull'icona del controllo
    val tooltipWidth = 240.dp // larghezza massima del fumetto di un controllo
}

val PlateauShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(16.dp),  // righe serie, cornici, input
    medium = RoundedCornerShape(22.dp), // card di vetro
    large = RoundedCornerShape(24.dp),  // card principali
    extraLarge = RoundedCornerShape(32.dp), // bottom sheet
)
val PillShape = RoundedCornerShape(percent = 50) // bottoni, chip, tab bar
