# Fase 1: consolidamento di catalogo, schede manuali, Home "oggi", logging e progressi. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rendere reale la Fase 1: il catalogo viene caricato, l'utente crea una scheda manuale, la Home mostra l'allenamento del giorno, la sessione registra serie con timer di recupero, e i progressi (e1RM, volume, PR, doppia progressione) si calcolano dai log veri.

**Architecture:** La logica di calcolo (e1RM, PR, doppia progressione, risoluzione del giorno, assemblaggio della scheda) sta in codice Kotlin puro testabile in JVM. I repository espongono `Flow` costruiti correttamente (niente `Flow` usati come valori, niente `!!` sui dati del database). I ViewModel Hilt espongono un solo `StateFlow<UiState>`. Nessun cambio di schema Room.

**Tech Stack:** Kotlin 2.0.20, Room (KSP), Hilt, DataStore, Jetpack Compose Material3 + Navigation Compose, JUnit4, Mockito-Kotlin, kotlinx-coroutines-test, Robolectric (Room in-memory).

**Spec:** `README.md` (sezione Roadmap, Fase 1; sezioni Schermate e Modello dati); ADR-005 (catalogo) e il capitolo "Core tracking" dell'architettura di Plateau; `Plateau-diagnostica-build.md`.

## Stato di partenza (verificato nel codice)

Il README segna la Fase 1 come completata, ma il codice è schema e schermate statiche, mai compilate:

- Il catalogo non viene mai caricato: `SeedRepository.seedIfEmpty()` non è chiamato da nessuna parte.
- Errori di compilazione oltre a quelli della diagnostica: `SetLogSummary` dichiarata due volte in `domain/model` (`PlanDetail.kt` e `ExerciseDetail.kt`); `PlanRepository.buildPlanDetail` tratta `Flow` come valori e chiama funzioni `suspend` fuori da un contesto sospendibile; `SessionRepository.getSession` restituisce come `Flow` un metodo DAO `suspend`; `getLastSetForExercise` dichiara `Pair` ma il DAO restituisce `LastSet`; `ExerciseRepository.getExerciseDetail` ha gli stessi problemi; in `ProgressRepository` l'espressione `currentE1RM - x?.e1rm ?: 0.0` non compila.
- Logica assente: `SessionViewModel`, `PlansViewModel` e `ProgressViewModel` sono vuoti (quest'ultimo contiene solo `completionPercent`); `SessionRepository.endSession` non fa nulla; `getVolumeMetrics`, `getRecentPRs` e `getDoubleProgressionSuggestions` restituiscono dati finti; il timer di recupero è un TODO; la Sessione mostra "Panca piana" fisso; la Home mostra un record fisso ("100 kg × 8 (e1RM 127 kg)"); i grafici di Progressi sono segnaposto.
- Collegamenti mancanti: la rotta `session` non riceve il giorno della scheda; la barra inferiore usa uno stato `remember` separato dalla navigazione.
- Test esistenti: solo `ProgressCompletionTest` e `ImportParserTest`.

## Global Constraints

- **Percorsi:** relativi a `app/src/main/java/com/plateau/app/` (test in `app/src/test/java/com/plateau/app/`).
- **Cancello di compilazione.** Ogni task termina con `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` verdi prima del commit; mai più di un task senza compilare.
- **Hilt.** `javax.inject.Singleton`; `@InstallIn(X::class)` senza `.java`; ogni ViewModel `@HiltViewModel` con `@Inject constructor`; `MainActivity` con `@AndroidEntryPoint`.
- **Room e coroutine.** Una funzione DAO `suspend` non si chiama in lambda non sospendibili; un `Flow` non si usa come valore; mai `!!` su dati letti dal database (usare `?: return`/`mapNotNull`). Le query reattive restituiscono `Flow`, le letture puntuali sono `suspend`.
- **Tempo.** Le funzioni che dipendono dall'ora ricevono un `java.time.Clock` (o `LocalDate`) per poter essere testate; mai `System.currentTimeMillis()` dentro la logica di dominio.
- **Date.** Solo `java.time`; `PlanDay.weekday`: 1 = lunedì ... 7 = domenica, `null` per i giorni con sola etichetta.
- **Numeri in input.** I campi peso e ripetizioni accettano virgola o punto decimale ("62,5" e "62.5").
- **UI.** Solo token del tema e componenti di `DESIGN.md`; una sola azione primaria per schermata; nessuno stato espresso solo dal colore.
- **Room.** Nessun cambio di schema. Se inevitabile: `version = 2`, `exportSchema = true`, `Migration(1, 2)` testata; `fallbackToDestructiveMigration()` va tolto prima del primo rilascio.
- **Test del database.** Test Room con Robolectric e database in-memory tramite l'helper `TestDb.create()` (Task 0).

## Review Focus

1. **Input dei carichi:** virgola decimale italiana, campi vuoti, zero, negativi, valori enormi: nessuna serie non valida viene salvata. Test: `decimalComma_isAccepted`, `completeSet_rejectsZeroRepsAndNegativeWeight`, `completeSet_rejectsAbsurdWeight` (Task 5).
2. **Uscita a metà sessione** (indietro, rotazione schermo, app uccisa): nessuna sessione vuota nel database, le serie già completate restano, il timer di recupero riprende dal tempo reale. Test: `backWithoutSets_createsNoSession`, `restTimer_isComputedFromTimestamps` (Task 5).
3. **Home senza dati:** nessuna scheda attiva, giorno di riposo, giorno senza weekday: nessun crash, stati dedicati. Test: `resolve_noPlan`, `resolve_restDay_*`, `resolve_dayWithoutWeekday_isNeverMatched` (Task 7).
4. **Primo utilizzo senza log:** progressi vuoti senza divisioni per zero, `NaN` o `!!`. Test: `getE1RMTrend_noLogs_isNull`, `fit_flatSeries_doesNotDivideByZero`, `e1rm_zeroOrNegativeInput_isZero` (Task 3, 4, 9).
5. **Invarianti dei dati:** una sola scheda attiva; una sessione a cavallo della mezzanotte appartiene al giorno in cui è iniziata; catalogo caricato anche se l'app viene chiusa durante il primo avvio. Test: `activate_leavesExactlyOneActive` (Task 8), `finishAfterMidnight_keepsStartDate` (Task 5), `seedIfEmpty_interruptedAfterMuscleGroups_recovers` (Task 1).

---

### Task 0: Cancello di compilazione e infrastruttura di test

**Files:**
- Modify: i file degli errori 1-8 di `Plateau-diagnostica-build.md` (`di/*.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `ProgressViewModel.kt`, `Converters.kt`, `MainActivity.kt`), `app/build.gradle.kts`
- Create: `app/src/test/java/com/plateau/app/TestDb.kt`

**Interfaces:**
- Produces: una build verde; `object TestDb { fun create(): PlateauDatabase }` (Room in-memory con `allowMainThreadQueries()`, usabile nei test Robolectric); dipendenze di test (`kotlinx-coroutines-test`, Robolectric, `androidx.test:core`, `androidx.room:room-testing`).

- [ ] **Step 1: Applicare le correzioni 1-8 della diagnostica** nell'ordine del suo capitolo 7.
- [ ] **Step 2: Spostare Hilt su KSP:** `ksp("com.google.dagger:hilt-compiler:$hilt_version")`; rimuovere il plugin `org.jetbrains.kotlin.kapt`, la riga `kapt(...)` e il blocco `ksp { arg("dagger.hilt.android.internal.projectType", "app") }`.
- [ ] **Step 3: Aggiungere le dipendenze di test** e `TestDb`, con versioni verificate su Maven (non a memoria). Rimuovere `kotlinx-datetime` e `datastore-preferences-rxjava3` se inutilizzate.
- [ ] **Step 4: Run** `./gradlew clean :app:assembleDebug`. Expected: l'unico errore residuo atteso riguarda i problemi del Task 2 (repository e `SetLogSummary` duplicata); se la build è già verde, passare oltre.
- [ ] **Step 5: Commit** `git commit -m "fix: applica diagnostica build e prepara test del database"`

> Se questo task è completo, il Task 0 della Fase 3 è già soddisfatto.

---

### Task 1: Caricamento del catalogo all'avvio

**Files:**
- Modify: `data/repository/SeedRepository.kt`, `PlateauApplication.kt`, `di/RepositoryModule.kt` (rimuovere il `@Provides` ridondante: la classe ha già `@Inject constructor`)
- Create: `di/ApplicationScopeModule.kt`
- Test: `data/repository/SeedRepositoryTest.kt` (Robolectric con `TestDb`)

**Interfaces:**
- Produces: qualificatore `@ApplicationScope` per un `CoroutineScope(SupervisorJob() + Dispatchers.IO)`; `SeedRepository.seedIfEmpty()` idempotente e transazionale.

- [ ] **Step 1: Write the failing tests:**
  - `seedIfEmpty_insertsMuscleGroupsAndExercises`
  - `seedIfEmpty_calledTwice_insertsNothingTheSecondTime` (conteggi uguali)
  - `seedIfEmpty_interruptedAfterMuscleGroups_recovers`: database con i gruppi muscolari ma senza esercizi → dopo `seedIfEmpty` gli esercizi ci sono (oggi il controllo guarda solo i gruppi e il catalogo resterebbe vuoto per sempre).
  - `seedIfEmpty_doesNotOverwriteUserExercises` (righe con `source = "user"` intatte).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*SeedRepositoryTest"`. Expected: FAIL (il terzo test, oggi).
- [ ] **Step 3: Implement.** `seedIfEmpty` dentro `database.withTransaction { ... }`: inserisce i gruppi se mancano e gli esercizi del catalogo (`source = "catalog"`) se mancano, con `OnConflictStrategy.IGNORE`. `PlateauApplication.onCreate` lancia `seedIfEmpty()` sullo `@ApplicationScope`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "fix: carica il catalogo all'avvio in modo transazionale"`

---

### Task 2: Modelli di dominio e repository di lettura

**Files:**
- Create: `domain/model/SetLogSummary.kt`, `domain/service/PlanDetailAssembler.kt`
- Modify: `domain/model/PlanDetail.kt` e `domain/model/ExerciseDetail.kt` (rimuovere la `SetLogSummary` duplicata), `data/repository/PlanRepository.kt`, `data/repository/SessionRepository.kt`, `data/repository/ExerciseRepository.kt`, `data/local/dao/WorkoutSessionDao.kt` (`observeById`, `updateDuration`), `data/local/dao/ExerciseDao.kt` (`observeById`), `data/local/dao/PlanExerciseDao.kt` (`getByPlanId(planId)` con join su `plan_days`)
- Test: `domain/service/PlanDetailAssemblerTest.kt`, `data/repository/PlanRepositoryDetailTest.kt`, `data/repository/SessionRepositoryTest.kt`, `data/repository/ExerciseRepositoryDetailTest.kt`

**Interfaces:**
- Produces:
  - `object PlanDetailAssembler { fun assemble(plan: Plan, days: List<PlanDay>, planExercises: List<PlanExercise>, exercises: Map<String, Exercise>, recentLogs: List<SetLog>): PlanDetail }`
  - `PlanRepository.getActivePlanDetail(): Flow<PlanDetail?>` (con `flatMapLatest` sul piano attivo e `combine` di giorni, esercizi del piano, catalogo e log degli ultimi 28 giorni)
  - `SessionRepository.observeSession(sessionId: String): Flow<WorkoutSession?>`; `suspend fun endSession(sessionId: String, durationSec: Int)` (aggiorna la riga); `suspend fun getLastSetForExercise(exerciseId: String): LastSet?`
  - `ExerciseRepository.getExerciseDetail(exerciseId: String): Flow<ExerciseDetail?>`

- [ ] **Step 1: Write the failing tests:**
  - Assembler (JVM): `assemble_ordersDaysAndExercisesByOrder`; `assemble_keepsLastThreeSetsMostRecentFirst`; `assemble_skipsPlanExerciseWithMissingExercise` (nessun `!!`); `assemble_planWithoutDays_hasEmptyDays`.
  - `PlanRepositoryDetailTest`: `getActivePlanDetail_emitsNull_whenNoActivePlan`; `getActivePlanDetail_reEmits_whenExerciseAddedToDay`; `getActivePlanDetail_reEmits_whenSetLogged`.
  - `SessionRepositoryTest`: `endSession_persistsDuration`; `logSet_isObservableBySession`; `getLastSetForExercise_returnsMostRecent`.
  - `ExerciseRepositoryDetailTest`: `getExerciseDetail_includesPrimaryAndSecondaryMuscle`; `getExerciseDetail_unknownId_emitsNull`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PlanDetailAssemblerTest" --tests "*RepositoryDetailTest" --tests "*SessionRepositoryTest"`. Expected: FAIL (e oggi nemmeno compila).
- [ ] **Step 3: Implement.** Eliminare le due `SetLogSummary` duplicate e tenere quella nuova in `SetLogSummary.kt`; rimuovere i duplicati di `calculateE1RM` (il calcolo passa al Task 3).
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "fix: repository di lettura corretti e assemblaggio della scheda testabile"`

---

### Task 3: ProgressionEngine (calcoli puri)

**Files:**
- Create: `domain/service/ProgressionEngine.kt`
- Test: `domain/service/ProgressionEngineTest.kt`

**Interfaces:**
- Consumes: `SetLog` (campi `weight`, `reps`, `completedAt`, `exerciseId`), `DoubleProgressionSuggestion` (esistente in `domain/model/ProgressMetrics.kt`).
- Produces: `object ProgressionEngine { fun e1rm(weight: Double, reps: Int): Double; fun volumeLoad(sets: List<SetLog>): Double; fun prEvents(sets: List<SetLog>): List<SetLog>; fun doubleProgression(exerciseId: String, exerciseName: String, repsMin: Int, repsMax: Int, lastSessionSets: List<SetLog>, previousSessions: List<List<SetLog>>, increment: Double = 2.5): DoubleProgressionSuggestion? }`

- [ ] **Step 1: Write the failing tests:**
  - `e1rm_epley`: 60 kg × 8 = 76,0; 62,5 × 8 ≈ 79,1667; 100 × 8 ≈ 126,667.
  - `e1rm_singleRep_equalsWeight` (decisione di questo piano: con 1 ripetizione l'e1RM è il carico).
  - `e1rm_zeroOrNegativeInput_isZero`.
  - `volumeLoad_sumsWeightTimesReps` (3 serie 60×8, 60×8, 60×7 = 1380).
  - `prEvents_firstEverSet_isNotAPr`; `prEvents_strictlyHigherE1rm_isAPr`; `prEvents_equalE1rm_isNotAPr`; `prEvents_orderedByDate`.
  - `doubleProgression_allSetsAtTop_raisesWeight`: 60 × 10, 10, 10 con range 8-10 → peso suggerito 62,5, ripetizioni obiettivo 8.
  - `doubleProgression_notAtTop_keepsWeightAndTargetsOneMoreRep`: 60 × 10, 10, 9 → peso 60, obiettivo 10 (limitato a `repsMax`).
  - `doubleProgression_weeksAtTop_countsConsecutiveSessionsAtTop`.
  - `doubleProgression_noSets_isNull`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ProgressionEngineTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** e1RM = peso × (1 + ripetizioni / 30) (Epley, come da spec), tranne il caso a 1 ripetizione. "In cima" = tutte le serie di lavoro della sessione con `reps >= repsMax`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: ProgressionEngine con e1RM, PR e doppia progressione"`

---

### Task 4: ProgressRepository con dati reali

**Files:**
- Modify: `data/repository/ProgressRepository.kt`, `data/local/dao/SetLogDao.kt` (`suspend fun weeklySetsByMuscle(since: Long): List<MuscleSets>` con join su `exercises`; `data class MuscleSets(val muscleId: String, val sets: Int)`), `domain/model/ProgressMetrics.kt` (`VolumeMetrics`: sostituire con `muscleGroupId, muscleGroupName, weeklySets: Int, targetSets: Int, weeklyLoad: Double, weeklyData: List<WeeklyVolumePoint>`), `data/repository/ExerciseRepository.kt` (`getVolumeGaps` usa `weeklySetsByMuscle`)
- Test: `data/repository/ProgressRepositoryTest.kt`

**Interfaces:**
- Consumes: `ProgressionEngine`, `PlanRepository.getActivePlanDetail`.
- Produces: `getE1RMTrend(exerciseId: String, days: Int = 30): Flow<E1RMTrend?>`; `getVolumeMetrics(muscleGroupId: String): Flow<VolumeMetrics?>`; `getRecentPRs(limit: Int = 10): Flow<List<PR>>`; `getDoubleProgressionSuggestions(): Flow<List<DoubleProgressionSuggestion>>`. Il target di serie settimanali resta una costante (`DEFAULT_WEEKLY_SETS = 10`) fino alla Fase 2, che lo lega al livello dell'utente.

- [ ] **Step 1: Write the failing tests** (Robolectric):
  - `getE1RMTrend_noLogs_isNull`.
  - `getE1RMTrend_usesBestPerDay_andChangeOverWindow`: giorno 1 60×8 (76,0), giorno 8 62,5×8 (79,17), giorno 20 65×8 (82,33) → `currentE1RM` 82,33 e `change30Days` ≈ 6,33; log più vecchi di 30 giorni esclusi.
  - `getVolumeMetrics_countsOnlyThatMuscle_perWeek` (serie e carico per settimana, ultime 8 settimane).
  - `getRecentPRs_listsOnlyStrictImprovements_mostRecentFirst`; `getRecentPRs_isNewTrue_onlyWithinLast7Days`.
  - `getDoubleProgressionSuggestions_usesPlanRepRange`.
  - `weeklySetsByMuscle_groupsByPrimaryMuscle`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ProgressRepositoryTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** sostituendo le versioni finte; eliminare `calculateE1RM` privato (usa `ProgressionEngine.e1rm`). I log si leggono con le query esistenti `getByExerciseIdSince` e `getAllSince`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: ProgressRepository calcola trend, volume, PR e suggerimenti dai log"`

---

### Task 5: Sessione (ViewModel, timer di recupero, schermata)

**Files:**
- Modify: `ui/session/SessionViewModel.kt` (oggi vuoto), `ui/session/SessionScreen.kt` (togliere "Panca piana" fisso e il TODO), `data/repository/SessionRepository.kt`
- Create: `ui/session/SessionUiState.kt`, `domain/service/RestTimer.kt`
- Test: `ui/session/SessionViewModelTest.kt`, `domain/service/RestTimerTest.kt`

**Interfaces:**
- Consumes: `PlanRepository.getActivePlanDetail`, `SessionRepository`, `ProgressionEngine.e1rm`, `Clock`, `SavedStateHandle` con l'argomento `planDayId` (Task 6).
- Produces:
  - `object RestTimer { fun remainingSeconds(now: Instant, endsAt: Instant): Int }` (mai negativo)
  - `data class SessionUiState(val planDayLabel: String, val exerciseName: String, val muscleChips: List<String>, val lastTime: List<SetLogSummary>, val sets: List<SetRow>, val activeSetIndex: Int, val weightInput: String, val repsInput: String, val restEndsAt: Instant?, val e1rm: Double?, val e1rmDelta: Double?, val exerciseIndex: Int, val exerciseCount: Int, val isFinished: Boolean)` e `data class SetRow(val index: Int, val weight: Double?, val reps: Int?, val completed: Boolean)`
  - `class SessionViewModel` con `val uiState: StateFlow<SessionUiState>` e `fun onWeightChange(text: String)`, `onRepsChange(text: String)`, `onCompleteSet()`, `onSkipRest()`, `onAddSet()`, `onNextExercise()`, `onFinish()`.

- [ ] **Step 1: Write the failing tests** (con `Clock` fisso e repository fittizi):
  - `prefill_usesLastSessionWeightAndReps`; `prefill_fallsBackToPlanTargetWeight`; `prefill_noHistoryNoTarget_leavesWeightEmptyAndRepsAtRepsMin`.
  - `completeSet_persistsSetLog_andStartsRestFromPlanRestSec`.
  - `decimalComma_isAccepted` ("62,5" → 62,5).
  - `completeSet_rejectsZeroRepsAndNegativeWeight` e `completeSet_rejectsAbsurdWeight` (> 1000 kg: soglia di questo piano).
  - `backWithoutSets_createsNoSession` (la sessione si crea al primo `onCompleteSet`).
  - `finish_persistsDuration` (dalla prima serie all'ora di fine).
  - `finishAfterMidnight_keepsStartDate` (la `date` della sessione è quella dell'inizio).
  - `e1rm_updatesAfterEachSet_andDeltaComparesWithLastTime`.
  - `restTimer_isComputedFromTimestamps`: `remainingSeconds(now, endsAt)` con `endsAt − now = 72 s` → 72; dopo la scadenza → 0.
  - `onAddSet_appendsRow`; `nextExercise_movesIndex_andReloadsPrefill`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*SessionViewModelTest" --tests "*RestTimerTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Il timer non usa un servizio in primo piano: `restEndsAt` è un istante e la UI mostra `RestTimer.remainingSeconds` aggiornato ogni secondo; la schermata resta accesa durante la sessione (`FLAG_KEEP_SCREEN_ON`) e vibra/suona alla fine. La notifica a schermo spento è fuori scope (vedi sotto). Lo stato dell'input sta nel ViewModel (sopravvive alla rotazione).
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: sessione con registrazione serie, e1RM e timer di recupero"`

---

### Task 6: Navigazione con argomenti e barra inferiore

**Files:**
- Modify: `MainActivity.kt` (`AppNavHost`), `ui/navigation/Destination.kt`, `ui/components/BottomNavBar.kt`, e le schermate (rimuovere il parametro `currentDestination`/`onNavigate` ripetuto in favore di un callback comune)
- Test: `ui/navigation/DestinationTest.kt`; `app/src/androidTest/.../NavigationTest.kt`

**Interfaces:**
- Produces: `Destination.Session` con rotta `session/{planDayId}` e `fun sessionRoute(planDayId: String): String`; la barra inferiore deriva la voce selezionata da `navController.currentBackStackEntryAsState()`.

- [ ] **Step 1: Write the failing tests:**
  - `sessionRoute_embedsPlanDayId` (e `planDayId` con caratteri speciali codificato).
  - `bottomBarSelection_followsBackStack`: dopo `navigate("plans")` e `popBackStack()`, la voce selezionata torna "Oggi" (androidTest con `TestNavHostController`).
  - `homeCta_navigatesToSessionWithPlanDayId` (androidTest).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*DestinationTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Argomento `planDayId` letto da `SavedStateHandle` nel `SessionViewModel`. Rimuovere `remember { mutableStateOf(Destination.Home) }`. La rotta `import-review` si sistema nella Fase 2.
- [ ] **Step 4: Run** il comando dello Step 2 e i test strumentati. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "fix: navigazione con planDayId e barra inferiore guidata dal back stack"`

---

### Task 7: Home con dati reali

**Files:**
- Modify: `ui/home/HomeViewModel.kt`, `ui/home/HomeScreen.kt` (togliere il record fisso e il `getTodaysWorkout` nel ViewModel)
- Create: `domain/service/TodayResolver.kt`
- Test: `domain/service/TodayResolverTest.kt`, `ui/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `PlanRepository.getActivePlanDetail`, `ProgressRepository.getRecentPRs(limit = 1)`, `WorkoutSessionDao.getByDateRange`.
- Produces: `sealed interface TodayState { data class Workout(val day: PlanDayWithExercises) : TodayState; data class RestDay(val next: PlanDayWithExercises?, val daysUntilNext: Int?) : TodayState; data object NoPlan : TodayState }`; `object TodayResolver { fun resolve(plan: PlanDetail?, today: LocalDate): TodayState }`; `HomeUiState(today: TodayState, weekStrip: List<WeekDayStatus>, lastPr: PR?)`.

- [ ] **Step 1: Write the failing tests:**
  - `resolve_noPlan`; `resolve_matchesWeekday` (`DayOfWeek.value` = `PlanDay.weekday`).
  - `resolve_restDay_returnsNextWorkoutAndDaysUntil`: piano su lunedì, mercoledì, venerdì; domenica → prossimo lunedì tra 1 giorno.
  - `resolve_dayWithoutWeekday_isNeverMatched`.
  - `resolve_planWithOnlyUnscheduledDays_isRestDayWithNoNext`.
  - `weekStrip_marksTrainedDaysFromSessions` e `weekStrip_marksTodayAndScheduledDays`.
  - `lastPr_comesFromRepository_notHardcoded`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*TodayResolverTest" --tests "*HomeViewModelTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** il ViewModel con `uiState: StateFlow<HomeUiState>` (`combine` di scheda, sessioni della settimana e ultimo PR) e le tre varianti nella schermata (giorno con allenamento, riposo con prossimo allenamento, nessuna scheda con invito a crearne una). "Sposta a oggi" per un allenamento saltato è fuori scope.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: Home con allenamento del giorno e ultimo record reali"`

---

### Task 8: Schede manuali (repository ed editor)

**Files:**
- Modify: `data/repository/PlanRepository.kt`, `ui/plans/PlansViewModel.kt` (oggi vuoto), `ui/plans/PlansScreen.kt` (togliere il segnaposto "Archived plans"), `data/local/dao/PlanDao.kt` (`suspend fun getActiveOnce(): Plan?`), `MainActivity.kt` (rotta `plans/new`)
- Create: `ui/plans/PlanEditorScreen.kt`, `ui/plans/PlanEditorViewModel.kt`, `domain/model/ManualPlanDraft.kt`
- Test: `data/repository/PlanRepositoryManualTest.kt`, `ui/plans/PlanEditorViewModelTest.kt`

**Interfaces:**
- Produces:
  - `data class ManualPlanDraft(val name: String, val level: Int, val days: List<ManualDayDraft>)`, `data class ManualDayDraft(val weekday: Int?, val label: String, val items: List<ManualItemDraft>)`, `data class ManualItemDraft(val exerciseId: String, val sets: Int, val repsMin: Int, val repsMax: Int, val restSec: Int)`
  - `PlanRepository.createManualPlan(draft: ManualPlanDraft, activate: Boolean): String` (restituisce il `planId`)
  - `PlanRepository.activate(planId: String)`: transazione, la scheda attiva diventa `archived`, la scelta diventa `active` con `startDate` = inizio del giorno corrente. (La Fase 3 `activateDraft` deve delegare a questo metodo.)
  - `PlanRepository.addExercise(planDayId: String, exerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int)`, `removeExercise(planExerciseId: String)`, `updatePrescription(planExerciseId: String, sets: Int, repsMin: Int, repsMax: Int, restSec: Int)`, `deletePlan(planId: String)`
  - `object PlanDraftValidator { fun validate(draft: ManualPlanDraft): List<PlanDraftError> }`

- [ ] **Step 1: Write the failing tests:**
  - Repository: `createManualPlan_persistsDaysAndExercisesInOrder`; `createManualPlan_activateTrue_archivesPreviousActive`; `activate_leavesExactlyOneActive`; `activate_setsStartDateToStartOfToday`; `addExercise_appendsAtEndOfDay`; `removeExercise_keepsOtherOrderContiguous`; `deletePlan_cascadesDaysAndExercises`; `deletePlan_activePlan_isRejected`.
  - Validator: `blankName`; `noDays`; `dayWithoutExercises`; `repsMinGreaterThanRepsMax`; `setsLessThanOne`; `duplicateWeekday` (`PlanDayDao.getByWeekday` restituisce un solo giorno, quindi due giorni sullo stesso weekday non sono ammessi); `valid_draft_hasNoErrors`; giorni senza weekday ammessi.
  - ViewModel: `addDay_thenPickExercise_updatesDraft`; `save_withErrors_doesNotPersist_andExposesErrors`; `save_twiceQuickly_createsSinglePlan`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PlanRepositoryManualTest" --tests "*PlanEditorViewModelTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** repository, validatore e ViewModel; la schermata Schede mostra scheda attiva e archivio con "Attiva" per quelle archiviate; l'editor sceglie gli esercizi con la ricerca del catalogo e i filtri già presenti in Scopri (riusare `ExerciseRepository.getFilteredExercises`). Una sola azione primaria per schermata ("Nuova scheda" in Schede, "Salva" nell'editor).
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: schede manuali con editor, attivazione e archivio"`

---

### Task 9: Progressi (ViewModel e grafici)

**Files:**
- Modify: `ui/progress/ProgressViewModel.kt`, `ui/progress/ProgressScreen.kt` (sostituire i tre segnaposto: selettore esercizio, grafico e mini-grafico)
- Create: `ui/progress/ProgressUiState.kt`, `ui/progress/ChartScale.kt`, `ui/progress/LineChart.kt`
- Test: `ui/progress/ChartScaleTest.kt`, `ui/progress/ProgressViewModelTest.kt`

**Interfaces:**
- Consumes: `ProgressRepository.*`, `ExerciseRepository.getAllExercises`.
- Produces: `object ChartScale { fun fit(values: List<Double>, width: Float, height: Float): List<Offset> }`; `@Composable fun LineChart(values: List<Double>, modifier: Modifier = Modifier)` (disegnato con `Canvas`, nessuna libreria di grafici); `@HiltViewModel class ProgressViewModel` con `uiState: StateFlow<ProgressUiState>` e `fun onExerciseSelected(exerciseId: String)`; la funzione `completionPercent` esistente resta e il suo test continua a passare.

- [ ] **Step 1: Write the failing tests:**
  - `fit_mapsMinToBottomAndMaxToTop`; `fit_singlePoint_isCentered`; `fit_flatSeries_doesNotDivideByZero`; `fit_emptySeries_returnsEmpty`; `fit_xSpacingIsEven`.
  - `selectExercise_updatesTrend`; `noLogs_exposesEmptyState`; `exerciseList_containsOnlyExercisesWithLogs`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ChartScaleTest" --tests "*ProgressViewModelTest" --tests "*ProgressCompletionTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Il grafico e1RM usa `extras.progress` per la linea e testo accanto ai valori (non solo colore); volume settimanale per gruppo con barre e testo; elenco PR e suggerimenti di doppia progressione; stato vuoto con invito a registrare un allenamento.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: schermata Progressi con grafici e metriche reali"`

---

### Task 10: Verifica della fase

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Run** `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`. Expected: `BUILD SUCCESSFUL`, nessun test rosso, nessuna riga `e:` nel log (e `grep -rl NonExistentClass app/build/tmp/kapt3/stubs` vuoto se resta kapt).
- [ ] **Step 2: Verifica manuale su dispositivo** (disinstallare l'app prima, per partire senza dati): all'avvio Scopri e il selettore esercizi mostrano il catalogo; creare una scheda manuale con due giorni (oggi incluso) → la Home mostra l'allenamento di oggi; "Inizia allenamento" apre la sessione di quel giorno; registrare 3 serie (con "62,5") → il timer parte e riprende correttamente dopo aver bloccato e sbloccato lo schermo; ruotare lo schermo senza perdere i valori; uscire senza serie → nessuna sessione vuota; terminare → Progressi mostra e1RM, volume e il primo record; un secondo allenamento con un carico maggiore produce un PR.
- [ ] **Step 3: README.** Correggere "Mifflin-St Jeur" in "Mifflin-St Jeor" e la riga sul tema (`PlateauTheme { ... }` senza `MaterialTheme` annidato); spuntare la Fase 1 solo dopo lo Step 2.
- [ ] **Step 4: Commit** `git commit -m "docs: Fase 1 verificata su dispositivo"`

---

## Fuori scope (YAGNI)

- Notifica di fine recupero a schermo spento e servizio in primo piano per il timer.
- "Sposta a oggi" per allenamenti saltati.
- Modifica di una scheda attiva oltre aggiunta, rimozione e prescrizione degli esercizi (riordino a trascinamento, copia di una scheda).
- Importazione dello storico dei log da altre app.
