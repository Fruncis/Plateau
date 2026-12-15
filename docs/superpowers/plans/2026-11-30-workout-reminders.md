# Promemoria dei giorni di allenamento — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Nei giorni di allenamento della scheda attiva, una notifica al mattino ("Oggi tocca …") e un richiamo serale solo se oggi non c'è ancora una seduta.

**Architecture:** Logica pura `ReminderPlanner` (dominio) decide se notificare ora e quando svegliarsi la prossima volta. Un unico `OneTimeWorkRequest` WorkManager ("workout-reminder", REPLACE) viene riprogrammato da `ReminderScheduler` dopo ogni esecuzione e quando cambiano preferenze o scheda attiva (osservati da `ReminderSync` nell'Application). La Home chiede il permesso una volta.

**Tech Stack:** Kotlin, Compose, Hilt, WorkManager (`HiltWorker`), DataStore Preferences, JUnit + Robolectric + work-testing.

**Spec:** `docs/superpowers/specs/2026-11-30-workout-reminders-design.md`

## Global Constraints

- Default: `reminder_enabled` true, mattino 480 min (08:00), `reminder_evening_enabled` true, sera 1080 min (18:00).
- Il serale vale solo se `eveningMinute > morningMinute`.
- Un avviso in ritardo di oltre 120 minuti rispetto al suo orario non notifica.
- Una seduta iniziata oggi (`WorkoutSession.date` nel giorno locale) annulla mattutino e serale di oggi.
- Canale `workout_reminder`, nome "Promemoria allenamento", `IMPORTANCE_DEFAULT`; un solo notification ID per entrambi i tipi; icona `R.drawable.ic_launcher_monochrome`.
- Testi esatti — mattino: titolo `Oggi tocca {label}`, testo `{N} esercizi · ≈ {M} min · tocca per iniziare`; sera: titolo `Non hai ancora fatto {label}`, testo `Hai ancora tempo: ≈ {M} min`.
- Nessun permesso nuovo oltre `POST_NOTIFICATIONS`. Niente AlarmManager.
- UI: `DESIGN.md`, `design/tokens.json`, solo token del tema; preview chiaro e scuro; nessun nuovo `PlateauButton`. La card del Profilo si implementa **solo dopo** l'approvazione del prima/dopo (Task 7).
- Ogni commit termina con `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Scheda cambiata tra programmazione ed esecuzione** (giorno tolto, scheda archiviata): il worker non deve notificare un giorno che non c'è più → test `decide_dueDayNoLongerWorkout_doesNotNotify` (Task 2).
2. **Telefono spento / Doze lungo**: avviso eseguito alle 14 per le 8 → niente notifica, si passa al serale → test `decide_lateMoreThan2h_skipsAndSchedulesNext` (Task 2).
3. **Cambio ora legale**: il ritardo del lavoro va calcolato in `ZoneId` locale, non sommando 24 h → test `delayMillis_acrossDstChange` (Task 4).
4. **Giorno senza esercizi o con un solo esercizio**: niente "0 esercizi · ≈ 0 min", singolare "1 esercizio" → test `morning_noExercises` e `morning_singleExercise` (Task 3).
5. **Lavoro eseguito due volte per lo stesso avviso** (retry, riavvio): niente doppione → test `worker_sameKeyTwice_notifiesOnce` (Task 4).

---

### Task 1: Preferenze dei promemoria

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/model/ReminderSettings.kt`
- Create: `app/src/main/java/com/plateau/app/data/repository/ReminderSettingsRepository.kt`
- Test: `app/src/test/java/com/plateau/app/data/repository/ReminderSettingsRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `data class ReminderSettings(val enabled: Boolean = true, val morningMinute: Int = 480, val eveningEnabled: Boolean = true, val eveningMinute: Int = 1080)`
  - `@Singleton class ReminderSettingsRepository @Inject constructor(dataStore: DataStore<Preferences>)` con
    `val settings: Flow<ReminderSettings>`, `suspend fun get(): ReminderSettings`,
    `suspend fun setEnabled(Boolean)`, `suspend fun setMorningMinute(Int)`, `suspend fun setEveningEnabled(Boolean)`, `suspend fun setEveningMinute(Int)`,
    `suspend fun lastSentKey(): String?`, `suspend fun markSent(key: String)`,
    `val permissionAsked: Flow<Boolean>`, `suspend fun markPermissionAsked()`.
  - Chiavi: `reminder_enabled`, `reminder_morning_min`, `reminder_evening_enabled`, `reminder_evening_min`, `reminder_last_sent`, `notification_permission_asked`.

- [ ] **Step 1: Write the failing tests** (stile di `RotationSettingsRepository`, DataStore da `testDataStore()` in `TestSupport.kt`)
  - `defaults_whenEmpty`: `get() == ReminderSettings(true, 480, true, 1080)`; `lastSentKey() == null`; `permissionAsked.first() == false`.
  - `setters_persist`: dopo `setMorningMinute(420)`, `setEveningMinute(1200)`, `setEveningEnabled(false)`, `setEnabled(false)` → `get() == ReminderSettings(false, 420, false, 1200)`.
  - `markSent_andPermissionAsked_persist`: `markSent("2026-11-30:MORNING")` → `lastSentKey() == "2026-11-30:MORNING"`; `markPermissionAsked()` → `permissionAsked.first() == true`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ReminderSettingsRepositoryTest"` → FAIL (classi assenti).
- [ ] **Step 3: Implement** `ReminderSettings` e `ReminderSettingsRepository` come da Interfaces.
- [ ] **Step 4: Run** lo stesso comando → PASS.
- [ ] **Step 5: Commit** `feat(promemoria): preferenze in DataStore`.

---

### Task 2: Logica dei promemoria (pura)

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/service/ReminderPlanner.kt`
- Test: `app/src/test/java/com/plateau/app/domain/service/ReminderPlannerTest.kt`

**Interfaces:**
- Consumes: `ReminderSettings` (Task 1), `TodayResolver.resolve(plan, date)`, `PlanDetail`.
- Produces:
  - `enum class ReminderKind { MORNING, EVENING }`
  - `data class ScheduledReminder(val kind: ReminderKind, val at: LocalDateTime) { val key: String get() = "${at.toLocalDate()}:$kind" }`
  - `data class ReminderDecision(val notify: ScheduledReminder?, val next: ScheduledReminder?)`
  - `object ReminderPlanner { const val MAX_LATENESS_MIN = 120L; fun nextAfter(now: LocalDateTime, settings: ReminderSettings, plan: PlanDetail?, sessionToday: Boolean): ScheduledReminder?; fun decide(now: LocalDateTime, due: ScheduledReminder?, settings: ReminderSettings, plan: PlanDetail?, sessionToday: Boolean, lastSentKey: String?): ReminderDecision }`

Regole di `nextAfter`: `null` se `!settings.enabled`. Per `offset` in 0..7: data = `now.toLocalDate() + offset`; salta se non è `TodayState.Workout`; salta il giorno 0 se `sessionToday`; candidati MORNING a `morningMinute` e, se `eveningEnabled && eveningMinute > morningMinute`, EVENING a `eveningMinute`; restituisce il primo con `at > now`. `null` se nessuno.
Regole di `decide`: `notify = due` se tutte vere — `settings.enabled`; per EVENING anche `eveningEnabled`; `due.at.toLocalDate()` è giorno `Workout`; `!sessionToday`; `Duration.between(due.at, now) <= 120 min`; `due.key != lastSentKey`. Altrimenti `notify = null`. `next = nextAfter(now, …)` sempre.

- [ ] **Step 1: Write the failing tests** (fixture come `TodayResolverTest`: `plan(vararg weekdays)`; lunedì 2026-11-30 = weekday 1)
  - `nextAfter_disabled_isNull`
  - `nextAfter_restDay_jumpsToNextWorkoutMorning`: piano [3], now lun 07:00 → `MORNING` mer 08:00.
  - `nextAfter_afterMorning_isEveningSameDay`: piano [1], now lun 08:30 → `EVENING` lun 18:00.
  - `nextAfter_sessionToday_skipsToNextWorkoutDay`: piano [1,3], now lun 08:30, `sessionToday=true` → `MORNING` mer 08:00.
  - `nextAfter_eveningDisabled_orNotAfterMorning_onlyMornings`: con `eveningEnabled=false` e separatamente con `eveningMinute=480` → da lun 08:30 il prossimo è `MORNING` del lunedì seguente (piano [1]).
  - `nextAfter_noWeekdays_isNull`: piano [null].
  - `decide_onTime_notifies`: due MORNING lun 08:00, now 08:05 → `notify == due`, `next == EVENING lun 18:00`.
  - `decide_sessionToday_doesNotNotify`
  - `decide_lateMoreThan2h_skipsAndSchedulesNext`: due MORNING lun 08:00, now 10:01 → `notify == null`, `next == EVENING lun 18:00`.
  - `decide_dueDayNoLongerWorkout_doesNotNotify`: due MORNING lun, piano [3] → `notify == null`.
  - `decide_alreadySent_doesNotNotify`: `lastSentKey = "2026-11-30:MORNING"`.
  - `decide_eveningTurnedOff_doesNotNotifyEvening`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ReminderPlannerTest"` → FAIL.
- [ ] **Step 3: Implement** `ReminderPlanner` secondo le regole sopra.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(promemoria): logica di quando avvisare`.

---

### Task 3: Testi e notifica

**Files:**
- Create: `app/src/main/java/com/plateau/app/domain/service/ReminderTexts.kt`
- Create: `app/src/main/java/com/plateau/app/notification/WorkoutReminderNotifier.kt`
- Test: `app/src/test/java/com/plateau/app/domain/service/ReminderTextsTest.kt`

**Interfaces:**
- Consumes: `ReminderKind` (Task 2), `PlanDayWithExercises`, `SessionTimeEstimator.minutes(List<PlannedItem>)`.
- Produces:
  - `data class ReminderText(val title: String, val body: String)`; `object ReminderTexts { fun build(kind: ReminderKind, day: PlanDayWithExercises): ReminderText }`
  - `@Singleton open class WorkoutReminderNotifier @Inject constructor(@ApplicationContext context: Context) { open fun notify(kind: ReminderKind, day: PlanDayWithExercises) }` con `companion object { const val CHANNEL_ID = "workout_reminder"; const val NOTIFICATION_ID = 1002; const val OPEN_HOME = "home" }`.

Minuti `{M}` = `SessionTimeEstimator.minutes(day.exercises.map { PlannedItem(it.exercise, it.planExercise.sets, it.planExercise.restSec) })` (stimatore di dominio ADR-004; il design citava `estimatedMinutes` della UI, qui si usa quello già nel dominio). `{label}` = `day.day.label`.

- [ ] **Step 1: Write the failing tests**
  - `morning_twoExercises`: label "Petto e spalle", 2 esercizi da 3 serie e 90 s → title `"Oggi tocca Petto e spalle"`, body `"2 esercizi · ≈ 19 min · tocca per iniziare"` (2 × 3 × (45 + 90) + 300 = 1110 s → 19 min per eccesso).
  - `morning_singleExercise`: body inizia con `"1 esercizio · "`.
  - `morning_noExercises`: body `"Tocca per iniziare"`.
  - `evening_text`: title `"Non hai ancora fatto Petto e spalle"`, body `"Hai ancora tempo: ≈ {M} min"`; con 0 esercizi body `"Hai ancora tempo"`.
- [ ] **Step 2: Run** `--tests "*ReminderTextsTest"` → FAIL.
- [ ] **Step 3: Implement** `ReminderTexts`; poi `WorkoutReminderNotifier.notify` sul modello di `RotationNotifier`: verifica permesso (API 33+) e ritorna in silenzio se manca, crea canale, `PendingIntent` verso `MainActivity` con `RotationNotifier.EXTRA_OPEN` = `OPEN_HOME`, `setAutoCancel(true)`, cattura `SecurityException`.
- [ ] **Step 4: Run** → PASS; `./gradlew :app:compileDebugKotlin` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `feat(promemoria): testi e notifica`.

---

### Task 4: Worker e programmazione

**Files:**
- Create: `app/src/main/java/com/plateau/app/work/ReminderWorker.kt` (contiene anche `ReminderScheduler`)
- Test: `app/src/test/java/com/plateau/app/work/ReminderWorkerTest.kt`

**Interfaces:**
- Consumes: Task 1–3; `PlanRepository.getActivePlanDetail(): Flow<PlanDetail?>`; `SessionRepository.observeSessionsBetween(startMillis, endMillis)`; `Clock` (già fornito da Hilt).
- Produces:
  - `@Singleton class ReminderScheduler @Inject constructor(@ApplicationContext context, settings: ReminderSettingsRepository, plans: PlanRepository, sessions: SessionRepository, clock: Clock) { suspend fun reschedule(); suspend fun hasSessionToday(): Boolean; internal fun enqueue(next: ScheduledReminder?) }`
  - `internal fun delayMillis(now: Instant, at: LocalDateTime, zone: ZoneId): Long` = `max(0, at.atZone(zone).toInstant() - now)`.
  - `@HiltWorker class ReminderWorker @AssistedInject constructor(@Assisted context, @Assisted params, scheduler: ReminderScheduler, settings: ReminderSettingsRepository, plans: PlanRepository, notifier: WorkoutReminderNotifier, clock: Clock) : CoroutineWorker`
  - Costanti: `UNIQUE_NAME = "workout-reminder"`, input `KEY_KIND`, `KEY_AT` (ISO `LocalDateTime`).

`reschedule()`: `ReminderPlanner.nextAfter(now, settings.get(), plans.getActivePlanDetail().first(), hasSessionToday())`; `enqueue(null)` → `cancelUniqueWork`; altrimenti `enqueueUniqueWork(UNIQUE_NAME, REPLACE, OneTimeWorkRequest con setInitialDelay(delayMillis(...)) e input kind/at)`.
`doWork()`: legge `due` dagli input (null se mancanti) → `ReminderPlanner.decide(...)`; se `notify != null`: prende il giorno `Workout` di quella data, `notifier.notify(kind, day)`, `settings.markSent(key)`; poi `enqueue(decision.next)`; `Result.success()`. Eccezioni: `retry` fino a 3 tentativi come `RotationWorker`.

- [ ] **Step 1: Write the failing tests** (Robolectric + `TestListenableWorkerBuilder` + `WorkManagerTestInitHelper`, notifier contatore come in `RotationWorkerTest`, `MutableClock`)
  - `delayMillis_acrossDstChange`: zona `Europe/Rome`, now 2026-10-24 20:00, at 2026-10-25 08:00 → 13 h (non 12).
  - `worker_onTime_notifiesAndSchedulesEvening`: notifica 1, `WorkManager.getWorkInfosForUniqueWork("workout-reminder")` ha un lavoro ENQUEUED.
  - `worker_sameKeyTwice_notifiesOnce`: due esecuzioni con lo stesso input → 1 notifica.
  - `reschedule_disabled_cancelsWork`: con `setEnabled(false)` nessun lavoro ENQUEUED.
- [ ] **Step 2: Run** `--tests "*ReminderWorkerTest"` → FAIL.
- [ ] **Step 3: Implement** come da Interfaces.
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `feat(promemoria): worker che avvisa e si riprogramma`.

---

### Task 5: Riprogrammare quando cambiano scheda o preferenze

**Files:**
- Create: `app/src/main/java/com/plateau/app/work/ReminderSync.kt`
- Modify: `app/src/main/java/com/plateau/app/PlateauApplication.kt` (in `onCreate`)
- Test: `app/src/test/java/com/plateau/app/work/ReminderSyncTest.kt`

**Interfaces:**
- Consumes: `ReminderScheduler.reschedule()` (Task 4), `ReminderSettingsRepository.settings`, `PlanRepository.getActivePlanDetail()`.
- Produces: `@Singleton class ReminderSync @Inject constructor(scheduler, settings, plans) { fun start(scope: CoroutineScope): Job }`.

`start`: `combine(settings.settings, plans.getActivePlanDetail().map { p -> p?.plan?.id to p?.days?.map { it.day.id to it.day.weekday } })` → `distinctUntilChanged()` → `collectLatest { scheduler.reschedule() }` con try/catch che logga. Copre attivazione, archiviazione, modifica giorni/weekday, preferenze. Il primo valore copre anche l'avvio dell'app. L'inizio di una seduta non serve qui: il worker ricontrolla `hasSessionToday()` prima di notificare (comportamento richiesto dal design ottenuto senza un secondo punto di chiamata).

- [ ] **Step 1: Write the failing test** `sync_reschedulesOnWeekdayChange_notOnUnrelatedChange`: scheduler finto che conta le chiamate; emettere piano → 1; stesso piano con esercizi diversi → ancora 1; weekday cambiato → 2; `setMorningMinute` → 3.
- [ ] **Step 2: Run** `--tests "*ReminderSyncTest"` → FAIL.
- [ ] **Step 3: Implement** `ReminderSync` (rendere `ReminderScheduler.reschedule` `open` o introdurre un'interfaccia `ReminderRescheduler` per il finto); in `PlateauApplication` iniettare `ReminderSync` e chiamare `reminderSync.start(applicationScope)` in `onCreate`.
- [ ] **Step 4: Run** → PASS; poi tutta la suite `./gradlew :app:testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** `feat(promemoria): riprogramma al cambio di scheda e preferenze`.

---

### Task 6: Permesso in Home e apertura dalla notifica

**Files:**
- Modify: `app/src/main/java/com/plateau/app/ui/home/HomeViewModel.kt`, `ui/home/HomeScreen.kt`, `MainActivity.kt`
- Test: `app/src/test/java/com/plateau/app/ui/home/HomeViewModelTest.kt` (esistente: aggiungere casi)

**Interfaces:**
- Consumes: `ReminderSettingsRepository.permissionAsked`, `markPermissionAsked()` (Task 1); `WorkoutReminderNotifier.OPEN_HOME` (Task 3).
- Produces: in `HomeViewModel` `val askNotificationPermission: StateFlow<Boolean>` = `!permissionAsked && scheda attiva con almeno un day.weekday != null`; `fun onNotificationPermissionAsked()`.

- [ ] **Step 1: Write the failing tests**: `askPermission_trueWithScheduledPlanAndNotAsked`; `askPermission_falseWhenAlreadyAsked`; `askPermission_falseWhenPlanHasNoWeekdays`.
- [ ] **Step 2: Run** `--tests "*HomeViewModelTest"` → FAIL.
- [ ] **Step 3: Implement**
  - ViewModel come da Interfaces (aggiungere `ReminderSettingsRepository` al costruttore e ai test esistenti).
  - `HomeScreen`: `rememberLauncherForActivityResult(RequestPermission())`; `LaunchedEffect(ask)` quando `true`: chiama `onNotificationPermissionAsked()`; se API ≥ 33 e permesso non concesso → `launcher.launch(POST_NOTIFICATIONS)`. Nessuna UI nuova.
  - `MainActivity`: stato `openHome` come `openPlans`, impostato in `onCreate`/`onNewIntent` se `EXTRA_OPEN == OPEN_HOME`; in `AppNavHost` `LaunchedEffect(openHome, hasProfile)` → `goTab(Destination.Home)` e reset.
- [ ] **Step 4: Run** → PASS; `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 5: Verify on emulator** (emulator-5554): installare, aprire con una scheda attiva → appare il dialogo del permesso una volta; riaprire → non riappare. Forzare il lavoro con `adb shell cmd jobscheduler run -f com.plateau.app <jobId>` (o un lavoro di test con delay 0) → notifica "Oggi tocca …"; toccarla → Home.
- [ ] **Step 6: Commit** `feat(promemoria): permesso in Home e apertura dalla notifica`.

---

### Task 7: STOP — prima/dopo del Profilo

- [ ] **Step 1:** Mockup prima/dopo della `ProfileSetupScreen` con la nuova `GlassCard` "Promemoria" sotto "Allenamento": interruttore generale; riga "Mattino" con orario 08:00 (tocco → selettore orario); interruttore + riga "Sera, se non ti sei allenato" 18:00; riga "Notifiche bloccate" con azione che apre le impostazioni di sistema dell'app (`Settings.ACTION_APP_NOTIFICATION_SETTINGS`); riga "La tua scheda non ha giorni della settimana: i promemoria partono quando li assegni" quando serve. Versione chiara e scura.
- [ ] **Step 2:** Mostrarlo all'utente e **attendere il sì**. Modifiche richieste → aggiornare il mockup. Nessun codice UI prima dell'approvazione.

### Task 8: Card "Promemoria" nel Profilo (dopo l'approvazione)

**Files:**
- Modify: `ui/profile/ProfileSetupScreen.kt`, `ui/profile/ProfileSetupViewModel.kt`; eventuale componente di selezione orario in `ui/components/`
- Test: `app/src/test/java/com/plateau/app/ui/profile/ProfileTests.kt (esistente: aggiungere casi)`

**Interfaces:**
- Consumes: `ReminderSettingsRepository` (Task 1); `PlanRepository.getActivePlanDetail()`.
- Produces: in `ProfileSetupViewModel` `val reminders: StateFlow<ReminderSettings>`, `val planHasWeekdays: StateFlow<Boolean>`, `fun setRemindersEnabled(Boolean)`, `fun setMorningMinute(Int)`, `fun setEveningEnabled(Boolean)`, `fun setEveningMinute(Int)`; `setEveningMinute`/`setMorningMinute` rifiutano valori che violano `evening > morning`.

- [ ] **Step 1: Write the failing tests**: `setEveningMinute_notAfterMorning_isRejected`; `setters_persistToRepository`.
- [ ] **Step 2: Run** → FAIL.
- [ ] **Step 3: Implement** ViewModel e la card esattamente come il mockup approvato; preview chiaro e scuro; permesso: attivando l'interruttore senza permesso si lancia la richiesta se il sistema può chiedere, altrimenti si mostra la riga "Notifiche bloccate".
- [ ] **Step 4: Run** test → PASS; render dei preview con `android preview render`; verifica su emulatore.
- [ ] **Step 5: Commit** `feat(profilo): card Promemoria con orari e stato del permesso`.
