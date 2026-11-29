package com.plateau.app.ui.photo

import java.util.Locale

/** Formati del report: decimali con la virgola, segno meno tipografico (U+2212), margine sempre presente. */
object ReportFormat {
    private const val MINUS = '−'

    fun change(changePercent: Double, margin: Double): String {
        val sign = if (changePercent < 0) MINUS.toString() else "+"
        return "$sign${oneDecimal(kotlin.math.abs(changePercent))}% ±${oneDecimal(margin)}"
    }

    fun kcal(value: Double): String = String.format(Locale.ITALIAN, "%,d", Math.round(value))

    fun grams(value: Double): String = "${Math.round(value)} g"

    private fun oneDecimal(v: Double) = String.format(Locale.ITALIAN, "%.1f", v)

    const val DISCLAIMER = "Stima indicativa, non è un consiglio medico"
}
