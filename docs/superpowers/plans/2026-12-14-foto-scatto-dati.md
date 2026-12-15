# Foto, scatto guidato e dati che restano: piano di implementazione

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dati che sopravvivono agli aggiornamenti, controlli e timer sopra la fotocamera (anche con il palmo aperto), una galleria con elimina e sostituisci, e rotelle per gli orari e l'anno di nascita.

**Architecture:** Room passa a schema esportato con migrazioni esplicite. Lo scatto guidato tiene i controlli in `LiveBodyChecker` e aggiunge un riconoscitore del palmo (MediaPipe) sugli stessi fotogrammi. La logica dei modi di scatto vive in `PhotoCaptureViewModel` con funzioni pure testabili. La sostituzione e l'eliminazione passano da `BodyPhotoRepository`, che rifà l'analisi dell'unica foto collegata.

**Tech Stack:** Kotlin, Jetpack Compose, Room 2.8.5 (kapt), CameraX, ML Kit Pose, MediaPipe Tasks Vision, DataStore Preferences, Hilt, Robolectric + JUnit4 + coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-14-foto-scatto-dati-design.md`

## Global Constraints

- Leggi `DESIGN.md` e `design/tokens.json` prima di ogni UI; solo `MaterialTheme.*`, `PlateauTheme.extras`, `Spacing`, `Size`; riusa `ui/components/`; `@Preview` chiaro e scuro per ogni schermata nuova; un solo `PlateauButton` per schermata; movimento solo da `Motion.*`, con `rememberReducedMotion()`.
- Nessuna UI nuova o cambiata prima che l'utente abbia approvato il prima/dopo sulla tela (Task 2).
- Unica dipendenza nuova: `com.google.mediapipe:tasks-vision`. Nient'altro.
- I test vanno in `app/src/test` (Robolectric); i test strumentati non girano sull'emulatore API 37.
- Ogni libreria caricata per riflessione si verifica nella build release (`assembleRelease` + installazione sull'emulatore).
- Testi dell'interfaccia in italiano. Le frasi della riga grande sono all'imperativo e sotto le 4 parole.
- Commit separati per task, messaggi in italiano con il prefisso del progetto (`feat(foto): …`, `fix(…)`, `build: …`), chiusi da `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Niente push e niente release senza il sì dell'utente in chat.
- Conto alla rovescia: 5 s. Tutto a posto: 1 s di fila. Palmo: `Open_Palm` in almeno 3 fotogrammi su 5 consecutivi. Riconoscimento del palmo a circa 5 fotogrammi al secondo.

## Review Focus

1. **Sostituzione con il file vecchio già sparito dal disco**: la sostituzione deve riuscire comunque, senza errori e senza file orfani. Test in Task 3.
2. **Eliminazione della prima foto di una posa**: la foto successiva va rianalizzata senza riferimento (`reference = null`) e il suo `comparedToPhotoId` diventa `null`. Test in Task 3.
3. **Cambio di posa o di fotocamera durante il conto alla rovescia**: il conto si annulla e non parte uno scatto con la posa sbagliata. Test in Task 5.
4. **Palmo visto nel modo Manuale o Quando è tutto a posto**: non deve succedere niente. Test in Task 6.
5. **Anno di nascita salvato fuori dall'intervallo della rotella** (profilo vecchio o vuoto): la rotella parte dal valore valido più vicino e non va in crash. Test in Task 8.

---

### Task 1: Dati che restano negli aggiornamenti

**Files:**
- Modify: `app/build.gradle.kts`: argomento kapt `room.schemaLocation` = `$projectDir/schemas`, `room.incremental=true`; `testImplementation("androidx.room:room-testing:2.8.5")`; `sourceSets["test"].assets.srcDir("$projectDir/schemas")`.
- Modify: `app/src/main/java/com/plateau/app/data/local/PlateauDatabase.kt`: `exportSchema = true`, `version` resta `1`.
- Modify: `app/src/main/java/com/plateau/app/di/DatabaseModule.kt`: estrai `fun buildDatabase(context: Context, name: String = DB_NAME): PlateauDatabase` (stesso builder di oggi **senza** `fallbackToDestructiveMigration()`), richiamata dal provider Hilt.
- Create: `app/schemas/com.plateau.app.data.local.PlateauDatabase/1.json` (generato dalla build, committato).
- Create: `app/src/test/java/com/plateau/app/data/local/DatabaseUpgradeTest.kt`
- Modify: `CLAUDE.md`: sezione "Dati" con una riga: "Mai cambiare un'entità Room senza alzare `version`, aggiungere la migrazione in `DatabaseModule` e committare lo schema in `app/schemas/`, con un test in `DatabaseUpgradeTest`."

**Interfaces:**
- Produces: `buildDatabase(context, name)`, usata dai test per aprire un archivio esistente come fa l'app.

- [ ] **Step 1: Write the failing test** `DatabaseUpgradeTest.existingDataSurvivesOpeningWithAppBuilder`: con `MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PlateauDatabase::class.java)` crea `"upgrade-test"` alla versione 1, inserisci con SQL grezzo una riga in `user_profile` (sex `M`, birthYear `1995`, heightCm `178.0`, level `2`, equipment `[]`) e una in `body_photos`, chiudi; apri con `buildDatabase(context, "upgrade-test")`. Asserzioni: `userProfileDao().getProfileOnce()?.birthYear == 1995` e `bodyPhotoDao().getAllOnce().size == 1`.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests "*DatabaseUpgradeTest*"`. Expected: FAIL in compilazione (`buildDatabase` non esiste, schema non esportato).
- [ ] **Step 3: Implement** le modifiche ai file sopra; lancia `.\gradlew.bat :app:kaptDebugKotlin` e controlla che esista `app/schemas/.../1.json`.
- [ ] **Step 4: Run** lo stesso test, poi tutta la suite `.\gradlew.bat :app:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5: Commit** `build(dati): schema Room esportato, niente più cancellazione agli aggiornamenti`.
- [ ] **Step 6: Release check**: `assembleRelease`, `adb install -r` sopra la v1.1 sull'emulatore. Expected: si apre senza rifare il setup. Poi chiedi all'utente se pubblicare la v1.2 con `.\release.ps1 1.2`.

### Task 2: Prima/dopo sulla tela (blocca le task UI)

**Files:**
- Create sulla tela "Plateau redesign" (artifact `T8Xt5xaDK3AAiCHbW9Zc2a`, rileggi `canvas.json` prima di cambiare il layout): `Foto-Scatto-Prima.dc.html` / `Foto-Scatto-Dopo.dc.html`, `Foto-Galleria-Dopo.dc.html`, `Foto-Viewer-Dopo.dc.html`, `Rotelle-Prima.dc.html` / `Rotelle-Dopo.dc.html`, con una nota titolo "Foto e scatto: prima e dopo".

- [ ] **Step 1:** Prima: lo screenshot attuale dello scatto (emulatore, release) e il foglio orario attuale. Dopo, con i token attuali dell'app (non le direzioni del redesign): icone sull'anteprima con stato forma+colore, frase grande in alto, fumetto aperto su "Ombre", selettore Manuale / Quando è tutto a posto / Con la mano, numero del conto enorme, sagoma della mano; galleria per mesi; foto a schermo intero con Sostituisci ed Elimina e il foglio Scatta adesso / Dalla galleria; rotelle ore e minuti a passi di 5 e rotella dell'anno.
- [ ] **Step 2:** Pubblica e chiedi l'approvazione esplicita, segnalando la rimozione della lista "Controlli dal vivo". Expected: un sì dell'utente in chat. Le correzioni dell'utente si riportano qui e nelle task 4–8 prima di andare avanti.

### Task 3: Sostituire ed eliminare nel repository

**Files:**
- Modify: `app/src/main/java/com/plateau/app/data/local/dao/BodyPhotoDao.kt`: aggiungi `@Update suspend fun update(photo: BodyPhoto)`, `suspend fun getPreviousByPose(pose: String, before: Long): BodyPhoto?` (`date < :before ORDER BY date DESC LIMIT 1`), `suspend fun getNextByPose(pose: String, after: Long): BodyPhoto?` (`date > :after ORDER BY date ASC LIMIT 1`).
- Modify: `app/src/main/java/com/plateau/app/data/local/dao/PhotoAnalysisDao.kt`: aggiungi `@Query("DELETE FROM photo_analyses WHERE photoId = :photoId") suspend fun deleteByPhotoId(photoId: String)`.
- Modify: `app/src/main/java/com/plateau/app/data/repository/BodyPhotoRepository.kt`
- Test: `app/src/test/java/com/plateau/app/data/repository/BodyPhotoRepositoryEditTest.kt` (Room in memoria via `TestDb`, analyzer finto come negli altri test del repository).

**Interfaces:**
- Produces: `suspend fun replacePhoto(photoId: String, bitmap: Bitmap): Result<PhotoReport>`: stessa `date`, `pose`, `goalAtCapture` e `id`; nuovo file `"$id-<uuid>.jpg"`; analisi contro le condizioni della foto **precedente per data** della stessa posa; in una transazione aggiorna la riga (`filePath`, `qualityScore`) e sostituisce la `PhotoAnalysis`; poi rianalizza la successiva della stessa posa; infine cancella il file vecchio (ignorando un file già assente). Errori: stessi messaggi di `saveAndAnalyze`; se fallisce, la riga e il file vecchi restano e il file nuovo viene tolto.
- Produces: `deletePhoto(photoId)` ora, dopo aver tolto riga e file, rianalizza la successiva della stessa posa contro la nuova precedente (o `null`).
- Private: `suspend fun reanalyze(photo: BodyPhoto)`: decodifica `photo.filePath`, analizza con le condizioni di `getPreviousByPose(photo.pose, photo.date)`, sostituisce la sua `PhotoAnalysis` con `comparedToPhotoId` = id della precedente. Se il file non si decodifica o l'analisi torna `null`, lascia l'analisi com'è.

- [ ] **Step 1: Write the failing tests**:
  - `replaceKeepsDateAndPoseAndChangesFile`: tre foto `front` (date 1, 2, 3), sostituisci la 2: `date == 2`, `pose == "front"`, `filePath` diverso e il file nuovo esiste, il vecchio no.
  - `replaceAnalysesAgainstPreviousByDate`: l'analyzer finto registra il `reference` ricevuto; sostituendo la 2, il riferimento è quello della foto 1 (non della 3).
  - `replaceReanalysesOnlyTheNextPhoto`: dopo la sostituzione della 2, l'analyzer è chiamato due volte (la 2 e la 3); l'analisi della 3 ha `comparedToPhotoId == id2`.
  - `replaceFailureKeepsOldPhoto`: l'analyzer torna `null`; risultato `isFailure`, riga e file vecchi invariati, nessun file nuovo in `body_photos/`.
  - `replaceWorksWhenOldFileIsMissing`: cancella a mano il file della 2 prima di sostituire; risultato `isSuccess`.
  - `deleteFirstPhotoReanalysesNextWithoutReference`: elimina la 1; la 2 viene rianalizzata con `reference == null` e `comparedToPhotoId == null`.
  - `deleteMiddlePhotoLinksNextToPrevious`: elimina la 2; l'analisi della 3 ha `comparedToPhotoId == id1`.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests "*BodyPhotoRepositoryEditTest*"`. Expected: FAIL (`replacePhoto` non esiste).
- [ ] **Step 3: Implement** DAO, `replacePhoto`, `reanalyze` e la nuova `deletePhoto`.
- [ ] **Step 4: Run** il test e la suite. Expected: PASS.
- [ ] **Step 5: Commit** `feat(foto): sostituire ed eliminare una foto rifà l'analisi collegata`.

### Task 4: Controlli sopra l'anteprima

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/service/CheckAdvice.kt`
- Create: `app/src/main/java/com/plateau/app/ui/photo/capture/CheckOverlay.kt` (fila di icone, frase grande, fumetto, scrim).
- Modify: `app/src/main/java/com/plateau/app/ui/photo/capture/PhotoCaptureScreen.kt`: overlay dentro l'anteprima; togli la sezione "Controlli dal vivo".
- Modify: `app/src/main/java/com/plateau/app/ui/components/PlateauIcons.kt`: un'icona per `light`, `shadows`, `exposure`, `framing`, `distance` e per ogni altro `id` emesso da `CaptureQuality.checks`.
- Test: `app/src/test/java/com/plateau/app/domain/service/CheckAdviceTest.kt`, `app/src/test/java/com/plateau/app/ui/photo/CheckOverlayTest.kt`.

**Interfaces:**
- Produces: `object CheckAdvice { val priority: List<String> = listOf("framing", "distance", "light", "exposure", "shadows"); fun headline(checks: List<CaptureCheck>): String; fun advice(check: CaptureCheck): String }`. `headline`: la frase del primo controllo non OK secondo `priority` (FAIL prima di WARN; gli id fuori lista vanno in coda), `"Tutto a posto"` se sono tutti OK, `"Entra nell'inquadratura"` se la lista è vuota. `advice`: cosa fare per ogni id, una frase.
- Produces: `@Composable fun CheckOverlay(checks: List<CaptureCheck>, modifier: Modifier = Modifier)`: icone ≥ `Size` da 48 dp, stato con forma + colore (spunta, esclamativo, croce), tocco apre un fumetto con `label`, `detail` e `CheckAdvice.advice(...)`, che si chiude toccando fuori o dopo 4 s.

- [ ] **Step 1: Write the failing tests**: `headlinePrefersFailOverWarn` (framing WARN, light FAIL → frase di light), `headlineFollowsPriority` (shadows FAIL, distance FAIL → frase di distance), `headlineAllOk` (`"Tutto a posto"`), `headlineEmpty` (`"Entra nell'inquadratura"`), `everyEmittedIdHasAdvice` (per ogni id prodotto da `CaptureQuality.checks` su condizioni di esempio, `advice` non vuoto); Compose `tappingIconShowsTooltip` (tocca l'icona con descrizione "Niente ombre dure" → compare il testo del `detail`).
- [ ] **Step 2: Run** `--tests "*CheckAdvice*" --tests "*CheckOverlay*"`. Expected: FAIL.
- [ ] **Step 3: Implement** come da prima/dopo approvato in Task 2, con `@Preview` chiaro e scuro.
- [ ] **Step 4: Run** i test e la suite. Expected: PASS.
- [ ] **Step 5: Commit** `feat(foto): controlli grandi sopra l'anteprima, si toccano per capire cosa indicano`.

### Task 5: Modi di scatto e conto alla rovescia

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/body/ShutterMode.kt`: `enum class ShutterMode { MANUAL, WHEN_READY, PALM }`.
- Create: `app/src/main/java/com/plateau/app/data/repository/ShutterModeStore.kt` (DataStore, chiave `"shutter_mode"`, default `MANUAL`, sul modello di `PhotoConsentStore`).
- Create: `app/src/main/java/com/plateau/app/ui/photo/capture/CountdownBeeper.kt`: `interface CountdownBeeper { fun tick(); fun shutter() }`, implementazione con `ToneGenerator(AudioManager.STREAM_MUSIC, …)` fornita da Hilt.
- Modify: `PhotoCaptureViewModel.kt`, `PhotoCaptureScreen.kt` (il chip "Timer 5 s" diventa il selettore a tre voci; numero enorme al centro dell'anteprima; tocco sull'anteprima annulla il conto).
- Delete: `ui/photo/capture/CaptureScreen.kt`, `ui/photo/PhotoReportScreen.kt` e quanto resta senza chiamanti dopo (`PhotoReportViewModel`, `PhotoReportUiState`, `PhotoThresholds.TIMER_SECONDS`, `CaptureChecks.countdown`): verifica con grep, togli anche i loro test.
- Test: `app/src/test/java/com/plateau/app/ui/photo/PhotoCaptureModeTest.kt`

**Interfaces:**
- Produces in `PhotoCaptureViewModel`: `val shutterMode: StateFlow<ShutterMode>`, `fun selectMode(mode: ShutterMode)`, `fun onChecks(checks: List<CaptureCheck>, nowMs: Long)`, `fun onPalm(nowMs: Long)` (usata dalla Task 6), `fun cancelCountdown()`. `TIMER_SECONDS = 5` resta. `CaptureState.Countdown(n)` invariato, più `CaptureState.Paused(reason: String)` per il conto fermato in WHEN_READY.
- Regole: WHEN_READY avvia il conto quando `checks` non è vuota e tutti sono OK da almeno 1000 ms; con un FAIL durante il conto va in `Paused(CheckAdvice.headline(checks))` e riparte da 5 quando torna tutto OK da 1000 ms. PALM avvia il conto a `onPalm` e non si ferma per i controlli. `selectPose`, cambio fotocamera e `cancelCountdown` annullano il conto e tornano `Idle`. "Scatta" scatta subito in ogni modo. `beeper.tick()` a ogni secondo, `beeper.shutter()` allo scatto.

- [ ] **Step 1: Write the failing tests** (`runTest`, tempo virtuale): `manualShootsImmediately`; `whenReadyStartsAfterOneSecondAllOk` (OK a t=0 e t=900 → nessun conto; t=1000 → `Countdown(5)`); `whenReadyPausesOnFail` (FAIL durante il conto → `Paused`, nessuno scatto); `whenReadyRestartsFromFive`; `palmIgnoredOutsidePalmMode`; `palmStartsCountdownInPalmMode`; `poseChangeCancelsCountdown` (Review Focus 3); `modeIsRemembered` (`selectMode(PALM)` → `ShutterModeStore` contiene `PALM`); `beeperTicksFiveTimesThenShutter`.
- [ ] **Step 2: Run** `--tests "*PhotoCaptureModeTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement**. `PhotoCaptureScreen` passa a `onChecks` ogni nuovo valore di `checks` con `SystemClock.elapsedRealtime()`.
- [ ] **Step 4: Run** i test e la suite. Expected: PASS.
- [ ] **Step 5: Commit** `feat(foto): scatto automatico quando è tutto a posto, conto alla rovescia visibile e sonoro`.

### Task 6: Timer con il palmo aperto

**Files:**
- Modify: `app/build.gradle.kts`: `implementation("com.google.mediapipe:tasks-vision:<ultima stabile>")`.
- Create: `app/src/main/assets/gesture_recognizer.task`. **Scaricarlo richiede il permesso dell'utente**: chiedi indicando nome, origine (`storage.googleapis.com/mediapipe-models/gesture_recognizer/gesture_recognizer/float16/latest/gesture_recognizer.task`) e dimensione.
- Create: `app/src/main/java/com/plateau/app/domain/body/PalmVote.kt`: `class PalmVote(window: Int = 5, needed: Int = 3) { fun add(isPalm: Boolean): Boolean; fun reset() }`.
- Create: `app/src/main/java/com/plateau/app/data/body/PalmDetector.kt`: avvolge `GestureRecognizer` in `RunningMode.IMAGE`, aperto solo quando serve; `fun isOpenPalm(bitmap: Bitmap): Boolean` (categoria `Open_Palm` con punteggio ≥ 0.6); `fun close()`.
- Modify: `LiveBodyChecker.kt`: `@Volatile var palmEnabled: Boolean`; a ogni fotogramma, se attivo e passati ≥ 200 ms dall'ultimo, chiama `PalmDetector` e pubblica `val palm: SharedFlow<Unit>` quando `PalmVote.add` torna `true` (poi `reset()`).
- Modify: `PhotoCaptureViewModel.kt`: `palmEnabled = mode == PALM && state is Idle`; raccoglie `palm` e chiama `onPalm`.
- Modify: `PhotoCaptureScreen.kt`: sagoma della mano sull'anteprima quando il palmo è visto.
- Modify: `app/proguard-rules.pro`: `-keep class com.google.mediapipe.** { *; }` e `-keep class com.google.protobuf.** { *; }`.
- Test: `app/src/test/java/com/plateau/app/domain/body/PalmVoteTest.kt`

- [ ] **Step 1: Device check (prima di tutto il resto):** con un build debug minimo che logga `isOpenPalm` su ogni fotogramma, l'utente prova sul suo S25 a 2 e 3 metri, con la fotocamera frontale e quella posteriore. Expected: palmo riconosciuto in almeno 3 fotogrammi su 5. **Se fallisce, fermati e torna dall'utente** (vincolo del design).
- [ ] **Step 2: Write the failing tests**: `threeOfFiveTriggers` (`T,F,T,F,T` → l'ultima `add` torna `true`), `twoOfFiveDoesNot`, `oldFramesFallOutOfWindow` (`T,T,F,F,F,F,T` → `false`), `resetClears`.
- [ ] **Step 3: Run** `--tests "*PalmVote*"`. Expected: FAIL.
- [ ] **Step 4: Implement** come da interfacce.
- [ ] **Step 5: Run** i test e la suite. Expected: PASS.
- [ ] **Step 6: Release check**: `assembleRelease`, installa, modo Con la mano, mostra il palmo alla fotocamera dell'emulatore o del telefono. Expected: nessun crash in `logcat -b crash`, parte il conto.
- [ ] **Step 7: Commit** `feat(foto): il timer parte mostrando il palmo aperto`.

### Task 7: Galleria, schermo intero, elimina e sostituisci

**Files:**
- Modify: `app/src/main/java/com/plateau/app/ui/navigation/Destination.kt`: `data object PhotoGallery : Destination("photo-gallery", "Tutte le foto")`, `data class PhotoViewer(val photoId: String) : Destination("photo/${Uri.encode(photoId)}", "Foto")` con il suo pattern, e `PhotoCapture` con argomento opzionale `replaceId`.
- Create: `app/src/main/java/com/plateau/app/ui/photo/gallery/PhotoGalleryScreen.kt`, `PhotoViewerScreen.kt`, `PhotoGalleryViewModel.kt` (condiviso, `observeReports()`).
- Create: `app/src/main/java/com/plateau/app/ui/photo/gallery/GalleryGrouping.kt`: `fun groupByMonth(photos: List<BodyPhoto>, zone: ZoneId): List<Pair<YearMonth, List<BodyPhoto>>>` (mesi dal più recente, foto dal più recente).
- Modify: `MainActivity.kt` (due rotte `push`; la cattura con `replaceId` torna al viewer), `PhotoScreen.kt` (voce "Tutte le foto" e le azioni Sostituisci ed Elimina sul report della foto appena fatta), `PhotoCaptureViewModel.kt` (con `replaceId`: posa bloccata sulla posa della foto, `capture` chiama `repository.replacePhoto`).
- Test: `app/src/test/java/com/plateau/app/ui/photo/GalleryGroupingTest.kt`, `PhotoGalleryViewModelTest.kt`, un caso in `PhotoCaptureModeTest.kt`.

**Interfaces:**
- Consumes: `BodyPhotoRepository.replacePhoto`, `deletePhoto` (Task 3).
- Produces in `PhotoGalleryViewModel`: `val groups: StateFlow<List<Pair<YearMonth, List<PhotoReport>>>>`, `fun delete(photoId: String)`, `fun replaceFromGallery(photoId: String, uri: Uri)`, `val error: StateFlow<String?>`.
- Testi fissi: conferma `"Eliminare la foto di <giorno settimana> <giorno> <mese>? Non si può annullare."`; foglio Sostituisci con `"Scatta adesso"` e `"Dalla galleria"`.

- [ ] **Step 1: Write the failing tests**: `groupsByMonthNewestFirst` (foto del 3 dicembre, 14 dicembre e 20 novembre → `[Dic: 14, 3]`, `[Nov: 20]`); `deleteRemovesFromGroups`; `replaceFromGalleryFailureShowsError` (repository finto che fallisce → `error` con il messaggio, foto invariata); `captureWithReplaceIdCallsReplace` (`replaceId` presente → `replacePhoto` chiamato e non `saveAndAnalyze`, posa uguale a quella della foto).
- [ ] **Step 2: Run** `--tests "*Gallery*" --tests "*PhotoCaptureModeTest*"`. Expected: FAIL.
- [ ] **Step 3: Implement** come da prima/dopo approvato, con `@Preview` chiaro e scuro, `Motion.pushEnter` per le rotte nuove, e `HorizontalPager` nel viewer.
- [ ] **Step 4: Run** i test e la suite. Expected: PASS.
- [ ] **Step 5: Commit** `feat(foto): galleria di tutte le foto, sostituisci ed elimina`.

### Task 8: Rotelle tipo sveglia

**Files:**
- Create: `app/src/main/java/com/plateau/app/ui/components/WheelPicker.kt`: `@Composable fun WheelPicker(values: List<Int>, selected: Int, onSelected: (Int) -> Unit, label: String, format: (Int) -> String = { it.toString() }, modifier: Modifier = Modifier)`, con `LazyColumn` + snap, 5 righe visibili, centrale grande, vibrazione `HapticFeedbackType.TextHandleMove` a ogni cambio, semantica `progressBarRangeInfo`/`setProgress` per TalkBack.
- Create: `fun nearestIndex(values: List<Int>, value: Int): Int` nello stesso file.
- Modify: `ui/profile/RemindersCard.kt` (`ReminderTimeSheet`: due `WheelPicker`, ore `0..23` e minuti `0..55` a passi di 5, al posto di `TimeInput`; la regola mattino prima della sera resta), `ui/profile/ProfileSetupScreen.kt` e `ui/photo/ProfileSheet.kt` (anno di nascita con `WheelPicker` sull'intervallo di `parseProfileInput`; senza valore parte da `currentYear - 30`).
- Test: `app/src/test/java/com/plateau/app/ui/components/WheelPickerTest.kt`

- [ ] **Step 1: Write the failing tests**: `nearestIndexExact`, `nearestIndexBetweenStepsRoundsToNearest` (minuti `0,5,…,55`, valore `7` → indice di `5`, valore `8` → indice di `10`), `nearestIndexOutsideRangeClamps` (anno `1890` → primo valore; Review Focus 5); Compose `swipeChangesValue` (scorri di una riga verso l'alto → `onSelected` riceve il valore successivo).
- [ ] **Step 2: Run** `--tests "*WheelPicker*"`. Expected: FAIL.
- [ ] **Step 3: Implement** e sostituisci nei tre punti, con `@Preview` chiaro e scuro del componente.
- [ ] **Step 4: Run** i test, inclusi `ReminderSettingsViewModelTest` e `ProfileTests`, e la suite. Expected: PASS.
- [ ] **Step 5: Commit** `feat(profilo): rotelle tipo sveglia per orari e anno di nascita`.

### Task 9: Documentazione e verifica finale

- [ ] **Step 1:** `DESIGN.md`: righe per `CheckOverlay`, `WheelPicker`, i modi di scatto e la galleria nelle sezioni "Componenti" e "Interazioni".
- [ ] **Step 2:** `.\gradlew.bat :app:testDebugUnitTest` e `:app:assembleRelease`. Installa la release sopra la v1.2 sull'emulatore: il profilo resta, scatto, galleria, sostituisci, elimina e rotelle senza crash in `logcat -b crash`. Expected: tutto verde.
- [ ] **Step 3: Commit** `docs: componenti e interazioni di foto e rotelle`. Poi chiedi all'utente se pubblicare la release.
