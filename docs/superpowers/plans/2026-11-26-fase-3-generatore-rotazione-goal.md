# Fase 3: generatore di schede, rotazione bimestrale, obiettivo Volume/Definizione. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** L'utente crea una scheda da zero (giorni, minuti, gruppi muscolari, livello), l'app propone ogni 8 settimane una nuova scheda con esercizi simili sugli stessi gruppi muscolari, e un toggle Volume/Definizione registra l'obiettivo con storico.

**Architecture:** Tutta la logica di decisione sta in `domain/service` come codice puro Kotlin, testabile in JVM senza Android. I repository orchestrano Room, un solo `CoroutineWorker` chiama lo use case di rotazione, la UI Compose sta sopra ViewModel Hilt. Nessun cambio di schema Room: la rotazione usa `Plan.status = "draft"`, `Plan.origin = "rotated"` e `Plan.parentPlanId`, che esistono già.

**Tech Stack:** Kotlin 2.0.20, Room (KSP), Hilt, WorkManager + hilt-work, DataStore, Jetpack Compose Material3, JUnit4, Mockito-Kotlin, kotlinx-coroutines-test, Robolectric (test Room in-memory).

**Spec:** `README.md` (sezione Roadmap, Fase 3); ADR-004 (generatore e rotazione) e ADR-005 (catalogo) dell'architettura di Plateau; `Plateau-diagnostica-build.md` per i vincoli emersi dalla build.

## Global Constraints

- **Cancello di compilazione.** Ogni task termina con `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` verdi prima del commit. Il codice delle fasi 1-2 non era mai stato compilato (vedi diagnostica): non si accumula più di un task senza compilare.
- **Hilt.** `javax.inject.Singleton` (mai `dagger.hilt.android.scopes.Singleton`); `@InstallIn(SingletonComponent::class)` senza `.java`; ogni ViewModel ha `@HiltViewModel` e `@Inject constructor`; `MainActivity` ha `@AndroidEntryPoint`.
- **Date.** Usare `java.time` (minSdk 28: disponibile senza desugaring). Non usare `kotlinx.datetime`; se resta inutilizzata, rimuovere la dipendenza. Le durate in giorni si calcolano su `LocalDate`, mai dividendo millisecondi.
- **Serializzazione.** Solo tipi `@Serializable` concreti. Mai `Map<String, Any>`.
- **Stub kapt/KSP puliti.** Dopo ogni build: `grep -rl NonExistentClass app/build/tmp/kapt3/stubs` non deve dare risultati (se Hilt passa a KSP, il log di build non deve contenere righe `e:`).
- **Room.** Nessun cambio di schema in questa fase. Se diventa inevitabile: `version = 2`, `exportSchema = true`, `Migration(1, 2)` scritta e testata; `fallbackToDestructiveMigration()` cancellerebbe i log dell'utente e va tolto prima del primo rilascio.
- **UI.** Solo `MaterialTheme.colorScheme/typography/shapes`, `PlateauTheme.extras`, `Spacing`, `Size` (regole di `DESIGN.md`); una sola azione primaria per schermata; nessuno stato espresso solo dal colore.
- **Versioni librerie.** Non copiarle a memoria: verificarle su Maven Central/Google Maven prima di aggiungerle.
- **Convenzione weekday.** `PlanDay.weekday`: usare la stessa di `HomeViewModel.getTodaysWorkout` (verificarla con un test prima di scrivere i generatori; di seguito si assume 1 = lunedì ... 7 = domenica).

## Review Focus

1. **Catalogo troppo povero per un gruppo muscolare** (polpacci, trapezi, femorali sembrano sottili): il generatore deve restituire `Insufficient` con i gruppi mancanti, mai crashare né produrre giorni vuoti. Test: `noExercisesForMuscle_returnsInsufficient` (Task 4).
2. **Tempo per seduta irrealistico** (15 minuti, o 8 gruppi in un giorno): la scheda viene ridotta con un avviso, ogni giorno ha almeno un esercizio. Test: `tightTime15min_trimsButKeepsEveryDayNonEmpty` (Task 4).
3. **Il worker gira due volte** (retry, riavvio, app aperta mentre scatta il job): al massimo una bozza e una notifica. Test: `secondCall_returnsAlreadyPending_andCreatesNoSecondDraft` (Task 7), `doWork_twice_notifiesOnce` (Task 8).
4. **Cambio ora legale e fusi orari** nel calcolo delle 8 settimane. Test: `dstBoundary_doesNotShiftDueDate` (Task 7).
5. **Rotazione senza storico o con attrezzatura cambiata**: nessun sostituto non disponibile con l'attrezzatura dell'utente, nessun carico inventato. Test: `respectsEquipment` (Task 6), `noHistory_keepsOriginalTargetWeight` (Task 7).

---

### Task 0: Cancello di compilazione (applica la diagnostica)

> Già soddisfatto se il Task 0 della Fase 1 è completo: in quel caso saltarlo.

**Files:**
- Modify: i file elencati negli errori 1-8 di `Plateau-diagnostica-build.md` (`di/*.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `ProgressViewModel.kt`, `Converters.kt`, `MainActivity.kt`)
- Modify: `app/build.gradle.kts`

**Interfaces:**
- Produces: una base che compila e un tema di test pronto (`kotlinx-coroutines-test`, `androidx.work:work-testing`, Robolectric, `androidx.room:room-testing`).

- [ ] **Step 1: Applicare le correzioni 1-8 della diagnostica**, nell'ordine del capitolo 7 del documento.
- [ ] **Step 2: Spostare Hilt su KSP.** `ksp("com.google.dagger:hilt-compiler:$hilt_version")` e `ksp("androidx.hilt:hilt-compiler:1.2.0")` (serve per `@HiltWorker`); rimuovere il plugin `org.jetbrains.kotlin.kapt`, la riga `kapt(...)` e il blocco `ksp { arg("dagger.hilt.android.internal.projectType", "app") }`. Verificare che la versione 1.2.0 di `androidx.hilt:hilt-compiler` supporti KSP, altrimenti usare la prima che lo supporta.
- [ ] **Step 3: Aggiungere le dipendenze di test** elencate sopra, con versioni verificate su Maven.
- [ ] **Step 4: Run** `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`
  Expected: `BUILD SUCCESSFUL`; `ImportParserTest` e `ProgressCompletionTest` passano.
- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "fix: applica diagnostica build, Hilt su KSP, dipendenze di test"
```

---

### Task 1: Tipi condivisi e copertura del catalogo

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/model/GoalType.kt`
- Modify: `app/src/main/java/com/plateau/app/data/local/seed/CatalogSeed.kt`
- Test: `app/src/test/java/com/plateau/app/data/local/seed/CatalogSeedTest.kt`

**Interfaces:**
- Produces: `enum class GoalType { BULK, CUT, MAINTENANCE; companion object { fun from(value: String?): GoalType } }` (valori sconosciuti o null danno `MAINTENANCE`); `CatalogSeed.fundamentalIds: Set<String>` (gli id dei big lift già presenti nel seed: squat, panca piana, stacco, military press, rematore con bilanciere; non inventare id).

- [ ] **Step 1: Write the failing tests** in `CatalogSeedTest`:
  - `exerciseIds_areUnique`
  - `everyExercise_referencesExistingMuscleGroup`: `primaryMuscleId` e, se non nullo, `secondaryMuscleId` appartengono agli id di `CatalogSeed.muscleGroups`.
  - `aliases_areValidJsonStringArrays`
  - `mainGroups_haveEnoughExercises`: per ciascuno di `chest, back, quads, hamstrings, glutes, shoulders, biceps, triceps, calves, abs`: almeno 4 esercizi con quel `primaryMuscleId` e almeno 2 con `difficulty == 1`. Le soglie (4 e 2) sono una decisione di questo piano: servono ad avere alternative per rotazione e livelli.
  - `fundamentalIds_allExistInCatalog`
  - `goalTypeFrom_unknownOrNull_isMaintenance`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*CatalogSeedTest"`. Expected: FAIL sui gruppi sotto soglia (e perché `GoalType`/`fundamentalIds` non esistono).
- [ ] **Step 3: Implement** `GoalType`, `CatalogSeed.fundamentalIds` e gli esercizi mancanti in `CatalogSeed.kt`, con alias IT/EN, pattern, attrezzatura e difficoltà coerenti con i campi di `Exercise`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: GoalType e copertura del catalogo per generatore e rotazione"`

---

### Task 2: Obiettivi di volume e scelta dello split

**Files:**
- Create: `domain/service/SplitSelector.kt` (e `domain/service/VolumeTargets.kt` solo se non esiste già dalla Fase 2, Task 10; in quel caso aggiungere solo i test mancanti)
- Test: `domain/service/VolumeTargetsTest.kt`, `domain/service/SplitSelectorTest.kt`

**Interfaces:**
- Produces:
  - `object VolumeTargets { fun weeklySets(level: Int): IntRange }`: 1 → `8..10`, 2 → `12..16`, 3 → `16..20` (serie per gruppo a settimana, dall'ADR-004); altro livello → `IllegalArgumentException`.
  - `enum class SplitType { FULL_BODY, UPPER_LOWER, PPL }`
  - `object SplitSelector { fun select(daysPerWeek: Int): SplitType; fun weekdays(daysPerWeek: Int): List<Int>; fun templates(split: SplitType, daysPerWeek: Int, requested: Set<String>): List<DayTemplate> }`
  - `data class DayTemplate(val label: String, val muscleIds: List<String>)`

- [ ] **Step 1: Write the failing tests:**
  - `select_mapsDaysToSplit`: 1, 2, 3 → `FULL_BODY`; 4 → `UPPER_LOWER`; 5, 6 → `PPL`.
  - `select_rejects0And7` (`IllegalArgumentException`).
  - `weekdays_hasSizeOfDays_andIsStrictlyIncreasing` per ogni valore 1..6; valori fissati: 1 → `[1]`, 2 → `[1, 4]`, 3 → `[1, 3, 5]`, 4 → `[1, 2, 4, 5]`, 5 → `[1, 2, 3, 4, 5]`, 6 → `[1, 2, 3, 4, 5, 6]`.
  - `templates_everyRequestedMuscleAppears`.
  - `templates_neverContainsEmptyDay` (con 1 solo gruppo e 5 giorni, i gruppi si ripetono).
  - `templates_fullBody3Days_eachMuscleAtLeastTwice`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*SplitSelectorTest" --tests "*VolumeTargetsTest"`. Expected: FAIL (classi inesistenti).
- [ ] **Step 3: Implement** le due `object`. Partizione dei gruppi: Push = `chest, shoulders, triceps`; Pull = `back, rear_delts, traps, biceps, forearms, lower_back`; Legs = `quads, hamstrings, glutes, calves, abs`; Upper = Push + Pull; Lower = Legs. I gruppi non richiesti vengono filtrati; i gruppi richiesti ma non coperti dalla partizione finiscono nel giorno meno carico.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: target di volume e selezione dello split"`

---

### Task 3: Stima della durata di una seduta

**Files:**
- Create: `domain/service/SessionTimeEstimator.kt`
- Test: `domain/service/SessionTimeEstimatorTest.kt`

**Interfaces:**
- Produces: `data class PlannedItem(val exercise: Exercise, val sets: Int, val restSec: Int)`; `object SessionTimeEstimator { fun minutes(items: List<PlannedItem>): Int; fun defaultRestSec(isCompound: Boolean): Int }` (`defaultRestSec` delega a `RestDefaults.restSec` della Fase 2, Task 3, se esiste: stessi valori 120 e 75).

- [ ] **Step 1: Write the failing tests:**
  - `fourSetsRest120_is16Minutes`: (4 × (45 + 120) + 300) / 60 = 16.
  - `partialMinute_roundsUp`: 961 secondi → 17.
  - `emptyList_isZero`.
  - `defaultRest_compound120_isolation75`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*SessionTimeEstimatorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Formula dall'ADR-004: Σ serie × (45 s di esecuzione + recupero) + 300 s di riscaldamento, arrotondata per eccesso ai minuti. Il riscaldamento di 5 minuti e i recuperi di default (120 s composti, 75 s isolamento, dentro l'intervallo 60-180 s dell'ADR) sono decisioni di questo piano.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: stima durata seduta"`

---

### Task 4: PlanGenerator e salvataggio

**Files:**
- Create: `domain/service/PlanGenerator.kt`, `domain/model/GeneratedPlan.kt`
- Modify: `data/local/dao/ExerciseDao.kt` (nuova `suspend fun getAllOnce(): List<Exercise>`), `data/repository/ExerciseRepository.kt`, `data/repository/PlanRepository.kt`
- Test: `domain/service/PlanGeneratorTest.kt` (liste di `Exercise` fittizie, nessun database), `data/repository/PlanRepositoryGeneratedTest.kt` (Robolectric, Room in-memory)

**Interfaces:**
- Consumes: `VolumeTargets.weeklySets`, `SplitSelector`, `SessionTimeEstimator`, `GoalType`, `Exercise`.
- Produces:
  - `data class GeneratorRequest(val daysPerWeek: Int, val minutesPerSession: Int, val muscleIds: Set<String>, val level: Int, val goal: GoalType, val equipment: Set<String>)`
  - `data class GeneratedPlan(val name: String, val level: Int, val goal: GoalType, val days: List<GeneratedDay>)`, `data class GeneratedDay(val weekday: Int, val label: String, val items: List<GeneratedItem>)`, `data class GeneratedItem(val exerciseId: String, val sets: Int, val repsMin: Int, val repsMax: Int, val restSec: Int)`
  - `sealed interface GeneratorResult { data class Success(val plan: GeneratedPlan, val warnings: List<GeneratorWarning>) : GeneratorResult; data class Insufficient(val muscleIds: Set<String>) : GeneratorResult }`; `sealed interface GeneratorWarning { data class TimeExceeded(val day: Int, val estimatedMinutes: Int) : GeneratorWarning; data class BelowVolumeTarget(val muscleId: String, val sets: Int) : GeneratorWarning }`
  - `class PlanGenerator @Inject constructor(private val exercises: ExerciseRepository) { suspend fun generate(request: GeneratorRequest): GeneratorResult }`
  - `PlanRepository.saveGenerated(plan: GeneratedPlan, activate: Boolean): String` (restituisce il `planId`).

- [ ] **Step 1: Write the failing tests** in `PlanGeneratorTest`:
  - `beginner3Days_fullBody_coversRequestedMuscles`: ogni gruppo richiesto compare e ogni giorno rispetta `minutesPerSession`.
  - `equipmentFilter_excludesBarbellWhenOnlyDumbbells` (il `bodyweight` è sempre ammesso).
  - `difficultyFilter_neverExceedsLevel`.
  - `noExercisesForMuscle_returnsInsufficient`: richiesto `calves` senza esercizi per polpacci → `Insufficient(setOf("calves"))`.
  - `tightTime15min_trimsButKeepsEveryDayNonEmpty`.
  - `sameRequest_sameOutput` (determinismo: nessun `Random`, ordine per `isCompound` decrescente, `difficulty` crescente, `id` crescente).
  - `repRangesByGoal`: BULK composti 6-10 e isolamento 10-15; CUT composti 8-12 e isolamento 12-15; MAINTENANCE composti 8-12 e isolamento 10-15 (decisione di questo piano: l'ADR dice solo che l'obiettivo influenza "leggermente" i range).
  - `weeklySetsPerMuscle_withinTargetRange_orWarnedWhenTrimmed`.
  In `PlanRepositoryGeneratedTest`:
  - `saveGenerated_activateTrue_archivesPreviousActive_andLeavesExactlyOneActive`
  - `saveGenerated_activateFalse_createsDraft_withOriginGenerated`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PlanGeneratorTest" --tests "*PlanRepositoryGeneratedTest"`. Expected: FAIL (classi e metodi inesistenti).
- [ ] **Step 3: Implement** `PlanGenerator.generate`. Regole: filtrare per `difficulty <= level` e attrezzatura; obiettivo iniziale = estremo inferiore di `weeklySets(level)` per gruppo, ripartito sui giorni in cui il gruppo compare; 3 serie per isolamento e 4 per composto; composti prima degli isolamenti. Se la durata sfora: rimuovere gli isolamenti meno prioritari uno alla volta, poi scendere a 2 serie per esercizio; se sfora ancora, mantenere e aggiungere `TimeExceeded`.
- [ ] **Step 4: Implement** `PlanRepository.saveGenerated` in una transazione: crea `Plan(origin = "generated", status = if (activate) "active" else "draft")`, i `PlanDay` con i weekday di `SplitSelector.weekdays`, i `PlanExercise` con `id` UUID e `order` progressivo; se `activate`, il piano attivo precedente passa a `archived`. Se la Fase 1 è completa, riusare `PlanRepository.createManualPlan(..., origin = "generated")` e `PlanRepository.activate` invece di duplicare la transazione.
- [ ] **Step 5: Run** il comando dello Step 2. Expected: PASS.
- [ ] **Step 6: Commit** `git commit -m "feat: PlanGenerator e salvataggio schede generate"`

---

### Task 5: Obiettivo Volume/Definizione (GoalRepository e toggle)

**Files:**
- Create: `data/repository/GoalRepository.kt`, `ui/components/GoalToggle.kt`
- Modify: `data/local/dao/GoalDao.kt` (aggiungere `@Transaction` su un metodo `closeCurrentAndInsert` se serve)
- Test: `data/repository/GoalRepositoryTest.kt` (Robolectric), `ui/components/GoalToggleTest.kt` (Compose, `androidTest`)

**Interfaces:**
- Consumes: `GoalType`, `GoalDao` (`getCurrentGoal()`, `insert`, `update`).
- Produces: `class GoalRepository @Inject constructor(private val goalDao: GoalDao) { fun observeCurrent(): Flow<GoalType>; suspend fun set(type: GoalType, now: Long = System.currentTimeMillis()) }`; `@Composable fun GoalToggle(selected: GoalType, onSelect: (GoalType) -> Unit, modifier: Modifier = Modifier)`.

- [ ] **Step 1: Write the failing tests:**
  - `set_closesPreviousAndOpensNew`: dopo `set(BULK)` poi `set(CUT)`: il goal BULK ha `toDate != null`, quello CUT ha `toDate == null`.
  - `set_sameType_isNoOp`.
  - `observeCurrent_emptyDb_isMaintenance`.
  - `set_calledTwiceQuickly_leavesSingleOpenGoal` (invariante: al massimo una riga con `toDate == null`).
  - `history_neverDeleted`.
  - Compose: `toggle_showsTwoOptions_withSelectedStateExposedToAccessibility` ("Volume" e "Definizione"; lo stato selezionato ha anche un'icona di spunta, non solo il colore).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*GoalRepositoryTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** `GoalRepository` (chiusura del goal corrente e inserimento del nuovo in un'unica transazione, `id` UUID) e `GoalToggle` (controllo segmentato a due posizioni: Volume = `BULK`, Definizione = `CUT`; con `MAINTENANCE` nessuna posizione è selezionata, e il primo tocco imposta l'obiettivo). Posizionarlo in testa alla schermata Progressi e nel wizard del generatore.
- [ ] **Step 4: Run** il comando dello Step 2 più i test Compose su dispositivo/emulatore. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: obiettivo Volume/Definizione con storico"`

---

### Task 6: ExerciseSubstitutor (logica di sostituzione)

**Files:**
- Create: `domain/service/ExerciseSubstitutor.kt`
- Test: `domain/service/ExerciseSubstitutorTest.kt`

**Interfaces:**
- Produces: `object ExerciseSubstitutor { fun pick(original: Exercise, candidates: List<Exercise>, previousCycleIds: Set<String>, userLevel: Int, equipment: Set<String>): Exercise? }`

- [ ] **Step 1: Write the failing tests:**
  - `neverReturnsOriginal`
  - `sameMuscleAndPattern`: stesso `primaryMuscleId` e `movementPattern`.
  - `respectsEquipment`: nessun candidato con attrezzatura non disponibile (`bodyweight` sempre ammesso).
  - `difficultyWithinPlusMinusOne_andNotAboveUserLevel`
  - `keepsCompoundAsCompound`
  - `prefersExerciseNotUsedInPreviousCycle`
  - `fallsBackToPreviousCycleExercise_whenOnlyOption`
  - `returnsNullWhenNoCandidate`
  - `deterministic_tieBreakById`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ExerciseSubstitutorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Vincoli obbligatori nell'ordine elencato nei test; ordinamento dei candidati: non usati nel ciclo precedente prima, poi stessa difficoltà dell'originale, poi `id` crescente. Restituire `null` se nessuno passa i vincoli.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: sostituzione esercizi per rotazione"`

---

### Task 7: RotatePlanUseCase (rotazione ogni 8 settimane)

**Files:**
- Create: `domain/usecase/RotatePlanUseCase.kt`, `domain/model/RotationResult.kt`, `data/repository/RotationSettingsRepository.kt`
- Modify: `data/repository/PlanRepository.kt` (`getActiveOnce()`, `getDraftsOnce()`, `getDetailOnce(planId)`, `saveRotatedDraft(...)`), `data/repository/ProgressRepository.kt` o `SetLogDao` (ultimo peso di lavoro per esercizio: usare `getLastSet(exerciseId)` già esistente)
- Test: `domain/usecase/RotatePlanUseCaseTest.kt`

**Interfaces:**
- Consumes: `ExerciseSubstitutor.pick`, `CatalogSeed.fundamentalIds`, `PlanRepository`, `ExerciseRepository.getAllOnce()`, `UserProfileRepository.getProfileOnce()` (livello e attrezzatura).
- Produces: `sealed interface RotationResult { data class Created(val planId: String) : RotationResult; data class NotDue(val daysLeft: Long) : RotationResult; data class AlreadyPending(val planId: String) : RotationResult; data object NoActivePlan : RotationResult; data object Disabled : RotationResult }`; `data class RotationSettings(val enabled: Boolean = true, val keepFundamentals: Boolean = true)` (in DataStore via `RotationSettingsRepository`); `class RotatePlanUseCase @Inject constructor(...) { suspend operator fun invoke(today: LocalDate = LocalDate.now()): RotationResult }`.

- [ ] **Step 1: Write the failing tests:**
  - `notDue_at55Days_returnsNotDue`; `due_at56Days_createsDraft`.
  - `dstBoundary_doesNotShiftDueDate`: scheda attiva con `startDate` = 1 ottobre 2026 (ora locale), `today` = 26 novembre 2026 (56 giorni esatti, con il cambio ora legale del 25 ottobre in mezzo) → `Created`.
  - `secondCall_returnsAlreadyPending_andCreatesNoSecondDraft`.
  - `userDraftExists_neverCreatesRotation`: una bozza con `origin != "rotated"` blocca la rotazione (non si sovrascrive il lavoro dell'utente).
  - `volumePerMuscleUnchanged`: serie per gruppo muscolare uguali tra scheda vecchia e bozza.
  - `fundamentalsKept_whenSettingEnabled`; `fundamentalsRotated_whenSettingDisabled`.
  - `noHistory_keepsOriginalTargetWeight`; `substitutedExercise_hasNullTargetWeight`.
  - `noActivePlan_returnsNoActivePlan`; `disabled_returnsDisabled`.
  - `draft_hasOriginRotated_status_draft_andParentPlanIdOfActive`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*RotatePlanUseCaseTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** `invoke`. Scadenza: `ChronoUnit.DAYS.between(startLocalDate, today) >= 56`, con `startLocalDate = Instant.ofEpochMilli(plan.startDate).atZone(ZoneId.systemDefault()).toLocalDate()`. Bozza: copia giorni ed esercizi; per ogni esercizio non escluso dal setting, `ExerciseSubstitutor.pick(..., previousCycleIds = tutti gli exerciseId della scheda attiva, ...)`; se `null`, tenere l'originale. Serie, range di ripetizioni e recuperi restano invariati. `targetWeight`: per gli esercizi mantenuti, ultimo peso di lavoro dai log se esiste, altrimenti il valore originale; per i sostituiti, `null` (nessun carico inventato: l'utente lo trova alla prima seduta con la precompilazione). Nome: `"<nome scheda> (rotazione)"`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: rotazione bimestrale delle schede come bozza"`

---

### Task 8: RotationWorker, schedulazione e notifica

**Files:**
- Create: `work/RotationWorker.kt`, `work/RotationScheduler.kt`, `notification/RotationNotifier.kt`
- Modify: `PlateauApplication.kt` (`Configuration.Provider` con `HiltWorkerFactory`), `AndroidManifest.xml` (disattivare l'inizializzatore di default di WorkManager con `tools:node="remove"` sul provider `androidx.startup`), `MainActivity.kt` (chiamare `RotationScheduler.ensureScheduled` e la verifica all'apertura)
- Test: `app/src/test/.../work/RotationWorkerTest.kt` (`TestListenableWorkerBuilder`, dipendenza `work-testing`)

**Interfaces:**
- Consumes: `RotatePlanUseCase.invoke`, `RotationResult`.
- Produces: `@HiltWorker class RotationWorker @AssistedInject constructor(@Assisted context: Context, @Assisted params: WorkerParameters, private val rotatePlan: RotatePlanUseCase, private val notifier: RotationNotifier) : CoroutineWorker`; `object RotationScheduler { const val UNIQUE_NAME = "plan-rotation-check"; fun ensureScheduled(context: Context) }`; `class RotationNotifier @Inject constructor(...) { fun notifyDraftReady(planId: String) }`.

- [ ] **Step 1: Write the failing tests:**
  - `doWork_whenDue_createsOneDraft_andNotifiesOnce`
  - `doWork_whenNotDue_returnsSuccess_withoutNotification`
  - `doWork_twice_notifiesOnce`
  - `doWork_onException_retries_andFailsAfterThreeAttempts`
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*RotationWorkerTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** `ensureScheduled`: `PeriodicWorkRequest` ogni 24 ore con `ExistingPeriodicWorkPolicy.KEEP` e nome univoco. Il worker restituisce `success` anche per `NotDue`; su eccezione `retry()` finché `runAttemptCount < 3`, poi `failure()`. Canale di notifica "Rotazione scheda"; richiesta del permesso `POST_NOTIFICATIONS` (API 33+) al momento della prima bozza, non all'avvio; la notifica apre la schermata Schede.
- [ ] **Step 4: Run** il comando dello Step 2. Expected: PASS.
- [ ] **Step 5: Verifica manuale** su dispositivo: la verifica all'apertura dell'app copre i produttori che limitano i job in background; controllare con la batteria non ottimizzata.
- [ ] **Step 6: Commit** `git commit -m "feat: worker di rotazione con notifica"`

---

### Task 9: UI: wizard del generatore e revisione della bozza

**Files:**
- Modify: `ui/plans/PlansViewModel.kt` (oggi 9 righe con un TODO), `ui/plans/PlansScreen.kt`, `data/repository/PlanRepository.kt` (`activateDraft`, `discardDraft`)
- Create: `ui/plans/GeneratorWizard.kt`, `ui/plans/DraftReviewCard.kt`
- Test: `ui/plans/PlansViewModelTest.kt`, `data/repository/PlanRepositoryActivationTest.kt`

**Interfaces:**
- Consumes: `PlanGenerator.generate`, `GeneratorRequest`, `GeneratorResult`, `PlanRepository.saveGenerated`, `GoalRepository.observeCurrent`, `UserProfileRepository.getProfileOnce`.
- Produces: `PlanRepository.activateDraft(planId: String)` (se la Fase 1 è completa delega a `PlanRepository.activate`; transazione: la scheda attiva diventa `archived`, la bozza `active` con `startDate` = inizio del giorno corrente) e `discardDraft(planId: String)` (elimina solo bozze).

- [ ] **Step 1: Write the failing tests:**
  - `activateDraft_leavesExactlyOneActive`
  - `discardDraft_deletesDraftOnly` (una scheda attiva o archiviata non viene eliminata)
  - `viewModel_generate_emitsInsufficientState_withMuscleNames`
  - `viewModel_defaultsFromProfile` (livello e attrezzatura dal profilo, obiettivo dal `GoalRepository`)
  - `viewModel_wizardStepsValidate` (giorni 1-6, minuti 20-120)
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PlansViewModelTest" --tests "*PlanRepositoryActivationTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** `PlansViewModel` (`@HiltViewModel`) e il wizard a passi: giorni (1-6), minuti per seduta (20-120), gruppi muscolari (multi-selezione), livello, attrezzatura; anteprima con elenco per giorno, minuti stimati e avvisi; azioni "Crea come bozza" e "Crea e attiva" (una sola primaria per schermata). `DraftReviewCard` mostra le coppie "Esercizio vecchio → nuovo" della bozza di rotazione con "Attiva" e "Scarta". La modifica manuale della bozza è fuori scope (YAGNI).
- [ ] **Step 4: Run** il comando dello Step 2. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: wizard generatore e revisione bozza di rotazione"`

---

### Task 10: Verifica della fase

**Files:**
- Modify: `README.md` (spuntare la Fase 3 nella roadmap)

- [ ] **Step 1: Run** `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`. Expected: `BUILD SUCCESSFUL`, nessun test rosso, `grep -rl NonExistentClass app/build/tmp/kapt3/stubs` vuoto (o log KSP senza righe `e:`).
- [ ] **Step 2: Verifica manuale su dispositivo.** Creare una scheda 3 giorni da 45 minuti → la Home mostra l'allenamento di oggi nei giorni previsti; con un'azione di debug (non rilasciata) portare `startDate` della scheda attiva a 57 giorni fa → il job crea una bozza e una sola notifica; "Attiva" lascia una sola scheda attiva; il toggle Volume/Definizione cambia i range di ripetizioni nel successivo generatore.
- [ ] **Step 3: Commit** `git commit -m "docs: Fase 3 completata"`

---

## Fuori scope (YAGNI)

- Split PHUL e altri split oltre a full body, upper/lower e PPL.
- Modifica manuale delle bozze; attivazione automatica dopo N giorni (la bozza richiede sempre conferma).
- Raccomandazioni di Scopri in funzione dell'obiettivo Volume/Definizione.
- Settimana di scarico (deload).
