# Seduta in background — design

Data: 2026-12-01 · Stato: in attesa di approvazione

## Perché

Durante l'allenamento l'utente vuole uscire dalla Sessione (guardare la scheda, i progressi, un'altra app,
bloccare il telefono) senza perdere niente: tornando ritrova la seduta esattamente dov'era, e il recupero
continua a contare. Oggi la seduta vive solo nel `SessionViewModel` della schermata: con la freccia indietro
esercizio corrente, valori inseriti e timer di recupero spariscono, e "Inizia allenamento" riparte dal primo
esercizio creando una seconda `WorkoutSession` nello stesso giorno (è il "si blocca" percepito).

## Obiettivi

- La seduta in corso sopravvive alla chiusura della schermata, al passaggio ad altre app, allo schermo spento
  e alla chiusura del processo da parte di Android.
- Indietro dalla Sessione = la seduta resta aperta in sottofondo (nessuna conferma).
- Barra "Allenamento in corso" sopra la tab bar in tutte le tab: nome del giorno, esercizio N di M, conto alla
  rovescia del recupero se attivo. Tocco → torna alla Sessione.
- Notifica fissa durante la seduta, con esercizio e conto alla rovescia del recupero; tocco → Sessione.
- Vibrazione (e suono di notifica secondo il canale) puntuale a fine recupero, anche a schermo spento e app chiusa.
- "Inizia allenamento" su un giorno con una seduta aperta la riprende; su un altro giorno chiede se terminare quella aperta.
- "Termina allenamento" (menu o ultimo pulsante) chiude la seduta. Dal menu, con serie mancanti, conferma:
  "Ti mancano N serie su M esercizi. Terminare l'allenamento?" — "Continua" (evidenziato) / "Termina".

## Non obiettivi

- Lista degli esercizi in Sessione per saltare avanti/indietro (proposta, non richiesta).
- Più sedute aperte insieme.
- Widget, Wear OS, schermata di blocco personalizzata.

## Anti-obiettivi

- Perdere una serie inserita o la posizione nella seduta per un'uscita o un riavvio del processo.
- Vibrazione in ritardo di minuti a fine recupero quando il permesso è concesso.
- Una seduta "fantasma" che resta aperta per giorni: va chiusa da sola (vedi sotto).
- Notifica fissa che resta dopo "Termina".

## Vincoli

- minSdk 28, targetSdk 37. Hilt, Room, DataStore, Compose. Il manifest oggi rimuove `FOREGROUND_SERVICE`
  (portato da WorkManager): va riammesso.
- Servizio in primo piano di tipo `health`: richiede `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH` e,
  da Android 14, il permesso runtime `ACTIVITY_RECOGNITION` ("Attività fisica") concesso prima di avviarlo.
- `POST_NOTIFICATIONS` già gestito (chiesto in Home); senza, la seduta funziona ma senza notifica.
- UI secondo `DESIGN.md`; prima/dopo della barra "Allenamento in corso" e della conferma approvati dall'utente
  prima dell'implementazione.

## Approcci considerati

1. **Servizio in primo piano `health` per tutta la seduta (scelto dall'utente).** Notifica fissa e timer
   affidabili; vibrazione al secondo. Costo: permesso "Attività fisica" alla prima seduta.
2. Notifica fissa + sveglia esatta a fine recupero: serve "Sveglie e promemoria", spento di default da Android 14;
   senza, ritardi di minuti. Usato come **ripiego** se "Attività fisica" è rifiutato.
3. Servizio breve (`shortService`, max 3 min) solo durante il recupero: recuperi oltre 3 min tornano al ritardo.

## Come funziona (deciso)

### Stato unico della seduta — `ActiveSessionStore` (`@Singleton`)

- Contiene: `planDayId`, `sessionId` (null finché non c'è la prima serie, come oggi), indice esercizio, serie
  completate dell'esercizio corrente, input peso/ripetizioni, `restEndsAt`, `startedAt`/primo set.
- Espone `StateFlow<ActiveSession?>`; `SessionViewModel` diventa un lettore/scrittore di questo store invece
  di tenere lo stato in sé. La logica attuale (prefill, e1RM, completamento serie, `endSession`) resta, spostata
  o delegata.
- Persistito a ogni modifica (DataStore, una chiave JSON con `kotlinx.serialization`) e ricaricato all'avvio:
  sopravvive alla morte del processo. Le serie completate restano in Room come oggi.
- Seduta senza attività da più di 6 ore: terminata in automatico con la durata fino all'ultima serie (vedi scelte sotto).

### Servizio — `WorkoutSessionService` (foreground, `foregroundServiceType="health"`)

- Avviato quando la seduta inizia (apertura della Sessione su un giorno), fermato a "Termina".
- Notifica fissa sul canale `active_workout` ("Allenamento in corso", importanza bassa, nessun suono):
  titolo "Push A · Esercizio 2 di 5", testo "Panca piana · serie 3 di 4"; durante il recupero
  `setUsesChronometer(true)` + `setChronometerCountDown(true)` con `setWhen(restEndsAt)`. Azione "Salta recupero".
- A fine recupero: una notifica sul canale `rest_over` ("Fine recupero", importanza alta, vibrazione) "Recupero
  finito · Serie 3 di Panca piana", che si chiude da sola quando si completa la serie. Il servizio tiene un
  `PARTIAL_WAKE_LOCK` solo durante il recupero e programma la fine con una coroutine sul tempo reale.
- Tocco su qualsiasi notifica → `MainActivity` con extra `open=session` → naviga alla Sessione.

### Permesso "Attività fisica"

- Alla prima "Inizia allenamento" su Android 14+ senza `ACTIVITY_RECOGNITION`: dialogo di sistema. Concesso →
  servizio `health`. Rifiutato → ripiego (approccio 2: notifica fissa postata dall'app senza servizio, fine recupero
  con `AlarmManager.setExactAndAllowWhileIdle` se `canScheduleExactAlarms()`, altrimenti `setAndAllowWhileIdle`).
  La seduta parte comunque: il permesso non blocca mai l'allenamento.

### Barra "Allenamento in corso"

- Sopra la tab bar (sotto `TabBarScrim`), visibile quando c'è una seduta aperta e la rotta non è la Sessione.
- Contenuto: orb del muscolo dell'esercizio corrente, "Push A · 2 di 5", a destra il recupero "1:12" in
  `NumberSmall` (o "In corso"). Tocco → Sessione. Disegno esatto con prima/dopo da approvare.

### Riprendere / avviare

- "Inizia allenamento" (Home) e il percorso dalla notifica aprono la Sessione: se lo store ha una seduta per quel
  `planDayId`, la Sessione la mostra; se ha una seduta su un altro giorno, dialogo "Hai un allenamento aperto
  (Push A). Terminarlo e iniziare Pull A?" — "Torna a Push A" / "Termina e inizia".

## Scelte di chi scrive il design (dopo la revisione)

- **Seduta senza serie:** la seduta si apre entrando nella Sessione (store e servizio partono subito, così posizione
  e input non si perdono). Se si esce con **zero serie completate**, la seduta viene scartata: niente barra, niente
  notifica, servizio fermo, nessuna riga in Room. Dalla prima serie in poi resta aperta in sottofondo.
- **Chiusura automatica dopo 6 ore:** la fa il servizio stesso (timer dall'ultima serie), anche con l'app chiusa;
  nel ripiego senza servizio la fa una sveglia inesatta. Alla riapertura dell'app si ricontrolla comunque.
- **Permesso "Attività fisica":** chiesto solo su Android 14 e successivi, dove il servizio `health` lo richiede.
  Su Android 10–13 il servizio parte senza chiederlo.
- **Notifiche negate ma "Attività fisica" concessa:** il servizio fa vibrare il telefono direttamente (`Vibrator`)
  a fine recupero; senza notifiche non c'è testo, ma la vibrazione arriva puntuale.
- **Riavvio del telefono:** non riavvia il servizio. Alla prima apertura dopo il riavvio lo store ripristina la seduta
  (barra visibile, recupero considerato finito) e il servizio riparte quando si torna nella Sessione.
- **Scheda modificata durante la seduta:** all'apertura lo store congela la lista degli esercizi del giorno (id e
  prescrizioni); le modifiche alla scheda valgono dalla seduta successiva. "N di M" si riferisce alla lista congelata.

## Lasciato a chi costruisce

- Struttura interna dello store e serializzazione; come il ViewModel delega.
- Gestione del servizio con Hilt (`@AndroidEntryPoint`), binding o solo intent.
- Test: store (persistenza e ripristino, chiusura automatica dopo 6 h), logica di riprendere/avviare, calcolo dei
  testi della notifica; servizio con Robolectric dove possibile, verifica su emulatore per schermo spento.
