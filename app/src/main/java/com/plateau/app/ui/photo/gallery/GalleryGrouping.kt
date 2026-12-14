package com.plateau.app.ui.photo.gallery

import com.plateau.app.data.local.entity.BodyPhoto
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Foto per mese: prima il mese più recente, dentro ogni mese dalla più recente. */
fun groupByMonth(photos: List<BodyPhoto>, zone: ZoneId): List<Pair<YearMonth, List<BodyPhoto>>> =
    photos.sortedByDescending { it.date }
        .groupBy { YearMonth.from(Instant.ofEpochMilli(it.date).atZone(zone)) }
        .toList()
