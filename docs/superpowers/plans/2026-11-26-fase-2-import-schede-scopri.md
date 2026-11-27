# Fase 2: import delle schede da testo, profilo minimo, Scopri con consigli. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** L'utente importa una scheda da un file `.md`/`.txt` (o da testo condiviso o incollato) con una struttura qualsiasi, la rivede e la salva come scheda; al primo avvio imposta un profilo minimo; in Scopri filtra gli esercizi per gruppo muscolare e difficoltà, vede consigli basati sui "buchi" della sua scheda e li aggiunge alla scheda.

**Architecture:** Pipeline di import a stadi puri e testabili in JVM (normalizzazione → segmentazione in giorni → parsing della riga → associazione al catalogo), con revisione obbligatoria prima del salvataggio (ADR-002, opzione ibrida senza LLM). I consigli di Scopri sono un motore di punteggio puro. Il testo importato non viaggia più nella rotta di navigazione: sta in un file della cache identificato da un `importId`. Nessun cambio di schema Room.

**Tech Stack:** Kotlin 2.0.20, Room (KSP), Hilt, DataStore, Jetpack Compose Material3 + Navigation Compose, Storage Access Framework, JUnit4, Robolectric.

**Spec:** `README.md` (sezione Roadmap, Fase 2); ADR-002 (import flessibile) e ADR-005 (catalogo e Scopri) dell'architettura di Plateau; `Plateau-diagnostica-build.md`. **Dipendenza:** Fase 1 completata (servono `PlanRepository.createManualPlan`, `addExercise`, `activate`, `getActivePlanDetail`).

## Stato di partenza (verificato nel codice)

- **L'import esistente fa un'altra cosa.** `ImportParser` legge lo *storico* di allenamenti in formato Strong ("Esercizio 3x10 80kg") e `ImportReviewViewModel.onConfirmImport` crea una `WorkoutSession` con `SetLog`. La spec chiede l'import di una *scheda*: giorni della settimana, range di ripetizioni ("4x8-10"), recuperi, superset, Markdown, tabelle, "Giorno A/B". Nel modello `ParsedWorkout` non ci sono giorni, range né recuperi.
- Non esiste un selettore di file: nessun uso del Storage Access Framework; nessun punto d'ingresso dalla schermata Schede alla rotta di import.
- Il testo intero viaggia nell'argomento della rotta (`import-review/{input}` con `Uri.encode(input)`): un file di qualche centinaio di righe supera i limiti.
- Il "fallback LLM" è uno stub che restituisce sempre `null`.
- `PlanDayDao.getByWeekday` restituisce un solo giorno: due giorni della stessa scheda sullo stesso weekday non sono ammessi.
- **Scopri:** filtri per gruppo, attrezzatura, difficoltà, pattern e ricerca esistono (`getFiltered` considera gruppo primario e secondario). I consigli però usano i log degli ultimi 7 giorni con un target fisso di 10 serie: per un utente nuovo ogni gruppo risulta al 100% di deficit. Ignorano scheda, livello e attrezzatura. Manca l'azione "Aggiungi alla scheda". Sulla card il `MuscleChip` mostra l'attrezzatura, non il gruppo muscolare richiesto dalla spec.
- Non esiste un onboarding: nessuna riga `UserProfile` viene mai creata, ma livello e attrezzatura servono a Scopri (e alle Fasi 3 e 4).

## Global Constraints

- **Percorsi:** relativi a `app/src/main/java/com/plateau/app/` (test in `app/src/test/java/com/plateau/app/`).
- **Cancello di compilazione.** Ogni task termina con `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` verdi prima del commit.
- **Hilt, date, serializzazione, UI:** come nella Fase 1 (`javax.inject.Singleton`, `::class` senza `.java`, `@HiltViewModel`, `java.time`, solo tipi `@Serializable`, token del tema, una sola azione primaria per schermata).
- **Revisione obbligatoria.** L'import non salva mai una scheda senza passare dalla schermata di revisione.
- **Nessuna associazione silenziosa.** Un nome viene associato automaticamente solo con distanza di edit entro `max(1, lunghezza / 5)` e confidenza ≥ 0,7 (soglie di questo piano, in `MatcherThresholds`); altrimenti la riga resta da risolvere con suggerimenti.
- **Limiti del testo.** File e testo incollato: massimo 1 MiB (decisione di questo piano). Nessuna regex con backtracking catastrofico: ogni parser lavora in tempo lineare sulla lunghezza della riga.
- **Fallback LLM fuori scope.** Si rimuovono lo stub e il commento sul timeout; un fallback cloud richiede un proxy backend (ADR-002) e sarà un piano a parte.
- **Privacy del testo.** Il testo importato sta solo in `cacheDir/import/` e viene cancellato a fine import, annullamento o dopo 24 ore.
- **Weekday:** 1 = lunedì ... 7 = domenica; `null` per i giorni senza data. Un weekday compare al più una volta per scheda.

## Review Focus

1. **File diversi da quelli attesi:** UTF-8 con BOM, Windows-1252 (accenti da editor Windows), UTF-16, fine riga CRLF, tabelle Markdown, titoli, righe di note ("riposo 2 minuti tra le serie"). Gli accenti non si perdono e le note non diventano esercizi. Test: `decode_*` (Task 5), `noteLine_isNote` (Task 3), `table_*` (Task 2).
2. **Testo enorme o ostile:** file da 10 MB, riga da 10.000 caratteri, contenuto binario: rifiutato o elaborato in tempo, senza crash né ANR. Test: `read_overLimit_returnsTooLarge` (Task 5), `veryLongLine_doesNotHang`, `garbageInput_neverThrows`, `largeInput_10kLines_completesQuickly` (Task 4).
3. **Esercizi non riconosciuti o ambigui:** l'utente sceglie dal catalogo, crea un esercizio o ignora la riga; mai un'associazione sbagliata a bassa confidenza. Test: `ambiguous_returnsCandidates`, `belowThreshold_isNone` (Task 1), `confirm_withNoResolvedItems_isDisabled` (Task 7).
4. **Giorni con weekday duplicati, multipli o assenti:** nessuna violazione dell'unicità del weekday, "Lun/Gio" diventa due giorni, i giorni senza weekday si salvano con `null`. Test: `weekdayChange_toDuplicate_isRejected`, `confirm_expandsMultiWeekdayDay`, `daysWithoutWeekday_arePersistedWithNull` (Task 7).
5. **Processo ucciso o doppio tocco durante la revisione:** la bozza è ancora disponibile (file in cache) e viene creata una sola scheda. Test: `draft_survivesNewInstance` (Task 6), `confirm_twice_createsSinglePlan` (Task 7).

---

### Task 0: Precondizioni

**Files:**
- Modify: nessuno

- [ ] **Step 1: Verificare che la Fase 1 sia completata:** `./gradlew clean :app:assembleDebug :app:testDebugUnitTest` verde; esistono `PlanRepository.createManualPlan`, `addExercise`, `activate`, `getActivePlanDetail` e `TestDb.create()`.
- [ ] **Step 2: Congelare i test dell'import attuale:** copiare in un file di appunti i casi di `ImportParserTest` che riguardano l'associazione dei nomi (alias EN→IT, refuso suggerito, nome sconosciuto): saranno migrati nel Task 1. Gli altri (formato Strong, drop set, RPE) riguardano un altro formato e vengono eliminati nel Task 6.

---

### Task 1: ExerciseMatcher (associazione dei nomi al catalogo)

**Files:**
- Create: `domain/service/ExerciseMatcher.kt`, `domain/service/MatcherThresholds.kt`
- Test: `domain/service/ExerciseMatcherTest.kt` (catalogo fittizio di 4-5 esercizi con alias)

**Interfaces:**
- Consumes: `Exercise` (campi `name`, `aliases` = array JSON di stringhe, `isCompound`).
- Produces: `sealed interface MatchResult { data class Exact(val exercise: Exercise) : MatchResult; data class Fuzzy(val exercise: Exercise, val confidence: Double) : MatchResult; data class Ambiguous(val candidates: List<Exercise>) : MatchResult; data class None(val suggestions: List<Exercise>) : MatchResult }`; `object ExerciseMatcher { fun normalize(text: String): String; fun match(input: String, catalog: List<Exercise>): MatchResult }`.

- [ ] **Step 1: Write the failing tests:**
  - `normalize_lowercasesRemovesAccentsAndPunctuation` ("Pànca  Piana!" → "panca piana").
  - `exactName_caseInsensitive`; `exactAlias_enToIt` ("Bench press" → "Panca piana", migrato da `ImportParserTest`).
  - `accentsIgnored`; `aliasesWithInvalidJson_areIgnoredWithoutCrash`.
  - `typoWithinThreshold_isFuzzy_withConfidenceAtLeast07` ("Panca pina").
  - `inputWithExtraWords_matchesByTokens` ("Panca piana con bilanciere" → "Panca piana", `Fuzzy`).
  - `belowThreshold_isNone_withUpToThreeSuggestions` (migrato dal test sui refusi).
  - `ambiguous_returnsCandidates` (due esercizi con la stessa distanza minima).
  - `emptyInput_isNone`; `veryLongInput_doesNotHang` (10.000 caratteri, tempo limite 2 secondi).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ExerciseMatcherTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Estrarre e migliorare `findExercise`, `findSuggestions` e `levenshteinDistance` di `ImportParser`: normalizzazione (minuscolo con `Locale.ROOT`, rimozione dei diacritici con `Normalizer.NFD`, simboli sostituiti da spazio, spazi collassati); confronto con nome e alias; regola dei token (tutti i token del nome presenti nell'input → `Fuzzy` con confidenza 0,8); distanza di Levenshtein con le soglie di `MatcherThresholds`; confidenza = 1 − distanza / lunghezza massima.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: ExerciseMatcher con normalizzazione, alias e soglie"`

---

### Task 2: Normalizzazione del testo e segmentazione in giorni

**Files:**
- Create: `domain/service/PlanTextNormalizer.kt`, `domain/service/DaySegmenter.kt`
- Test: `domain/service/PlanTextNormalizerTest.kt`, `domain/service/DaySegmenterTest.kt`

**Interfaces:**
- Produces: `data class TextLine(val number: Int, val text: String, val isHeading: Boolean)`; `object PlanTextNormalizer { fun normalize(raw: String): List<TextLine> }`; `data class RawDay(val label: String, val weekdays: List<Int>, val lines: List<TextLine>)`; `object DaySegmenter { fun segment(lines: List<TextLine>): List<RawDay> }`.

- [ ] **Step 1: Write the failing tests:**
  - Normalizer: `markdownHeading_isHeadingWithoutHashes`; `bulletsAndNumberedMarkers_areStripped` ("- ", "* ", "• ", "1. ", "1) "); `boldItalicCodeAndLinks_areStripped`; `tableRow_isJoinedByCells` ("| Panca piana | 4x8-10 | 60kg |" → "Panca piana 4x8-10 60kg"); `tableSeparatorAndHeaderRows_areDropped`; `crlfAndMixedLineEndings`; `nonBreakingSpacesAndTypographicDashes_areNormalized` ("–", "—" → "-", "×" → "x"); `lineEndingWithColonAndNoDigits_isHeading` ("Lunedì:"); `emptyOrWhitespaceInput_returnsEmptyList`.
  - Segmenter: `italianWeekdayHeading` ("## Lunedì - Petto e Tricipiti" → weekdays [1], etichetta con il testo del titolo); `giornoA_withoutWeekday` ("Giorno A: Push" → weekdays vuoti); `englishWeekdays` ("Monday", "Wed"); `multipleWeekdaysInOneHeading` ("Lun/Gio" → [1, 4], "Lunedì e Giovedì" → [1, 4]); `dayLabelPatterns` ("Day 1", "Allenamento 2", "Workout B", "Seduta 3"); `noDayHeadings_returnsSingleDayGiorno1`; `nonDayHeadingBeforeFirstDay_isNotADay` (titolo della scheda); `abbreviationsOnlyAsWholeTokens` ("Mercoledì" ≠ "mer" dentro "mercato"); `contentBeforeFirstDay_goesToFirstDay`? No: le righe prima del primo giorno vengono scartate dalla segmentazione e restituite come titolo dal parser (Task 4).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PlanTextNormalizerTest" --tests "*DaySegmenterTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Nomi dei giorni: lunedì/lunedi/lun, martedì/martedi/mar, mercoledì/mercoledi/mer, giovedì/giovedi/gio, venerdì/venerdi/ven, sabato/sab, domenica/dom e gli equivalenti inglesi (monday/mon, tuesday/tue, wednesday/wed, thursday/thu, friday/fri, saturday/sat, sunday/sun), riconosciuti solo come parole intere in una riga di titolo o all'inizio di una riga seguita da `:` o `-`. Un titolo è un giorno se contiene un weekday o corrisponde ai modelli `giorno X`, `day N`, `allenamento N`, `workout X`, `seduta N`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: normalizzazione del testo e segmentazione in giorni"`

---

### Task 3: ExerciseLineParser (la riga di un esercizio)

**Files:**
- Create: `domain/service/ExerciseLineParser.kt`, `domain/service/RestDefaults.kt`
- Test: `domain/service/ExerciseLineParserTest.kt`

**Interfaces:**
- Produces: `data class ParsedExerciseLine(val rawName: String, val sets: Int?, val repsMin: Int?, val repsMax: Int?, val weightKg: Double?, val restSec: Int?, val rpe: Double?, val durationSec: Int?, val isAmrap: Boolean, val supersetGroup: String?, val notes: String?)`; `sealed interface LineResult { data class Exercise(val parsed: ParsedExerciseLine) : LineResult; data class Note(val text: String) : LineResult; data class Unparsed(val raw: String) : LineResult }`; `object ExerciseLineParser { fun parse(line: String): LineResult }`; `object RestDefaults { fun restSec(isCompound: Boolean): Int }` (120 s per i composti, 75 s per l'isolamento; la Fase 3 `SessionTimeEstimator.defaultRestSec` deve usare questi valori).

- [ ] **Step 1: Write the failing tests** (una tabella di casi, ciascuno con i campi attesi):
  - `"Panca piana 4x8-10 @60kg rest 90s"` → nome "Panca piana", 4 serie, 8-10, 60,0 kg, recupero 90.
  - `"4x8-10 Panca piana"` → stessi campi senza peso né recupero.
  - `"3 serie da 12 squat"` → nome "squat", 3 serie, 12-12.
  - `"Squat 5x5"` → 5 serie, 5-5.
  - `"Panca 4 x 8–10"` (trattino en) → 4 serie, 8-10.
  - `"Curl manubri 3x12 (rec 60\")"` → recupero 60.
  - `"Leg press — 4 serie × 15 reps"` → nome "Leg press", 4 serie, 15.
  - `"Plank 3x45s"` → 3 serie, `durationSec` 45, ripetizioni nulle.
  - `"Stacco 3x5 @100kg RPE 8"` → 100,0 kg, RPE 8,0.
  - `"Rematore 4x10 @8"` → RPE 8,0, peso nullo (un numero dopo `@` senza unità e ≤ 10 è RPE).
  - `"Military press 3x8 60 kg"` → 60,0 kg; `"Dip 3x8 62,5kg"` → 62,5 kg.
  - `"Alzate laterali 4x12-15 recupero 1:30"` → recupero 90; `"... rest 2 min"` → 120.
  - `"A1. Panca piana 4x8"` → `supersetGroup` "A", 4 serie.
  - `"Trazioni 3 x max"` e `"Curl 3xAMRAP"` → `isAmrap`, ripetizioni nulle.
  - `"Note: riposo 2 minuti tra le serie"` e `"Riscaldamento 10 minuti"` → `Note`.
  - `"Panca piana"` (solo nome) → `Exercise` con serie e ripetizioni nulle.
  - `""` → `Unparsed`; `veryLongLineWithoutNumbers_doesNotHang` (10.000 caratteri, tempo limite 1 secondo).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ExerciseLineParserTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** con scansione a token e regex ancorate (niente quantificatori annidati). Regole: il nome è il testo restante dopo aver tolto i frammenti riconosciuti (serie×ripetizioni, peso, recupero, RPE, durata, marcatori); righe che iniziano con "note", "nota", "riscaldamento", "warm up", "cardio", "stretching" sono `Note`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: parser della riga esercizio con range, recuperi, RPE e superset"`

---

### Task 4: PlanImportParser (la pipeline completa)

**Files:**
- Create: `domain/service/PlanImportParser.kt`, `domain/model/ImportedPlan.kt`, fixture in `app/src/test/resources/import/` (`scheda-it-markdown.md`, `scheda-en-tabelle.md`, `scheda-giorni-abc.txt`, `scheda-disordinata.txt`)
- Test: `domain/service/PlanImportParserTest.kt`

**Interfaces:**
- Consumes: `PlanTextNormalizer`, `DaySegmenter`, `ExerciseLineParser`, `ExerciseMatcher`, `RestDefaults`, `Exercise`.
- Produces: `enum class MatchStatus { EXACT, FUZZY, AMBIGUOUS, UNRESOLVED }`; `data class ImportedItem(val rawName: String, val exercise: Exercise?, val match: MatchStatus, val candidates: List<Exercise>, val sets: Int, val repsMin: Int, val repsMax: Int, val weightKg: Double?, val restSec: Int, val notes: String?, val usedDefaults: Boolean)`; `data class ImportedDay(val label: String, val weekdays: List<Int>, val items: List<ImportedItem>)`; `sealed interface ImportWarning { data class DefaultsApplied(val rawName: String) : ImportWarning; data class UnparsedLine(val number: Int, val text: String) : ImportWarning }`; `data class ImportedPlanDraft(val suggestedName: String?, val days: List<ImportedDay>, val notes: List<String>, val warnings: List<ImportWarning>)`; `object PlanImportParser { fun parse(text: String, catalog: List<Exercise>): ImportedPlanDraft }`.

- [ ] **Step 1: Write the failing tests** con le quattro fixture e il catalogo `CatalogSeed.exercises`:
  - `italianMarkdown_parsesThreeDaysWithWeekdays`: tre giorni (lunedì, mercoledì, venerdì), 15 esercizi, almeno 13 associati; prescrizioni verificate su tre righe (serie, range, recupero).
  - `englishTables_parseTwoDays` (righe di tabella con colonna "4x8-10").
  - `plainTextGiornoABC_parsesWithoutWeekdays` (elenco numerato "1) Squat 5x5").
  - `messyText_handlesMultipleWeekdaysTyposSupersetsAndAmrap`.
  - `missingPrescription_appliesDefaultsAndWarns`: 3 serie, 8-12, recupero da `RestDefaults`, `usedDefaults = true`, avviso `DefaultsApplied`.
  - `firstNonDayHeading_becomesSuggestedName`.
  - `noExercisesFound_returnsDraftWithWarningsAndNoCrash`.
  - Robustezza: `emptyInput_returnsEmptyDraft`; `garbageInput_neverThrows` (stringhe casuali con seme fisso); `largeInput_10kLines_completesQuickly` (tempo limite 2 secondi); `veryLongLine_doesNotHang`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PlanImportParserTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** la composizione: normalizza → segmenta → per ogni riga `ExerciseLineParser.parse` → per ogni `Exercise` `ExerciseMatcher.match` → completa i campi mancanti con i valori predefiniti (3 serie, 8-12 ripetizioni, recupero da `RestDefaults`; 90 s se l'esercizio non è risolto). Le righe `Unparsed` diventano avvisi; le `Note` finiscono in `notes`. Se i pesi sono indicati, restano `weightKg`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: PlanImportParser con fixture reali e test di robustezza"`

---

### Task 5: Lettura del file (SAF) e decodifica

**Files:**
- Create: `domain/service/TextDecoder.kt`, `data/repository/PlanFileReader.kt`
- Test: `domain/service/TextDecoderTest.kt`, `data/repository/PlanFileReaderTest.kt` (Robolectric)

**Interfaces:**
- Produces: `object TextDecoder { fun decode(bytes: ByteArray): String }`; `sealed interface FileReadResult { data class Text(val content: String) : FileReadResult; data object TooLarge : FileReadResult; data object Empty : FileReadResult; data object Unreadable : FileReadResult }`; `class PlanFileReader @Inject constructor(@ApplicationContext context: Context) { suspend fun read(uri: Uri): FileReadResult }` (limite 1 MiB).

- [ ] **Step 1: Write the failing tests:**
  - `decode_utf8WithBom_stripsBom`; `decode_utf8WithoutBom`; `decode_windows1252Accents` (byte 0xE0 → "à", 0xE8 → "è"); `decode_utf16LeAndBeBom`; `decode_emptyBytes_isEmptyString`.
  - `read_overLimit_returnsTooLarge` (lettura limitata a limite + 1 byte, senza caricare tutto in memoria); `read_emptyFile_returnsEmpty`; `read_whitespaceOnly_returnsEmpty`; `read_unreadableUri_returnsUnreadable` (`SecurityException` e `IOException`); `read_validFile_returnsDecodedText`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*TextDecoderTest" --tests "*PlanFileReaderTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Decodifica: BOM UTF-8 o UTF-16 se presente; altrimenti UTF-8 con `CodingErrorAction.REPORT` e, se fallisce, Windows-1252. La lettura usa `contentResolver.openInputStream` su `Dispatchers.IO`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: lettura e decodifica dei file di import"`

---

### Task 6: ImportDraftStore e rotta con `importId`; rimozione del vecchio flusso

**Files:**
- Create: `data/repository/ImportDraftStore.kt`
- Modify: `ui/navigation/Destination.kt` (`ImportReview(importId)`, pattern `import-review/{importId}`), `MainActivity.kt`, `PlateauApplication.kt` (pulizia dei file vecchi all'avvio)
- Delete: `domain/service/ImportParser.kt`, `app/src/test/.../ImportParserTest.kt` (i casi di associazione sono migrati nel Task 1)
- Test: `data/repository/ImportDraftStoreTest.kt`, `ui/navigation/DestinationTest.kt`

**Interfaces:**
- Produces: `class ImportDraftStore @Inject constructor(@ApplicationContext context: Context) { suspend fun put(text: String): String; suspend fun get(importId: String): String?; suspend fun clear(importId: String); suspend fun purgeOlderThan(ageMillis: Long) }`.

- [ ] **Step 1: Write the failing tests:**
  - `putAndGet_roundTrips`; `get_unknownId_returnsNull`; `clear_deletesFile`; `largeText_5000lines_roundTrips`; `purgeOlderThan_removesOnlyOldFiles`; `ids_areNotGuessablePaths` (un id con `../` viene rifiutato).
  - `draft_survivesNewInstance` (un secondo `ImportDraftStore` sullo stesso contesto legge il testo).
  - `importReviewRoute_containsOnlyTheId` (la rotta ha meno di 100 caratteri anche con un testo da 1 MiB).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ImportDraftStoreTest" --tests "*DestinationTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** File `cacheDir/import/<uuid>.txt`; `purgeOlderThan(24 h)` all'avvio dell'app; eliminare il vecchio `ImportParser` e il suo test, e togliere `Uri.encode(input)` dalla rotta.
- [ ] **Step 4: Run** lo stesso comando e `./gradlew :app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "refactor: import con importId e rimozione del parser dello storico"`

---

### Task 7: Revisione e salvataggio della scheda importata

**Files:**
- Modify: `ui/importreview/ImportReviewViewModel.kt` e `ImportReviewScreen.kt` (riscrittura: oggi creano una `WorkoutSession`), `data/repository/PlanRepository.kt` (`createManualPlan(draft, activate, origin: String = "manual")`), `data/repository/ExerciseRepository.kt` (`createCustomExercise`)
- Create: `domain/model/CustomExerciseDraft.kt`, `ui/importreview/ImportReviewUiState.kt`
- Test: `ui/importreview/ImportReviewViewModelTest.kt`, `data/repository/ExerciseRepositoryCustomTest.kt`

**Interfaces:**
- Consumes: `ImportDraftStore.get/clear`, `PlanImportParser.parse`, `ExerciseRepository.getAllExercises`, `PlanRepository.createManualPlan`, `PlanDraftValidator` (Fase 1), `UserProfileRepository` (livello).
- Produces:
  - `data class CustomExerciseDraft(val name: String, val primaryMuscleId: String, val equipment: String = "bodyweight")`; `ExerciseRepository.createCustomExercise(draft: CustomExerciseDraft): Exercise` (`source = "imported"`, `id` UUID, `aliases = ["<nome originale>"]`, `difficulty = 2`, `isCompound = false`, `movementPattern` derivato dal gruppo: chest, shoulders, triceps → `push`; back, biceps, rear_delts, traps, forearms → `pull`; lower_back, hamstrings, glutes → `hinge`; quads, calves → `squat`; abs → `core`).
  - `ImportReviewUiState(isLoading: Boolean, name: String, days: List<ReviewDay>, warnings: List<ImportWarning>, errors: List<ReviewError>, canImport: Boolean, importedPlanId: String?)`; `ReviewDay(label: String, weekday: Int?, items: List<ReviewItem>)`; `ReviewItem` con i campi di `ImportedItem` più `ignored: Boolean`.
  - ViewModel: `load(importId: String)`, `onNameChange(text: String)`, `onWeekdayChange(dayIndex: Int, weekday: Int?)`, `onItemEdit(dayIndex: Int, itemIndex: Int, sets: Int, repsMin: Int, repsMax: Int, restSec: Int, weightKg: Double?)`, `onResolve(dayIndex: Int, itemIndex: Int, exerciseId: String)`, `onCreateCustom(dayIndex: Int, itemIndex: Int, draft: CustomExerciseDraft)`, `onIgnore(dayIndex: Int, itemIndex: Int)`, `onConfirm(activate: Boolean)`, `onCancel()`.

- [ ] **Step 1: Write the failing tests:**
  - `load_unknownImportId_exposesError`; `load_parsesAndExpandsMultiWeekdayDay` ("Lun/Gio" → due giorni, stessi esercizi, weekday 1 e 4).
  - `weekdayChange_toDuplicate_isRejected_withError`; `daysWithoutWeekday_arePersistedWithNull`.
  - `resolve_withCatalogExercise_updatesItemToExact`; `createCustom_persistsWithSourceImported_andLinksItem`; `createCustom_patternFollowsMuscleMapping` (test su `ExerciseRepositoryCustomTest`, una asserzione per gruppo).
  - `ignore_removesItemFromResult`; `confirm_withNoResolvedItems_isDisabled`; `confirm_withUnresolvedItems_importsOnlyResolved`.
  - `confirm_createsPlanWithOriginImported_andDaysInOrder`; `confirm_activateDefaultsTrue_whenNoActivePlan`; `confirm_twice_createsSinglePlan`; `confirm_clearsDraftFile`; `cancel_clearsDraftFile`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ImportReviewViewModelTest" --tests "*ExerciseRepositoryCustomTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** ViewModel e schermata. La schermata mostra: riepilogo ("N esercizi riconosciuti, M da controllare"); per ogni giorno un selettore di weekday (lunedì-domenica o "Non assegnato"); per ogni esercizio il nome associato con `MuscleChip` del gruppo muscolare e uno stato testuale ("Esatto", "Simile", "Da scegliere") oltre al colore, più i campi serie/ripetizioni/recupero/peso modificabili; per le righe da risolvere le azioni secondarie "Scegli dal catalogo", "Crea esercizio" e "Ignora"; un solo pulsante primario "Importa scheda", disabilitato finché non ci sono errori bloccanti.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: revisione e salvataggio della scheda importata"`

---

### Task 8: Punti d'ingresso dell'import (file, incolla, condividi)

**Files:**
- Modify: `ui/plans/PlansScreen.kt`, `ui/plans/PlansViewModel.kt`, `AndroidManifest.xml` (intent-filter `ACTION_SEND` per `text/plain` e `text/markdown`), `MainActivity.kt` (gestione dell'intent in `onCreate` e `onNewIntent`)
- Create: `ui/plans/ImportEntrySheet.kt`, `domain/service/SharedContentExtractor.kt`
- Test: `ui/plans/ImportEntryViewModelTest.kt`, `domain/service/SharedContentExtractorTest.kt` (Robolectric)

**Interfaces:**
- Consumes: `PlanFileReader.read`, `ImportDraftStore.put`.
- Produces: `object SharedContentExtractor { fun extract(intent: Intent): SharedContent? }` con `sealed interface SharedContent { data class Text(val text: String) : SharedContent; data class Stream(val uri: Uri) : SharedContent }`; evento di navigazione monouso `ImportEntryEvent.NavigateToReview(importId: String)`.

- [ ] **Step 1: Write the failing tests:**
  - `fileTooLarge_showsError`; `emptyFile_showsError`; `unreadableFile_showsError`.
  - `pastedText_blank_isRejected`; `pastedText_overLimit_isRejected`.
  - `validText_storesDraftAndEmitsNavigateEvent` (un solo evento, non ripetuto dopo una rotazione).
  - `extract_sendTextIntent_returnsText`; `extract_sendStreamIntent_returnsUri`; `extract_otherAction_returnsNull`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ImportEntryViewModelTest" --tests "*SharedContentExtractorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** In Schede, il pulsante primario "Importa scheda" apre un foglio con "Scegli file" (`ActivityResultContracts.OpenDocument` con tipi `text/*` e `application/octet-stream`, perché molti `.md` arrivano con quel tipo) e "Incolla testo" (campo multilinea); "Nuova scheda" resta secondaria. Il testo condiviso da altre app segue lo stesso percorso.
- [ ] **Step 4: Run** il comando dello Step 2. Expected: PASS.
- [ ] **Step 5: Verifica manuale** (checklist): aprire un `.md` dall'app File; un `.txt` da Drive; condividere il testo da un'app di note; incollare dagli appunti; file da 5 MB → messaggio; file binario → messaggio.
- [ ] **Step 6: Commit** `git commit -m "feat: punti d'ingresso dell'import da file, testo incollato e condivisione"`

---

### Task 9: Profilo minimo (onboarding)

**Files:**
- Create: `ui/profile/ProfileSetupScreen.kt`, `ui/profile/ProfileSetupViewModel.kt`, `domain/service/ProfileValidator.kt`
- Modify: `data/repository/UserProfileRepository.kt` (`saveProfileWithWeight`), `MainActivity.kt` (se non esiste un profilo, la prima schermata è il setup), `ui/progress/ProgressScreen.kt` (voce "Profilo" per modificarlo)
- Test: `domain/service/ProfileValidatorTest.kt`, `ui/profile/ProfileSetupViewModelTest.kt`, `data/repository/UserProfileRepositoryTest.kt`

**Interfaces:**
- Produces: `data class ProfileInput(val sex: String?, val birthYear: Int?, val heightCm: Double?, val level: Int?, val equipment: Set<String>, val weightKg: Double?)`; `enum class ProfileError { SEX_MISSING, BIRTH_YEAR_OUT_OF_RANGE, HEIGHT_OUT_OF_RANGE, LEVEL_MISSING, EQUIPMENT_EMPTY, WEIGHT_OUT_OF_RANGE }`; `object ProfileValidator { fun validate(input: ProfileInput, currentYear: Int): List<ProfileError> }`; `UserProfileRepository.saveProfileWithWeight(profile: UserProfile, weightKg: Double?, today: LocalDate)` (una transazione; `BodyMetric.date` = inizio del giorno in millisecondi nel fuso di sistema).

- [ ] **Step 1: Write the failing tests:**
  - `birthYear_boundaries`: valido tra `currentYear − 100` e `currentYear − 10`, fuori range altrimenti.
  - `height_boundaries` (120-230 cm); `weight_isOptional_butRangeChecked` (30-300 kg); `level_mustBe1To3`; `equipment_cannotBeEmpty`; `sex_mustBeMOrF`.
  - `saveProfileWithWeight_persistsProfileAndBodyMetricForToday`; `saveProfileWithWeight_withoutWeight_createsNoMetric`; `saveProfile_equipmentStoredAsJsonArray`.
  - `viewModel_prefillsExistingProfile`; `viewModel_save_withErrors_doesNotPersist`; `firstLaunch_withoutProfile_routesToSetup`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ProfileValidatorTest" --tests "*ProfileSetupViewModelTest" --tests "*UserProfileRepositoryTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Campi: sesso (M/F, con la nota "serve per il calcolo del metabolismo"), anno di nascita, altezza, livello (Beginner, Intermedio, Esperto), attrezzatura disponibile (selezione multipla, "peso corporeo" preselezionato), peso attuale (facoltativo). `UserProfile.equipment` = `Json.encodeToString(List<String>)`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: profilo minimo al primo avvio"`

---

### Task 10: RecommendationEngine (consigli sui buchi della scheda)

**Files:**
- Create: `domain/service/RecommendationEngine.kt`, `domain/service/VolumeTargets.kt` (solo se non esiste già: vedi Interfaces)
- Modify: `data/repository/ExerciseRepository.kt` (rimuovere `getVolumeGaps`, `MuscleGroupGap` e la costante `WEEKLY_SET_TARGET`)
- Test: `domain/service/RecommendationEngineTest.kt`, `domain/service/VolumeTargetsTest.kt`

**Interfaces:**
- Consumes: `PlanDetail`, `Exercise`.
- Produces: `object VolumeTargets { fun weeklySets(level: Int): IntRange }` (1 → `8..10`, 2 → `12..16`, 3 → `16..20`, da ADR-004; altro livello → `IllegalArgumentException`; la Fase 3 Task 2 la riusa e non la ricrea); `enum class RecommendationReason { MUSCLE_BELOW_TARGET, MISSING_MOVEMENT_PATTERN, COMPOUND }`; `data class Recommendation(val exercise: Exercise, val score: Double, val reasons: List<RecommendationReason>)`; `data class RecommendationContext(val planExerciseIds: Set<String>, val weeklyPrescribedSets: Map<String, Int>, val patternsInPlan: Set<String>, val level: Int, val equipment: Set<String>)`; `object RecommendationEngine { fun recommend(catalog: List<Exercise>, context: RecommendationContext, limit: Int = 20): List<Recommendation>; fun weeklyPrescribedSets(plan: PlanDetail): Map<String, Int> }`.

- [ ] **Step 1: Write the failing tests:**
  - `weeklyPrescribedSets_sumsSetsByPrimaryMuscle` (decisione di questo piano: conta solo il gruppo primario; il volume deriva dalla scheda, non dai log, così funziona dal primo giorno).
  - `scoreFormula_isWeightedSum`: livello 2 (target 12 serie), petto prescritto con 4 serie → deficit (12 − 4) / 12 = 0,6667; esercizio di petto composto con pattern assente dalla scheda: 0,6 × 0,6667 + 0,25 + 0,15 = 0,8 (tolleranza 1e-9); non composto con pattern presente: 0,4.
  - `muscleAtOrAboveTarget_hasZeroGap`.
  - `excludesExercisesAlreadyInPlan`; `respectsLevel` (difficoltà ≤ livello); `respectsEquipment` (il peso corporeo è sempre ammesso).
  - `noActivePlan_ranksCompoundsFirst_thenById` (scheda vuota: deficit pieno per ogni gruppo; a parità di punteggio ordine per id).
  - `limitIsApplied`; `reasonsMatchScoreComponents`.
  - `VolumeTargetsTest`: i tre livelli e `IllegalArgumentException` per 0 e 4.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*RecommendationEngineTest" --tests "*VolumeTargetsTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Punteggio = 0,6 × deficit (0..1, rispetto all'estremo inferiore di `weeklySets(level)`) + 0,25 × pattern assente dalla scheda + 0,15 × composto (pesi di questo piano, in costanti). Ordine: punteggio decrescente, poi `id`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: motore di consigli basato sul volume prescritto della scheda"`

---

### Task 11: Scopri (card con gruppo muscolare, filtri, "Aggiungi alla scheda")

**Files:**
- Modify: `ui/discover/DiscoverViewModel.kt`, `ui/discover/DiscoverScreen.kt` (il chip sulla card mostra il gruppo muscolare; l'attrezzatura diventa testo), `data/repository/ExerciseRepository.kt` (`getMuscleGroupNames(): Flow<Map<String, String>>`)
- Create: `ui/discover/AddToPlanSheet.kt`, `ui/discover/DiscoverUiState.kt`
- Test: `ui/discover/DiscoverViewModelTest.kt`, `data/local/dao/ExerciseDaoFilterTest.kt` (Robolectric)

**Interfaces:**
- Consumes: `RecommendationEngine`, `PlanRepository.getActivePlanDetail`, `PlanRepository.addExercise`, `UserProfileRepository.getProfile`, `RestDefaults`, `ExerciseRepository.getFilteredExercises`.
- Produces: `data class ExerciseCardModel(val exercise: Exercise, val muscleName: String, val secondaryMuscleName: String?, val inPlan: Boolean)`; `data class PlanDayOption(val planDayId: String, val label: String)`; `DiscoverUiState(filteredExercises: List<ExerciseCardModel>, recommendations: List<RecommendationCard>, activeFilters: DiscoverFilters, planDays: List<PlanDayOption>, isEmptyForFilters: Boolean, hasActivePlan: Boolean)`; `DiscoverViewModel.onAddToPlan(exerciseId: String, planDayId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int)`.

- [ ] **Step 1: Write the failing tests:**
  - DAO: `filterByDifficulty2_returnsLevels1And2`; `filterByMuscle_includesPrimaryAndSecondary`; `filterByMuscleAndDifficulty_combine`; `searchMatchesNameAndAliases`.
  - ViewModel: `cards_carryMuscleNames`; `inPlan_flagTrueForExercisesInActivePlan`; `recommendations_useProfileLevelAndEquipment`; `recommendations_excludeExercisesInPlan`; `addToPlan_callsRepository_andMarksInPlan`; `addToPlan_defaults`: composti 6-10 e isolamento 10-15 ripetizioni, 3 serie, recupero da `RestDefaults`; `addToPlan_noActivePlan_exposesCreatePlanPrompt`; `clearFilters_resetsAll`; `emptyResult_setsEmptyFlag`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*DiscoverViewModelTest" --tests "*ExerciseDaoFilterTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Card: `MuscleChip` con il gruppo primario (e il secondario come testo), attrezzatura e difficoltà come testo, "Già in scheda" se presente, azione secondaria "Aggiungi alla scheda" che apre `AddToPlanSheet` (giorno, serie, range, recupero con i valori predefiniti sopra). Filtro difficoltà con etichette "Beginner", "Fino a Intermedio", "Fino a Esperto" (il filtro è "fino a"); stato vuoto "Nessun esercizio con questi filtri" con l'azione "Rimuovi filtri"; sezione "Consigliati per te" dal motore; senza scheda attiva, invito a crearne una.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: Scopri con gruppo muscolare, filtri e aggiunta alla scheda"`

---

### Task 12: Verifica della fase

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Run** `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`. Expected: `BUILD SUCCESSFUL`, nessun test rosso, nessuna riga `e:` nel log.
- [ ] **Step 2: Verifica manuale su dispositivo** (app disinstallata prima): al primo avvio compare il profilo minimo; importare le quattro fixture (da File, da Drive, condivise, incollate) → revisione con giorni, weekday modificabili, esercizi da risolvere; importare come scheda → la Home mostra l'allenamento di oggi se il weekday coincide; in Scopri filtrare per "Petto" + "Fino a Intermedio", aggiungere un esercizio a un giorno della scheda e verificare "Già in scheda"; con scheda vuota i consigli sono composti adatti al livello; riavviare l'app nel mezzo di una revisione (processo ucciso) → la bozza è recuperabile.
- [ ] **Step 3: README.** Aggiornare la struttura (`domain/service`: parser a stadi; `ui/profile`) e spuntare la Fase 2.
- [ ] **Step 4: Commit** `git commit -m "docs: Fase 2 verificata su dispositivo"`

---

## Raccordo con le Fasi 3 e 4

- **Fase 3 Task 0** è già soddisfatto dal Task 0 della Fase 1.
- **Fase 3 Task 2:** `VolumeTargets` esiste dal Task 10 di questo piano; nella Fase 3 si aggiungono solo `SplitSelector` e i relativi test.
- **Fase 3 Task 3:** `SessionTimeEstimator.defaultRestSec` delega a `RestDefaults`.
- **Fase 3 Task 4 e 9:** `saveGenerated` riusa `PlanRepository.createManualPlan(..., origin = "generated")` e `activateDraft` delega a `PlanRepository.activate`; il wizard legge livello e attrezzatura dal profilo creato nel Task 9 di questo piano.
- **Fase 4 Task 10:** `SetLogDao.weeklySetsByMuscle` esiste già dal Task 4 della Fase 1; il profilo (sesso, anno, altezza) e il primo `BodyMetric` provengono dal Task 9 di questo piano.

## Fuori scope (YAGNI)

- Fallback LLM per le righe ambigue e il proxy backend relativo.
- Import dello storico degli allenamenti da altre app (il vecchio `ImportParser` per il formato Strong viene eliminato).
- Importazione da PDF, immagini o link.
- Modifica del profilo oltre alla schermata di setup riaperta da Progressi.
- Consigli in Scopri legati all'obiettivo Volume/Definizione (arriva con la Fase 3).
