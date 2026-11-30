# ADR-001: Gestione delle schede (crea, modifica, archivio, aggiungi esercizio)

**Stato:** Accettato
**Data:** 29 novembre 2026
**Decisori:** Francesco (prodotto), Claude (implementazione)

## Contesto
Le schermate Schede, Scopri e Oggi mostravano dati d'esempio. Servono cinque funzioni che toccano lo stesso modello dati:

1. Scopri: aprire un esercizio, vederne l'esecuzione e aggiungerlo a un giorno della scheda.
2. Schede: modificare serie, ripetizioni e carichi in una sezione separata ("Modifica scheda").
3. Oggi: scorrere i giorni della settimana.
4. Schede: creare una scheda nuova dal bottone +.
5. Schede: aprire ogni scheda dell'archivio con la stessa UI della scheda attiva.

Il database Room (versione 1) ha già tutto il necessario: `Plan.status` (`active`, `draft`, `archived`), `PlanDay` (etichetta, giorno ISO, ordine) e `PlanExercise` (serie, ripetizioni min/max, carico, recupero). Inoltre il catalogo esercizi non veniva mai caricato: `SeedRepository.seedIfEmpty()` non era chiamato da nessuno.

## Decisione
- **Niente cambio di schema.** Lo stato della scheda resta in `Plan.status`; archiviare vuol dire `status = archived`. Una sola scheda attiva: attivarne una archivia la precedente nella stessa transazione (`withTransaction`).
- **Room come unica fonte di verità.** Ogni schermata osserva un `Flow<PlanDetail?>` dal `PlanRepository`. Le modifiche si salvano subito (niente bozza in memoria): "Fatto" chiude soltanto l'editor.
- **Una UI per la scheda, due modalità.** `PlanDetailScreen` mostra giorni ed esercizi; la usano sia la scheda attiva sia quelle archiviate. Cambiano solo le azioni (Modifica / Riattiva).
- **Rotte separate**, tutte schermate figlie (push, tab bar nascosta): `exercise/{id}`, `plan/{id}`, `plan/{id}/edit`, `plan/new`.
- **Oggi** usa un `HorizontalPager` da 7 pagine (lunedì–domenica). Gli anelli della settimana fanno da indice e si toccano per saltare al giorno.
- **Aggiungi alla scheda** apre un pannello dal basso con i giorni della scheda attiva e serie × ripetizioni; senza scheda attiva propone di crearne una.
- Il catalogo viene caricato all'avvio da `PlateauApplication`.

## Opzioni considerate

### A: Modifiche immediate su Room (scelta)
| Dimensione | Valutazione |
|---|---|
| Complessità | Bassa: nessuno stato di bozza da sincronizzare |
| Rischio | Una modifica sbagliata si annulla a mano (niente "Annulla tutto") |
| Coerenza | Tutte le schermate si aggiornano da sole tramite i Flow |

### B: Bozza in memoria con "Salva"
| Dimensione | Valutazione |
|---|---|
| Complessità | Media: copia profonda di giorni ed esercizi, conflitti con altre schermate |
| Rischio | Si perde il lavoro se l'app viene chiusa prima di salvare |
| Coerenza | Le altre schermate vedono le modifiche solo dopo il salvataggio |

### C: Scheda archiviata copiata in una tabella separata
Scartata: duplica lo schema e rende la riattivazione più complicata. Lo stato basta.

## Compromessi
La A rinuncia a un "annulla tutto". In cambio ogni modifica è salvata subito e non serve logica di unione. Se servirà, si potrà aggiungere uno storico con `parentPlanId` (già presente) duplicando la scheda prima di modificarla.

## Conseguenze
- Più facile: ogni schermata nuova è un `ViewModel` che osserva un Flow; le schede archiviate sono gratis.
- Più difficile: annullare una serie di modifiche; vanno usati pannelli di conferma per le azioni distruttive (rimuovi giorno).
- Da rivedere: la Sessione usa ancora dati d'esempio; quando leggerà la scheda reale, partirà dal giorno scelto in Oggi.

## Azioni
1. [x] Query nuove in `PlanDao`, `PlanDayDao`, `PlanExerciseDao` (singoli insert, update, delete).
2. [x] `PlanRepository`: dettaglio per id, archivio, crea, attiva, archivia, modifica giorni ed esercizi.
3. [x] ViewModel: `PlansViewModel`, `PlanDetailViewModel`, `PlanEditorViewModel`, `NewPlanViewModel`, `ExerciseDetailViewModel`, `HomeViewModel` con la settimana.
4. [x] Schermate e rotte; seed del catalogo all'avvio.
5. [ ] Sessione collegata al giorno reale (fuori da questo lavoro).
