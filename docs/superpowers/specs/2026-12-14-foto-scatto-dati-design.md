# Foto, scatto guidato e dati che restano: design

Data: 2026-12-14. Stato: da approvare.

## Perché

Plateau si usa ogni giorno dal telefono, aggiornata da GitHub Releases con Obtainium. Due cose oggi lo impediscono:

- **I dati possono sparire con un aggiornamento.** L'archivio (Room, `PlateauDatabase`) è alla versione 1, senza schema esportato, con `fallbackToDestructiveMigration()` (`di/DatabaseModule.kt`). Il primo aggiornamento che cambia una tabella cancellerebbe profilo, allenamenti e foto, e obbligherebbe a rifare il setup iniziale.
- **Le foto guidate si fanno male da soli.** I controlli dal vivo (luce, ombre, esposizione, inquadratura, distanza) sono una lista sotto l'anteprima: a 2–3 metri dal telefono non si leggono, e per leggerli bisogna scorrere e non ci si vede più. Le foto fatte non si possono rivedere tutte insieme né sostituire.

In più, negli orari il setup chiede di scrivere con la tastiera, mentre l'utente vuole le rotelle come nella sveglia del telefono.

## Obiettivi

1. **Dati che restano.** Ogni aggiornamento conserva profilo, schede, allenamenti, foto e impostazioni. Il setup iniziale si fa una volta sola.
2. **Controlli sopra la fotocamera.** I controlli si vedono sull'anteprima, grandi e leggibili da 2–3 m. Ogni icona si tocca e spiega cosa indica.
3. **Scatto senza toccare il telefono.** Due modi oltre allo scatto manuale: parte da solo un timer di 5 s quando tutto è a posto, oppure parte quando l'utente alza la mano.
4. **Galleria.** Si vedono tutte le foto caricate. Ogni foto, compresa quella appena scattata, si può **eliminare** o **sostituire** con una della galleria del telefono o con uno scatto nuovo.
5. **Rotelle tipo sveglia** per gli orari dei promemoria e per l'anno di nascita.

## Non obiettivi

- Backup su cloud o ripristino dopo una disinstallazione: `allowBackup` resta `false` (le foto del corpo restano sul telefono). Si può riprendere in seguito.
- Ritocco delle foto (ritaglio, filtri, rotazione manuale).
- Riconoscimento di gesti diversi dal palmo aperto.
- Comandi vocali o voce che legge i controlli (scartata, opzione B).

## Anti-obiettivi

- Un aggiornamento che cancella dati, anche solo una volta.
- Un'interfaccia sull'anteprima che copre il corpo: l'utente deve continuare a vedersi intero.
- Una sostituzione che lascia la vecchia foto cancellata e la nuova non salvata: se il salvataggio fallisce, resta la vecchia.
- Lo scatto automatico che parte mentre l'utente è ancora fuori posizione.

## Vincoli

- `CLAUDE.md`, `DESIGN.md` e `design/tokens.json`: solo token del tema e componenti in `ui/components/`, `@Preview` chiaro e scuro per ogni schermata nuova, un solo `PlateauButton` per schermata, movimento da `Motion.*`, rispetto di `rememberReducedMotion()`.
- **Prima di scrivere codice UI**, ogni schermata nuova o cambiata si mostra come prima/dopo sulla tela "Plateau redesign" e aspetta l'approvazione dell'utente: è una regola fissa del progetto.
- Una sola dipendenza nuova, decisa dall'utente: MediaPipe Tasks Vision (Gesture Recognizer) per riconoscere il palmo aperto. Nient'altro di nuovo.
- I test strumentati non girano sull'emulatore API 37 (`InputManager.getInstance` mancante): i test vanno nei test unitari con Robolectric.
- La build release passa da R8: ogni libreria caricata per riflessione va verificata nella release (vedi il fix ML Kit in `proguard-rules.pro`).

## Approcci considerati

**Controlli durante lo scatto.**
- **A. Indicatori grandi sull'anteprima.** *Scelto dall'utente.* Si legge da lontano e non fa scorrere niente.
- B. A più una voce che legge i controlli. Scartato: più lavoro, e in palestra si sente.
- C. La lista attuale messa in sovrimpressione. Scartato: da lontano resta illeggibile.

**Gesto per avviare il timer.**
- **Palmo aperto verso la fotocamera, con MediaPipe Gesture Recognizer (gesto `Open_Palm`).** *Scelto dall'utente.* È il gesto che vuole; costa una libreria nuova e un modello di circa 8 MB, più le regole R8 da verificare nella release.
- Mano alzata sopra la testa, dai punti della posa ML Kit. Scartato dall'utente.

**Dati che restano.** Una sola strada sensata: schema esportato e migrazioni esplicite, senza cancellazione automatica. Mantenere il fallback distruttivo è esattamente il problema; spostare tutto in file o DataStore significherebbe riscrivere l'archivio.

## Il design

### 1. Dati che restano (prima di tutto il resto)

- `exportSchema = true`, con `room.schemaLocation` in `app/schemas/`. Lo schema della versione 1 si committa così com'è oggi, senza cambiare tabelle.
- Via `fallbackToDestructiveMigration()`. Ogni cambio futuro dello schema alza `version` e aggiunge una migrazione esplicita o `AutoMigration`.
- Un test Robolectric apre un database alla versione precedente, scritto dallo schema esportato, lo porta all'ultima e verifica che le righe ci siano ancora. Va aggiunto a ogni cambio di versione.
- Una regola in `CLAUDE.md`: mai cambiare un'entità Room senza alzare la versione, aggiungere la migrazione e committare lo schema.
- Le impostazioni in DataStore (promemoria, modalità di scatto) restano dove sono: sopravvivono già agli aggiornamenti.
- Questo lavoro non richiede schermate e va rilasciato da solo, prima delle altre parti.

### 2. Controlli sopra la fotocamera

- Sull'anteprima, in basso, una fila di **icone grandi**, una per controllo: luce, ombre, esposizione, corpo intero, distanza, e l'inclinazione se presente. Ogni icona ha l'area di tocco di almeno 48 dp.
- **Lo stato non si dice solo con il colore**: verde con spunta per a posto, giallo con punto esclamativo per da sistemare, rosso con croce per sbagliato.
- In alto sull'anteprima, **una sola frase grande** con il problema più importante (per esempio "Avvicinati", "Luce troppo di lato", "Entra tutto nell'inquadratura"), oppure "Tutto a posto" quando va tutto bene. L'ordine di importanza: inquadratura, distanza, luce, esposizione, ombre.
- **Tocco su un'icona**: si apre un fumetto sopra l'icona con nome del controllo, valore misurato e cosa fare (per esempio "Ombre dure: bordi duri sul 14% del corpo. Mettiti di fronte alla finestra"). Si chiude toccando fuori o dopo 4 s. Il testo usa i campi già presenti in `CaptureCheck`; serve aggiungere solo il suggerimento "cosa fare".
- Scrim sfumato dietro icone e frase, per la leggibilità su qualsiasi sfondo, senza coprire la sagoma del corpo.
- La lista "Controlli dal vivo" sotto l'anteprima viene tolta, perché ripeterebbe gli stessi dati. È una rimozione: va mostrata nel prima/dopo.

### 3. Modi di scatto

Il chip "Timer 5 s" diventa un selettore a tre voci, ricordato tra una volta e l'altra in DataStore:

| Modo | Cosa succede |
|---|---|
| **Manuale** | "Scatta" scatta subito. Comportamento attuale senza timer. |
| **Quando è tutto a posto** | Appena tutti i controlli sono a posto da 1 s di fila, parte il conto alla rovescia di 5 s. Se durante il conto un controllo diventa rosso, il conto si ferma, la frase grande dice perché e riparte da solo quando torna tutto a posto. |
| **Con la mano** | Mostri il palmo aperto alla fotocamera (riconosciuto come `Open_Palm` in almeno 3 fotogrammi su 5 consecutivi) e parte il conto di 5 s: hai il tempo di abbassare la mano e metterti in posa. Il conto non si ferma per i controlli, ma la frase grande continua a segnalarli. |

- Il riconoscimento del palmo gira solo in questo modo, a frequenza ridotta (circa 5 fotogrammi al secondo), sugli stessi fotogrammi di `LiveBodyChecker`, e si ferma durante il conto e l'analisi.
- La sagoma di una mano sull'anteprima conferma che il palmo è stato visto, prima che parta il conto.
- Da verificare sull'S25 a 2–3 m: se a quella distanza il palmo non viene riconosciuto in modo affidabile, si torna dall'utente prima di cambiare approccio.
- Il modello `.task` sta in `assets/` e il recognizer si apre solo in questo modo, così non pesa all'avvio dell'app.

- Il conto alla rovescia è un numero enorme al centro dell'anteprima, leggibile da lontano, con un breve bip a ogni secondo e uno diverso allo scatto. Il bip è una mia scelta: dal fondo della stanza la vibrazione non si sente.
- In tutti i modi "Scatta" resta attivo e scatta subito. Toccando l'anteprima durante il conto, il conto si annulla.
- Con il movimento ridotto il numero cambia senza animazione; i bip restano, perché portano informazione.
- Dopo uno scatto riuscito l'automatismo non riparte da solo: esce dalla schermata come oggi.

### 4. Galleria, elimina e sostituisci

- Nella scheda Foto, una voce **"Tutte le foto"** apre una schermata figlia (transizione `push`) con la griglia di tutte le foto, dalla più recente, raggruppate per mese. Su ogni miniatura: data e posa (Fronte, Lato, Schiena).
- Tocco su una miniatura: **foto a schermo intero**, scorrendo a destra e sinistra si passa alle altre. Sotto, data, posa e punteggio di qualità, e due azioni:
  - **Sostituisci** apre un foglio con "Scatta adesso" (schermata di scatto con la posa bloccata) e "Dalla galleria" (selettore di sistema delle immagini).
  - **Elimina** chiede conferma ("Eliminare la foto di lunedì 14 dicembre? Non si può annullare.") e cancella file, riga e analisi.
- **Sostituire conserva data e posa** della foto originale; l'analisi viene rifatta sulla foto nuova. L'ordine è: salva il file nuovo, analizza, aggiorna la riga e l'analisi in un'unica transazione, poi cancella il file vecchio. Se un passo fallisce, resta la foto vecchia e compare un errore.
- La sostituzione non cambia lo schema: aggiorna `filePath` e `qualityScore` della stessa riga di `body_photos` e la sua `PhotoAnalysis`.
- **Foto appena scattata**: nel report che segue lo scatto, le stesse due azioni sulla foto nuova.
- Se si elimina o sostituisce una foto usata nel confronto prima/dopo, il confronto si aggiorna da solo, leggendo dal flusso del repository.

### 5. Rotelle tipo sveglia

- Un componente `WheelPicker` in `ui/components/`: colonna che scorre e si ferma su un valore, valore centrale grande, valori sopra e sotto più piccoli e sfumati, una vibrazione leggera a ogni scatto di valore. Accessibile: si legge come valore regolabile e si cambia con i gesti di TalkBack.
- **Orari dei promemoria** (mattino e sera, nel setup e nella card del profilo): due rotelle, ore 0–23 e minuti a passi di 5, al posto di `TimeInput`. La regola "mattino prima della sera" resta.
- **Anno di nascita** (setup e foglio profilo nella scheda Foto): una rotella con l'intervallo già valido per `parseProfileInput`, che parte da un valore ragionevole se il campo è vuoto. Una mia scelta: l'utente ha parlato di "sezioni del tempo"; se intendeva solo gli orari, l'anno resta un campo di testo.

### Decisioni dopo la revisione (mie, correggibili)

- **Analisi collegate.** Ogni `PhotoAnalysis` confronta una foto con la precedente della stessa posa (`comparedToPhotoId`). Sostituendo o eliminando una foto si rifà l'analisi di **una sola** altra foto, la successiva della stessa posa, contro la nuova precedente. Le altre non cambiano, perché non la usavano.
- **Riferimento per una foto sostituita.** Il confronto si fa con la foto della stessa posa **immediatamente precedente per data**, non con l'ultima in assoluto come fa oggi `saveAndAnalyze`.
- **Foto dalla galleria.** Valgono le stesse regole dell'import "Dalla galleria" di oggi: si rifiuta solo se l'analisi non vede il corpo intero. Con una qualità bassa si accetta e si mostra il punteggio. Posa e distanza diverse non bloccano.
- **Data.** Resta sempre quella della foto originale. La data EXIF della foto scelta dalla galleria si ignora.
- **Schermata di scatto.** Si lavora solo su `PhotoCaptureScreen`. `CaptureScreen` e `PhotoReportScreen` non hanno chiamanti: si eliminano insieme a `PhotoThresholds.TIMER_SECONDS = 10` se non è usato altrove. Il conto alla rovescia è di 5 s.

## Ordine e rilasci

1. Dati che restano. Rilascio da solo, prima di ogni altra modifica.
2. Prima/dopo sulla tela per le parti 2–5, e approvazione.
3. Controlli sopra la fotocamera e modi di scatto.
4. Galleria, elimina e sostituisci.
5. Rotelle.

Ogni parte ha i suoi commit e si può rilasciare da sola.

## Lasciato a chi costruisce

- Le icone dei singoli controlli, da disegnare in `PlateauIcons` nello stile esistente.
- Le frasi brevi della riga grande, purché in italiano, all'imperativo e sotto le 4 parole.
- Le soglie precise di "tutto a posto": si usano quelle di `PhotoThresholds` e dello stato `CheckStatus.OK`.
- Il suono dei bip: `ToneGenerator` di sistema, al volume dei media.
- Come raggruppare la griglia su schermi stretti, nel rispetto della spaziatura dei token.
