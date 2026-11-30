# Sistemazioni dell'interfaccia — design

Data: 2026-12-01 · Stato: in attesa di approvazione

## Perché

Controllo dell'app voluto dall'utente: cose non toccabili, posizioni incoerenti, messaggi che non dicono cosa
cambiare. Esempi dati dall'utente: profilo in Home non cliccabile e in un punto diverso dalle altre schermate,
grafico dei volumi non interattivo, errori della creazione scheda generici.

## Obiettivi

1. **Tab bar:** Oggi · Schede · Progressi · Foto · Profilo (deciso dall'utente). Scopri esce dalla barra.
2. **Scopri da Schede:** card "Scopri esercizi" sotto la timeline dei giorni (scelta 2 dell'utente).
3. **Grafico dei volumi interattivo** in Progressi: si vede il volume di una qualsiasi settimana.
4. **Stati vuoti di Progressi** al posto di "0 kg" e barre a "0%".
5. **Errori che dicono cosa togliere o aggiungere** in editor manuale, generatore e importazione.

## Non obiettivi

- Nuove schermate oltre a quelle elencate; dati nuovi salvati.
- Cambiare il comportamento di Sessione (è nel design "Seduta in background").

## Anti-obiettivi

- Profilo raggiungibile in modi diversi a seconda della schermata.
- Messaggi di errore che citano numeri di giorno ("Giorno 1") invece dei nomi.
- Più di un `PlateauButton` per schermata.

## Vincoli

- `DESIGN.md`, `design/tokens.json`, componenti in `ui/components/`, preview chiaro/scuro per ogni schermata toccata.
- Prima/dopo approvato dall'utente per ogni modifica visibile prima di implementarla (pratica del progetto).
- `DESIGN.md` va aggiornato (tab bar a 5 voci con Profilo; Scopri come schermata figlia).

## Approcci considerati

Un solo modo sensato: si interviene sulle schermate e sulla navigazione esistenti (`Destination.tabs`,
`BottomNavBar`, `VolumeBars`, `PlanDraftValidator`, `GeneratorViewModel`, `ImportReviewScreen`). I dati del volume
per settimana esistono già (`VolumeMetrics.weeklyData`). Alternative scartate: un nuovo tipo di grafico o un sistema
di errori riscritto da capo, più costosi senza vantaggi per l'utente.

## Come funziona (deciso)

### 1. Tab bar e Profilo

- `Destination.tabs = [Home, Plans, Progress, Photo, Profile]`; icona `PlateauIcons.User`, etichetta "Profilo".
- Profilo come tab: `ProfileSetupScreen` senza tasto indietro, con la tab bar visibile; "Salva" resta l'unico
  `PlateauButton`, sopra la tab bar. Dopo "Salva" si resta sulla tab (messaggio breve "Profilo salvato").
- Primo avvio (nessun profilo): resta a tutto schermo senza tab bar, con "Inizia", come oggi.
- Tolti: il pallino `ProfileAvatar` in Home (resta data + "+"), il tasto profilo in Progressi (resta il filtro).

### 2. Scopri da Schede

- Scopri diventa schermata figlia: tasto indietro in alto, tab bar nascosta.
- In Schede, sotto la timeline (e sotto "Modifica scheda"), una `GlassCard` toccabile "Scopri esercizi" con orb,
  riga "67 esercizi · N consigliati per te" e chevron. Senza scheda attiva la card resta, sotto lo stato vuoto.
- "Allena X in Scopri" (Foto) e "+ Aggiungi esercizi" (Schede) aprono Scopri come oggi; indietro torna da dove si viene.

### 3. Grafico dei volumi

- `VolumeBars` accetta `selected: Int` e `onSelect: (Int) -> Unit`: tocco o trascinamento sceglie la barra
  (come `TrendChart` per l'e1RM). Barra scelta = gradiente pieno; le altre tenui.
- Il titolo della card mostra la settimana scelta: kg, "settimana del 16 nov · 18 serie", e "+12% vs media"
  ricalcolato per quella settimana. Default: settimana corrente.
- Accessibilità: ogni barra ha una descrizione "settimana del 16 novembre, 4.820 kg" ed è selezionabile da TalkBack.

### 4. Stati vuoti di Progressi

- Card volume senza serie nelle 7 settimane: "Ancora nessun allenamento per Spalle" + riga "Completa una seduta
  e qui vedrai il volume di ogni settimana", senza barre.
- "Completamento della settimana" senza scheda attiva o senza serie: una riga "Inizia una seduta per vedere quanto
  ti manca questa settimana" al posto delle tre barre a 0%.

### 5. Errori specifici

- **Editor manuale** (`PlanDraftValidator.message` riceve i nomi):
  - giorno senza esercizi → "**Push A** non ha esercizi: aggiungine almeno uno" sulla card del giorno, bordo `error`.
  - stesso giorno della settimana → "**Push A** e **Push B** sono tutti e due di **lunedì**: cambiane uno", su entrambe le card.
  - ripetizioni min > max → "**Rematore**: le ripetizioni minime (12) superano le massime (8)", sulla riga dell'esercizio in rosso.
  - serie < 1, ripetizioni non valide → stessa forma con nome dell'esercizio e valore.
  - Al tocco su "Salva scheda" con errori la lista scorre al primo giorno con errore.
- **Generatore** (`Insufficient`): per ogni muscolo senza esercizi, "Con gli attrezzi scelti non ci sono esercizi per
  **Polpacci**: aggiungi **Macchine** o togli Polpacci", con due azioni "Aggiungi Macchine" (attiva l'attrezzo e rigenera)
  e "Togli Polpacci" (torna al passo muscoli). L'attrezzo suggerito è quello che sblocca più esercizi di quel muscolo nel catalogo.
- **Importazione**: al posto di "N avvisi…" l'elenco: "Riga 7: «panca 3x» non riconosciuta" (righe non capite),
  "**Croci**: usati valori predefiniti 3 × 8–12" (valori applicati). Tocco su una voce porta alla riga dell'esercizio.

## Scelte di chi scrive il design (dopo la revisione)

- **"N consigliati per te"** nella card di Schede = lo stesso numero del carosello "Consigliati per te" di Scopri:
  la logica dei consigli si estrae in un caso d'uso condiviso da Scopri e Schede.
- **"vs media" per una settimana passata:** confronto con la media delle *altre* settimane con dati tra le 7 mostrate;
  se non ce ne sono, la pillola non compare.
- **Importazione, righe non capite:** la voce mostra numero e testo della riga e non è toccabile (non c'è un esercizio
  a cui portare). Sono toccabili solo le voci legate a un esercizio.
- **Volume senza filtro:** la card è sempre legata al muscolo dell'esercizio scelto col filtro (come oggi), quindi il
  testo vuoto usa sempre il nome del muscolo.

## Lasciato a chi costruisce

- Dove calcolare l'attrezzo che sblocca un muscolo (dominio, testato).
- Icona per la card Scopri (riusare un'icona esistente se c'è).
- Animazione del passaggio tra barre.
- Test: validatore con nomi, attrezzo suggerito, scelta della barra (stato), `Destination.tabFor` con le nuove voci.
