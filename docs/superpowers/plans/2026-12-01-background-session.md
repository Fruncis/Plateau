# Seduta in background — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** La seduta in corso sopravvive all'uscita dalla Sessione, all'app in sottofondo, allo schermo spento e alla chiusura del processo; notifica fissa con recupero e vibrazione puntuale a fine recupero.

**Architecture:** La logica oggi in `SessionViewModel` passa in un `@Singleton SessionEngine` che espone lo stato e lo salva a ogni modifica in `ActiveSessionStore` (DataStore, JSON). Il ViewModel diventa un adattatore sottile. Un servizio in primo piano `health` mostra la notifica e fa vibrare a fine recupero; senza il permesso "Attività fisica" un ripiego con notifica postata dall'app e `AlarmManager`. Una barra "Allenamento in corso" sopra la tab bar riporta alla Sessione.

**Tech Stack:** Kotlin, Compose, Hilt, Room, DataStore Preferences, kotlinx.serialization, foreground service, AlarmManager, JUnit + Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-01-background-session-design.md`

## Global Constraints

- minSdk 28, targetSdk 37.
- Manifest: rimuovere `tools:node="remove"` da `FOREGROUND_SERVICE`; aggiungere `FOREGROUND_SERVICE_HEALTH`, `ACTIVITY_RECOGNITION`, `VIBRATE`, `SCHEDULE_EXACT_ALARM` (usato solo se concesso). Servizio con `android:foregroundServiceType="health"`.
- Canali: `active_workout` "Allenamento in corso" (`IMPORTANCE_LOW`, senza suono); `rest_over` "Fine recupero" (`IMPORTANCE_HIGH`, vibrazione).
- Seduta senza serie all'uscita → scartata. Senza attività da più di 6 ore → terminata con durata fino all'ultima serie.
- "Attività fisica" chiesta solo su Android 14+ (API ≥ 34); mai bloccante.
- Esercizi del giorno congelati all'apertura.
- Testi esatti: notifica fissa titolo `"{giorno} · Esercizio {i} di {n}"`, testo `"{esercizio} · serie {s} di {t}"`; fine recupero `"Recupero finito"` / `"Serie {s} di {esercizio}"`; conferma `"Ti mancano {N} serie su {M} esercizi. Terminare l'allenamento?"` con `"Continua"` / `"Termina"`; altra seduta aperta `"Hai un allenamento aperto ({giorno}). Terminarlo e iniziare {nuovo}?"` con `"Torna a {giorno}"` / `"Termina e inizia"`.
- UI: `DESIGN.md`, token del tema, preview chiaro/scuro, un solo `PlateauButton` per schermata. Barra e dialoghi: prima/dopo approvato **prima** di implementarli (Task 6).
- Commit con `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Processo chiuso durante il recupero e ripristinato dopo la fine:** la Sessione riapre sullo stesso esercizio, il recupero è finito (nessun conto alla rovescia negativo) → test `restore_afterRestEnded_hasNoRest` (Task 2).
2. **Scheda modificata o archiviata a seduta aperta:** la seduta continua con la lista congelata e "Termina" salva normalmente → test `frozenDay_ignoresPlanEdits` e `finish_afterPlanArchived_stillPersists` (Task 2).
3. **Doppio tocco su "Completa serie":** una sola serie salvata (mutex già presente, va mantenuto nell'engine) → test `completeSet_twiceQuickly_logsOnce` (Task 2).
4. **App riaperta 7 ore dopo l'ultima serie:** seduta chiusa da sola con la durata fino all'ultima serie, nessuna barra → test `staleSession_isClosedOnRestore` (Task 2).
5. **Notifiche negate:** il servizio parte, vibra a fine recupero senza notificare → test `vibratesDirectly_whenNotificationsBlocked` (Task 4).

---

### Task 1: Stato persistito della seduta

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/model/ActiveSession.kt`
- Create: `app/src/main/java/com/plateau/app/data/repository/ActiveSessionStore.kt`
- Test: `app/src/test/java/com/plateau/app/data/repository/ActiveSessionStoreTest.kt`

**Interfaces:**
- Produces:
  - `@Serializable data class ActiveSession(val planDayId: String, val dayLabel: String, val items: List<PlanExerciseWithDetails>, val exerciseIndex: Int, val sets: List<SetRowSnapshot>, val weightInput: String, val repsInput: String, val sessionId: String?, val firstSetAtMs: Long?, val lastSetAtMs: Long?, val restEndsAtMs: Long?)`
  - `@Serializable data class SetRowSnapshot(val index: Int, val weight: Double?, val reps: Int?, val completed: Boolean)`
  - `@Singleton class ActiveSessionStore @Inject constructor(dataStore: DataStore<Preferences>) { suspend fun load(): ActiveSession?; suspend fun save(s: ActiveSession); suspend fun clear() }` — chiave `active_session_json`; JSON non leggibile → `null` e chiave cancellata.

- [ ] **Step 1: Write the failing tests** — `saveThenLoad_roundTrips` (con 2 `PlanExerciseWithDetails` da `Fx`, `restEndsAtMs` valorizzato); `clear_removesSession`; `corruptJson_loadsNull` (scrivere direttamente la chiave con `"{"` e aspettarsi `null`).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ActiveSessionStoreTest"` → FAIL (classi assenti).
- [ ] **Step 3: Implement** modello e store come da Interfaces (`Json { ignoreUnknownKeys = true }`).
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(sessione): stato della seduta salvato sul telefono`.

---

### Task 2: `SessionEngine` — la seduta fuori dalla schermata

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/usecase/SessionEngine.kt`
- Modify: `app/src/main/java/com/plateau/app/ui/session/SessionViewModel.kt` (diventa adattatore)
- Modify: `app/src/main/java/com/plateau/app/PlateauApplication.kt` (`engine.restore()` in `onCreate`)
- Test: `app/src/test/java/com/plateau/app/domain/usecase/SessionEngineTest.kt`; `app/src/test/java/com/plateau/app/ui/session/SessionViewModelTest.kt` (resta verde)

**Interfaces:**
- Consumes: `ActiveSessionStore` (Task 1); `PlanRepository.getActivePlanDetail()`, `SessionRepository.startSession/logSet/endSession/getLastSessionSets`, `ExerciseRepository.getMuscleGroupName`, `Clock`.
- Produces:
  - `sealed interface OpenResult { data object Opened; data class OtherOpen(val openDayLabel: String, val newDayLabel: String); data object NotFound }`
  - `@Singleton class SessionEngine @Inject constructor(store, planRepository, sessionRepository, exerciseRepository, clock)` con:
    `val state: StateFlow<SessionUiState?>` (null = nessuna seduta aperta), `val active: StateFlow<ActiveSession?>`,
    `suspend fun open(planDayId: String): OpenResult` (stesso giorno aperto → `Opened` senza ricaricare; altro giorno aperto → `OtherOpen`; giorno inesistente/vuoto → `NotFound`),
    `suspend fun finishAndOpen(planDayId: String): OpenResult`,
    `fun onWeightChange(String)`, `fun onRepsChange(String)`, `suspend fun completeSet()`, `fun skipRest()`, `fun addSet()`, `suspend fun nextExercise()`,
    `suspend fun leave()` (zero serie completate in tutta la seduta → scarta e `store.clear()`; altrimenti resta aperta),
    `suspend fun finish()`, `suspend fun restore()`, `fun missingSets(): Pair<Int, Int>` (serie mancanti, esercizi coinvolti),
    `companion object { const val STALE_AFTER_MS = 6L * 3600_000 }`.
  - Il ViewModel espone `uiState: StateFlow<SessionUiState>` mappando `null` → `SessionUiState(isFinished = true)`.

Note: la logica di `loadExercise`, `prefill`, validazione input, e1RM e `endSession` si sposta così com'è dall'attuale `SessionViewModel` (righe 65–191). Ogni modifica di stato chiama `store.save(...)`. In `restore()`: `restEndsAtMs` nel passato → `null`; `now - (lastSetAtMs ?: firstSetAtMs) > STALE_AFTER_MS` → `endSession(sessionId, durata fino a lastSetAtMs)` e `clear()`.

- [ ] **Step 1: Write the failing tests** (stessa fixture di `SessionViewModelTest`)
  - `open_thenNewEngineRestore_keepsExerciseAndInputs`: `open("d1")`, `completeSet()`, `nextExercise()`; nuovo `SessionEngine` con lo stesso store → `restore()` → `state.value!!.exerciseIndex == 1`.
  - `leave_withoutSets_discards`: `open`, `leave()` → `state.value == null`, `store.load() == null`, nessuna `WorkoutSession`.
  - `leave_afterASet_staysOpen`.
  - `open_otherDay_returnsOtherOpen`: aperto "d1" con una serie, `open("d2")` → `OtherOpen("Push", "Pull")`.
  - `open_sameDay_resumes`: dopo una serie, `open("d1")` → `Opened` e `sets[0].completed`.
  - `frozenDay_ignoresPlanEdits`: dopo `open`, togliere `x2` dal DB → `state.value!!.exerciseCount == 2`.
  - `finish_afterPlanArchived_stillPersists`: una serie, archiviare la scheda, `finish()` → una `WorkoutSession` con durata.
  - `completeSet_twiceQuickly_logsOnce`: due `launch { completeSet() }` → 1 `SetLog`.
  - `restore_afterRestEnded_hasNoRest`: serie completata, `clock.advanceSeconds(500)`, nuovo engine `restore()` → `restEndsAt == null`.
  - `staleSession_isClosedOnRestore`: serie alle 10:00, nuovo engine con orologio alle 17:01 → `state.value == null`, durata salvata = tempo tra prima e ultima serie.
  - `missingSets_countsRemaining`: 3 + 2 serie, una completata → `4 to 2`.
- [ ] **Step 2: Run** `--tests "*SessionEngineTest"` → FAIL.
- [ ] **Step 3: Implement** `SessionEngine`; riscrivere `SessionViewModel` come adattatore (`init { viewModelScope.launch { engine.open(planDayId) } }`, azioni inoltrate); aggiornare il costruttore nei test di `SessionViewModelTest` per passare un engine reale; `PlateauApplication.onCreate` lancia `engine.restore()` in `applicationScope`.
- [ ] **Step 4: Run** `--tests "*SessionEngineTest" --tests "*SessionViewModelTest"` → PASS; poi l'intera suite → PASS.
- [ ] **Step 5: Commit** `feat(sessione): la seduta continua fuori dalla schermata e si ripristina`.

---

### Task 3: Testi delle notifiche e scelta della modalità

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/service/WorkoutNotificationTexts.kt`
- Test: `app/src/test/java/com/plateau/app/domain/service/WorkoutNotificationTextsTest.kt`

**Interfaces:**
- Consumes: `ActiveSession` (Task 1).
- Produces:
  - `data class OngoingText(val title: String, val body: String)`; `object WorkoutNotificationTexts { fun ongoing(s: ActiveSession): OngoingText; fun restOver(s: ActiveSession): OngoingText }`
  - `enum class WorkoutMode { SERVICE, FALLBACK }`; `fun workoutMode(sdk: Int, activityRecognitionGranted: Boolean): WorkoutMode` = `SERVICE` se `sdk < 34 || granted`, altrimenti `FALLBACK`.

- [ ] **Step 1: Write the failing tests** — `ongoing_text`: giorno "Push A", esercizio 2 di 5 "Panca piana", serie attiva 3 di 4 → title `"Push A · Esercizio 2 di 5"`, body `"Panca piana · serie 3 di 4"`; `restOver_text` → `"Recupero finito"` / `"Serie 3 di Panca piana"`; `mode_matrix`: (33,false)→SERVICE, (34,false)→FALLBACK, (34,true)→SERVICE.
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement.** **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(sessione): testi della notifica e modalità`.

---

### Task 4: Servizio in primo piano e ripiego

**Files:**
- Create: `app/src/main/java/com/plateau/app/notification/WorkoutSessionService.kt`
- Create: `app/src/main/java/com/plateau/app/notification/RestAlarmReceiver.kt` (ripiego)
- Create: `app/src/main/java/com/plateau/app/notification/WorkoutSessionController.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/com/plateau/app/notification/WorkoutSessionServiceTest.kt`

**Interfaces:**
- Consumes: `SessionEngine.active`, `SessionEngine.skipRest()` (Task 2); `WorkoutNotificationTexts`, `workoutMode` (Task 3).
- Produces: `@Singleton class WorkoutSessionController @Inject constructor(@ApplicationContext context, engine: SessionEngine) { fun start(scope: CoroutineScope): Job }` — osserva `engine.active`: non null → avvia/aggiorna (`SERVICE`: `startForegroundService`; `FALLBACK`: notifica `setOngoing(true)` + allarme di fine recupero con `setExactAndAllowWhileIdle` se `canScheduleExactAlarms()`, altrimenti `setAndAllowWhileIdle`); null → ferma servizio, cancella notifiche e allarmi. Avviato da `PlateauApplication.onCreate`.
- `WorkoutSessionService` (`@AndroidEntryPoint`): `startForeground(ID_ONGOING, ..., FOREGROUND_SERVICE_TYPE_HEALTH)`; durante il recupero `PARTIAL_WAKE_LOCK` con timeout = recupero + 10 s e una coroutine che a `restEndsAt` posta `rest_over` (o, senza `POST_NOTIFICATIONS`, vibra con `VibratorManager`/`Vibrator` `VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1)`); azione "Salta recupero" → `engine.skipRest()`; timer di 6 h dall'ultima serie → `engine.finish()`. Costanti `ID_ONGOING = 2001`, `ID_REST_OVER = 2002`, extra `RotationNotifier.EXTRA_OPEN = "session"` (`OPEN_SESSION`).

- [ ] **Step 1: Write the failing tests** (Robolectric `ServiceController`)
  - `start_postsOngoingNotification`: stato attivo → notifica `ID_ONGOING` sul canale `active_workout` con il titolo di Task 3.
  - `restEnd_postsRestOver`: `restEndsAtMs = now + 1000`, avanzare il looper/tempo → notifica `ID_REST_OVER`.
  - `vibratesDirectly_whenNotificationsBlocked`: `shadowOf(NotificationManager).setNotificationsEnabled(false)` → nessuna `ID_REST_OVER`, `ShadowVibrator` ha vibrato.
  - `stop_whenSessionCleared_removesNotifications`.
- [ ] **Step 2: Run** `--tests "*WorkoutSessionServiceTest"` → FAIL.
- [ ] **Step 3: Implement** servizio, receiver, controller e manifest (`<service android:name=".notification.WorkoutSessionService" android:exported="false" android:foregroundServiceType="health"/>`, `<receiver android:name=".notification.RestAlarmReceiver" android:exported="false"/>`).
- [ ] **Step 4: Run** → PASS; `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `feat(sessione): notifica fissa e vibrazione a fine recupero anche a schermo spento`.

---

### Task 5: Permesso e apertura dalla notifica

**Files:**
- Modify: `app/src/main/java/com/plateau/app/ui/session/SessionScreen.kt`, `app/src/main/java/com/plateau/app/MainActivity.kt`

**Interfaces:**
- Consumes: `OPEN_SESSION` (Task 4), `SessionEngine.active` (Task 2).
- Produces: `MainActivity` gestisce `EXTRA_OPEN == "session"` come `openHome` (stato `openSession`): con una seduta aperta naviga a `Destination.sessionRoute(active.planDayId)`.

- [ ] **Step 1:** In `SessionScreen`, alla prima composizione con API ≥ 34 e `ACTIVITY_RECOGNITION` non concesso, lanciare la richiesta (`rememberLauncherForActivityResult(RequestPermission())`) una sola volta per installazione (flag `activity_permission_asked` in `ReminderSettingsRepository`-stile DataStore: aggiungere `val activityAsked: Flow<Boolean>` e `markActivityAsked()` a un nuovo `SessionPermissionStore` nello stesso file del controller). La seduta parte comunque.
- [ ] **Step 2:** `MainActivity`: `openSession` come `openHome`; `LaunchedEffect(openSession, hasProfile)` naviga alla rotta della seduta aperta.
- [ ] **Step 3: Verify on emulator** (avviare `Medium_Phone_API_37.0` se spento): iniziare Push A, concedere "Attività fisica", completare una serie, bloccare lo schermo (`adb shell input keyevent KEYCODE_POWER`) → a fine recupero `dumpsys notification` mostra `rest_over`; sbloccare, toccare la notifica → Sessione allo stesso esercizio. Ripetere con permesso negato (`pm revoke ... ACTIVITY_RECOGNITION`): notifica fissa presente, `dumpsys alarm` mostra l'allarme del recupero.
- [ ] **Step 4: Run** suite completa → PASS.
- [ ] **Step 5: Commit** `feat(sessione): permesso attività fisica e ritorno alla seduta dalla notifica`.

---

### Task 6: STOP — prima/dopo di barra e dialoghi

- [ ] **Step 1:** Mockup (preview Compose temporanei, chiaro e scuro): barra "Allenamento in corso" sopra la tab bar in Home (orb del muscolo, "Push A · 2 di 5", recupero "1:12" in `NumberSmall` o "In corso"); dialogo di conferma "Termina" con serie mancanti; dialogo "Hai un allenamento aperto". Prima = schermate attuali.
- [ ] **Step 2:** Mostrare all'utente e **attendere il sì**. Rimuovere i preview temporanei.

### Task 7: Barra e dialoghi (dopo l'approvazione)

**Files:**
- Create: `app/src/main/java/com/plateau/app/ui/components/ActiveWorkoutBar.kt`
- Modify: `MainActivity.kt` (barra sopra `TabBarScrim` quando `engine.active != null` e la rotta non è la Sessione), `ui/session/SessionScreen.kt` (conferma dal menu se `missingSets().first > 0`; indietro → `leave()` e uscita), `ui/home/HomeScreen.kt`/`HomeViewModel.kt` ("Inizia allenamento" → `open`; `OtherOpen` → dialogo)
- Test: `app/src/test/java/com/plateau/app/ui/session/SessionViewModelTest.kt` (aggiungere `back_leavesSessionOpen`), `app/src/test/java/com/plateau/app/ui/home/HomeViewModelTest.kt` (aggiungere `start_otherDayOpen_asksConfirmation`)

**Interfaces:**
- Consumes: `SessionEngine` (Task 2).
- Produces: `@Composable fun ActiveWorkoutBar(dayLabel: String, exercise: Int, total: Int, muscleId: String, restEndsAt: Instant?, onClick: () -> Unit, modifier: Modifier = Modifier)` con preview chiaro/scuro; in `HomeViewModel`: `fun startOrAsk(planDayId: String, onOpened: () -> Unit)`, `val askOtherOpen: StateFlow<OpenResult.OtherOpen?>`, `fun confirmFinishAndOpen(onOpened: () -> Unit)`, `fun dismissOtherOpen()`. `onOpened` naviga alla Sessione (`Destination.sessionRoute`).

- [ ] **Step 1: Write the failing tests** — `back_leavesSessionOpen` (una serie, `onBack()` → `engine.active.value != null`); `start_otherDayOpen_asksConfirmation` (seduta aperta su d1, `startOrAsk("d2")` → `askOtherOpen.value == OtherOpen("Push", "Pull")`).
- [ ] **Step 2: Run** → FAIL. **Step 3: Implement** esattamente come il mockup approvato; aggiornare `DESIGN.md` (componente `ActiveWorkoutBar`, Sessione in sottofondo). **Step 4: Run** suite → PASS; verifica su emulatore della barra e dei due dialoghi.
- [ ] **Step 5: Commit** `feat(sessione): barra Allenamento in corso e conferme`.
