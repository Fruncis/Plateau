package com.plateau.app.domain.service

import com.plateau.app.data.local.seed.CatalogSeed
import com.plateau.app.domain.model.ImportWarning
import com.plateau.app.domain.model.MatchStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlanImportParserTest {
    private val catalog = CatalogSeed.exercises
    private fun fixture(name: String) = javaClass.classLoader!!.getResource("import/$name")!!.readText()
    private fun parse(text: String) = PlanImportParser.parse(text, catalog)

    @Test fun italianMarkdown_parsesThreeDaysWithWeekdays() {
        val d = parse(fixture("scheda-it-markdown.md"))
        assertEquals(listOf(listOf(1), listOf(3), listOf(5)), d.days.map { it.weekdays })
        val items = d.days.flatMap { it.items }
        assertEquals(15, items.size)
        assertTrue("matched ${items.count { it.exercise != null }}", items.count { it.exercise != null } >= 13)
        val panca = d.days[0].items[0]
        assertEquals(listOf(4, 8, 10, 90), listOf(panca.sets, panca.repsMin, panca.repsMax, panca.restSec))
        assertEquals(60.0, panca.weightKg!!, 0.0)
        val rematore = d.days[1].items[1]
        assertEquals(listOf(4, 8, 8, 120), listOf(rematore.sets, rematore.repsMin, rematore.repsMax, rematore.restSec))
        val squat = d.days[2].items[0]
        assertEquals(listOf(5, 5, 5, 180), listOf(squat.sets, squat.repsMin, squat.repsMax, squat.restSec))
        assertEquals("Scheda Ipertrofia Autunno", d.suggestedName)
        assertTrue(d.notes.any { it.contains("riposo 2 minuti") })
    }

    @Test fun englishTables_parseTwoDays() {
        val d = parse(fixture("scheda-en-tabelle.md"))
        assertEquals(listOf(listOf(1), listOf(4)), d.days.map { it.weekdays })
        val bench = d.days[0].items[0]
        assertEquals("ex_panca_piana", bench.exercise?.id)
        assertEquals(listOf(4, 8, 10), listOf(bench.sets, bench.repsMin, bench.repsMax))
        assertEquals(70.0, bench.weightKg!!, 0.0)
        assertEquals(4, d.days[0].items.size)
        assertEquals(3, d.days[1].items.size)
    }

    @Test fun plainTextGiornoABC_parsesWithoutWeekdays() {
        val d = parse(fixture("scheda-giorni-abc.txt"))
        assertEquals(listOf("Giorno A", "Giorno B", "Giorno C"), d.days.map { it.label })
        assertTrue(d.days.all { it.weekdays.isEmpty() })
        assertEquals("ex_squat", d.days[0].items[0].exercise?.id)
        assertEquals(listOf(5, 5, 5), d.days[0].items[0].let { listOf(it.sets, it.repsMin, it.repsMax) })
        val pullUp = d.days[1].items[2]
        assertEquals("ex_pull_up", pullUp.exercise?.id)
        assertEquals("AMRAP", pullUp.notes)
        assertEquals("Durata 45 s", d.days[2].items[2].notes)
    }

    @Test fun messyText_handlesMultipleWeekdaysTyposSupersetsAndAmrap() {
        val d = parse(fixture("scheda-disordinata.txt"))
        assertEquals(listOf(listOf(1, 4), listOf(2, 5)), d.days.map { it.weekdays })
        val upper = d.days[0].items
        assertEquals("ex_panca_piana", upper[0].exercise?.id)
        assertEquals(MatchStatus.FUZZY, upper[0].match)
        assertEquals("Superset A", upper[0].notes)
        assertTrue(upper.first { it.rawName.startsWith("Curl") }.notes!!.contains("AMRAP"))
        val mystery = upper.first { it.rawName == "Esercizio misterioso" }
        assertNull(mystery.exercise)
        assertEquals(90, mystery.restSec)
        assertEquals(90.0, d.days[1].items[0].weightKg!!, 0.0)
        assertTrue(d.notes.any { it.startsWith("riscaldamento") })
    }

    @Test fun missingPrescription_appliesDefaultsAndWarns() {
        val d = parse("## Lunedì\nPanca piana\nCurl manubri")
        val panca = d.days[0].items[0]
        assertEquals(listOf(3, 8, 12, 120), listOf(panca.sets, panca.repsMin, panca.repsMax, panca.restSec))
        assertTrue(panca.usedDefaults)
        assertEquals(75, d.days[0].items[1].restSec)
        assertTrue(ImportWarning.DefaultsApplied("Panca piana") in d.warnings)
    }

    @Test fun firstNonDayHeading_becomesSuggestedName() =
        assertEquals("La mia scheda", parse("# La mia scheda\n## Lunedì\nSquat 5x5").suggestedName)

    @Test fun noExercisesFound_returnsDraftWithWarningsAndNoCrash() {
        val d = parse("12345\n----\n!!!")
        assertTrue(d.days.all { it.items.isEmpty() })
        assertTrue(d.warnings.isNotEmpty())
    }

    @Test fun emptyInput_returnsEmptyDraft() {
        val d = parse("")
        assertTrue(d.days.isEmpty()); assertNull(d.suggestedName)
    }

    @Test fun garbageInput_neverThrows() {
        val random = Random(42)
        repeat(200) {
            val text = String(CharArray(random.nextInt(0, 400)) { random.nextInt(0, 0x2FF).toChar() })
            assertNotNull(parse(text))
        }
    }

    @Test(timeout = 2_000) fun largeInput_10kLines_completesQuickly() {
        val block = fixture("scheda-it-markdown.md")
        val text = buildString { while (count { it == '\n' } < 10_000) append(block).append('\n') }
        assertTrue(parse(text).days.isNotEmpty())
    }

    @Test(timeout = 2_000) fun veryLongLine_doesNotHang() {
        parse("## Lunedì\n" + "Panca piana 4x8 ".repeat(700))
    }
}
