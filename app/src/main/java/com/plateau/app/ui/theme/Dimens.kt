package com.plateau.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object Spacing { // griglia da 4/8 dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp // margine laterale delle schermate
    val xxl = 24.dp
    val xxxl = 32.dp
}

object Size {
    val minTouch = 44.dp
    val buttonHeight = 56.dp
    val tabBarHeight = 84.dp // spazio riservato in fondo alle schermate per la tab bar flottante
    val tabBarPill = 64.dp   // altezza della pillola di vetro
    val tabBarItem = 48.dp   // cerchio di ogni voce
    // Grafici di Progressi
    val ringSize = 120.dp          // anello di completamento
    val ringStroke = 12.dp         // spessore dell'anello
    val chartHeight = 200.dp       // grafico e1RM
    val chartHeightCompact = 160.dp // grafico volume
    val chartLine = 2.dp           // linea dati e linea target
    val chartPoint = 4.dp          // raggio dei punti
    val chartGrid = 1.dp           // linee della griglia
    val chartDash = 6.dp           // trattino della linea target
}

val PlateauShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),  // campi di input, riga serie
    medium = RoundedCornerShape(18.dp), // bottoni, card piccole
    large = RoundedCornerShape(24.dp),  // card principali
    extraLarge = RoundedCornerShape(28.dp),
)
val PillShape = RoundedCornerShape(percent = 50) // chip
