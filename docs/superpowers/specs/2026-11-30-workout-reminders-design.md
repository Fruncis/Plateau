# Promemoria dei giorni di allenamento — design

Data: 2026-11-30 · Stato: in attesa di approvazione

## Perché

L'utente salta gli allenamenti perché dimentica che giorno è. La notifica deve dire, nei giorni previsti
dalla scheda attiva, **che oggi ci si allena e cosa**, e richiamare la sera se non è ancora successo.

Successo: nei giorni di allenamento l'utente riceve un avviso al mattino; se non apre una seduta,
un secondo avviso la sera; nei giorni di riposo e dopo aver già iniziato la seduta, niente.

## Obiettivi

- Promemoria mattutino nei giorni con `PlanDay.weekday` = oggi nella scheda attiva.
  Predefinito 08:00.
- Richiamo serale solo se oggi non c'è nessuna `WorkoutSession` (predefinito 18:00).
- Toccando la notifica si apre la Home, dove la seduta di oggi è già la card principale.
- Promemoria attivabili/disattivabili e orari modificabili dal Profilo.
- Richiesta del permesso `POST_NOTIFICATIONS` (Android 13+), che oggi manca. Sistema anche la notifica
  della rotazione, che senza permesso non arriva mai.

## Non obiettivi

- Precisione al minuto (accettato un ritardo di qualche minuto deciso da Android).
- Orario appreso dalle abitudini, statistiche sugli allenamenti saltati, serie di giorni consecutivi.
- Promemoria nei giorni di riposo o per schede non attive / bozze.
- Azioni dentro la notifica ("Rimanda", "Fatto").
- Una schermata Impostazioni separata.

## Anti-obiettivi (fallimento anche se "funziona")

- Notifica nei giorni di riposo, o richiamo serale dopo che l'utente si è già allenato.
- Due promemoria uguali nello stesso giorno (es. dopo un riavvio o un cambio di orario).
- Testo generico ("È ora di allenarti!") senza il nome del giorno: non risolve il "dimentico il giorno".
- Richiesta del permesso all'avvio a freddo, prima che l'utente sappia a cosa serve.

## Vincoli

- Kotlin, Compose, Hilt, Room, DataStore Preferences (unico `DataStore<Preferences>` da `DataStoreModule`).
- WorkManager con `HiltWorker`, come `RotationWorker`.
- UI: regole di `DESIGN.md` e `design/tokens.json`, componenti in `ui/components/`. Prima di toccare il
  Profilo l'utente vede un confronto prima/dopo e approva.
- Nessun permesso nuovo oltre `POST_NOTIFICATIONS` (già nel manifest). Niente `SCHEDULE_EXACT_ALARM`.

## Approcci considerati

1. **WorkManager a un colpo, riprogrammato ogni giorno (scelto).** Un lavoro unico programmato
   all'orario del prossimo avviso; quando gira decide se notificare e programma il successivo.
   Sopravvive ai riavvii, nessun permesso speciale, riusa l'infrastruttura esistente. Ritardo possibile
   di alcuni minuti per Doze.
2. **AlarmManager con allarmi esatti.** Puntuale, ma da Android 14 serve il permesso speciale
   attivato a mano e un `BOOT_COMPLETED` receiver: complessità sproporzionata per un promemoria.
3. **Lavoro periodico ogni ora.** Semplice ma impreciso fino a un'ora e quasi sempre a vuoto.

Scelto 1 dall'utente.

## Come funziona (deciso)

### Preferenze — `ReminderSettingsRepository`

Nello stesso DataStore, chiavi `reminder_enabled` (default true), `reminder_morning_min`
(minuti dalla mezzanotte, default 480), `reminder_evening_enabled` (default true),
`reminder_evening_min` (default 1080). Il serale deve essere dopo il mattutino: l'UI lo impone.

### Logica pura — `ReminderPlanner` (dominio, testabile senza Android)

`next(now: LocalDateTime, settings, plan: PlanDetail?, sessionsToday: Boolean) -> ReminderDecision`:

- `notifyNow: ReminderKind?` (MORNING / EVENING / null) per il lavoro che sta girando adesso;
- `nextRunAt: LocalDateTime?`: il prossimo istante in cui ha senso svegliarsi (prossimo mattutino o
  serale in un giorno di allenamento, entro 7 giorni; null se promemoria spenti o nessun giorno programmato).

Regole: giorno di allenamento = `TodayResolver.resolve(plan, date)` è `Workout`. Il serale si salta se
`sessionsToday` (almeno una `WorkoutSession` con `date` nel giorno locale; una seduta iniziata conta).
Il mattutino si salta se c'è già una seduta (allenamento prima delle 8).
Un lavoro che gira più di 2 ore in ritardo rispetto al suo orario non notifica (evita l'avviso
"mattutino" alle 14 dopo un telefono spento) e passa al successivo.

### Lavoro — `ReminderWorker` + `ReminderScheduler`

- `ReminderScheduler.reschedule(context)`: legge preferenze e scheda attiva, calcola `nextRunAt`,
  `enqueueUniqueWork("workout-reminder", REPLACE, OneTimeWorkRequest con initialDelay)`, con
  `kind` e data prevista negli input. Se `nextRunAt` è null, cancella il lavoro.
- `ReminderWorker.doWork()`: ricalcola con i dati attuali (la scheda può essere cambiata), notifica se
  ancora valido, poi `reschedule`. Antiduplicato: salva in DataStore `reminder_last_sent` = data+tipo
  e non rinotifica la stessa coppia.
- `reschedule` viene chiamato: all'avvio dell'app (accanto a `RotationScheduler.ensureScheduled`), dopo
  ogni modifica delle preferenze, quando cambia la scheda attiva o i giorni della settimana
  (attivazione, modifica giorni), e dopo l'inizio di una seduta (per annullare il serale di oggi).
  WorkManager conserva il lavoro dopo il riavvio del telefono.

### Notifica — `WorkoutReminderNotifier`

Canale nuovo `workout_reminder` ("Promemoria allenamento", importanza default), separato da
`plan_rotation` così l'utente può spegnerli separatamente dal sistema.

- Mattino: titolo "Oggi tocca {label del giorno}", testo "{N} esercizi · ≈ {M} min · tocca per iniziare".
- Sera: titolo "Non hai ancora fatto {label}", testo "Hai ancora tempo: ≈ {M} min".
- `{M}` con `estimatedMinutes` già usato in `ui/plans/ExerciseRows.kt` (spostarlo nel dominio se serve).
- Tap: `MainActivity` con extra `open=home`; stessa notifica ID per entrambi i tipi (il serale sostituisce
  il mattutino se ancora presente). Icona `ic_launcher_monochrome`. Senza permesso: non notifica, silenzio.

### Permesso

- Una sola richiesta in Home, per utenti nuovi e per chi usa già l'app (deciso dall'utente): quando la Home
  si apre con profilo presente, `notification_permission_asked` non impostato, permesso non concesso e una
  scheda attiva con almeno un giorno della settimana (così la richiesta arriva quando c'è qualcosa da
  ricordare, non all'avvio a freddo). Si usa il dialogo di sistema (lanciatore `RequestPermission` di
  Compose), nessuna UI nuova. Il flag si imposta appena si mostra il dialogo, qualunque sia la risposta.
  Sotto Android 13 non serve: il flag si imposta e basta.
- Nel Profilo, attivando i promemoria senza permesso: se il sistema può ancora chiedere, chiede;
  altrimenti la sezione mostra "Notifiche bloccate" con un pulsante che apre le impostazioni di sistema
  delle notifiche dell'app.

### UI — sezione "Promemoria" nel Profilo

Una `GlassCard` "Promemoria" sotto "Allenamento", visibile sia al primo avvio sia in modifica:
interruttore generale, riga "Mattino 08:00" (tocca → selettore orario), interruttore + riga
"Sera, se non ti sei allenato 18:00", riga di stato permesso se bloccato. Nessun nuovo `PlateauButton`.
Il disegno esatto va mostrato all'utente prima/dopo e approvato prima di implementarlo.

Se la scheda attiva non ha nessun giorno con `weekday` (o non c'è scheda attiva), la card mostra una riga
"La tua scheda non ha giorni della settimana: i promemoria partono quando li assegni" (scelta del costruttore
del design; l'interruttore resta com'è).

### Ordine di lavoro (scelta di chi ha scritto il design)

Preferenze, `ReminderPlanner`, worker, notifier, permesso e punti di `reschedule` si costruiscono e testano
per primi, senza UI nuova. Il piano poi si ferma: si mostra all'utente il prima/dopo del Profilo, e la card
"Promemoria" si implementa solo dopo il suo sì. Fino ad allora valgono i valori predefiniti.

## Lasciato a chi costruisce

- Nome dei file e package (`notification/`, `work/`, `domain/service/`).
- Componente per il selettore orario (TimePicker Material3 in un `FilterSheet` o dialog), nel rispetto di DESIGN.md.
- Come rilevare il cambio di scheda attiva per richiamare `reschedule` (punto di chiamata nei metodi di
  `PlanRepository` o osservazione del Flow della scheda attiva in un punto unico).
- Test: `ReminderPlanner` coperto da unit test (giorno di riposo, seduta già fatta, serale dopo mattutino,
  ritardo oltre 2 ore, settimana senza giorni, promemoria spenti, cambio di orario).
