# ADR-002: Analisi delle foto del corpo (sviluppo, simmetria, composizione)

**Stato:** Accettato
**Data:** 29 novembre 2026
**Decisori:** Francesco (prodotto), Claude (implementazione)

## Contesto
La sezione Foto deve offrire, a partire dalle foto dell'utente:

1. **Sviluppo e definizione**: stima visiva di spalle, petto, braccia, addome e gambe e del grado di separazione muscolare.
2. **Simmetria e proporzioni**: lato destro contro sinistro; rapporto tra parte alta, vita e parte bassa.
3. **Confronto nel tempo**: progressi tra foto scattate nelle stesse condizioni.
4. **Grasso corporeo e FFMI**: indicazioni orientative (meglio con altezza e peso), non valori clinici.
5. **Luce frontale e uniforme**: niente ombre dure che falsano la definizione.
6. **Stesse condizioni** a ogni controllo: distanza, posa, orario, illuminazione.

Ogni valore deve dichiarare quanto è affidabile, con una percentuale.

Stato attuale: la schermata Foto mostra solo dati d'esempio; `PhotoViewModel` è vuoto; CameraX è già tra le dipendenze; esistono le tabelle `body_photos` e `photo_analyses` (con `confidence` e `regionMetrics` JSON) e il profilo (`user_profile` con altezza, sesso, anno di nascita; `body_metrics` con il peso).

## Decisione
**Analisi tutta sul telefono**, con ML Kit (Pose Detection accurata + Subject/Selfie Segmentation) e calcoli in Kotlin puro.

- I punti del corpo (pose landmark) e la sagoma (maschera di segmentazione) danno larghezze e posizioni: da qui simmetria, proporzioni e indici di sviluppo per regione.
- La definizione si stima dalla tessitura locale (varianza del laplaciano della luminanza) nelle regioni del corpo, normalizzata per la luce. È una misura relativa: ha senso soprattutto per confrontare foto fatte nelle stesse condizioni.
- Grasso corporeo con formule validate: Deurenberg (BMI, età, sesso) e, se la vita è misurabile dalla foto, RFM (altezza / circonferenza vita). FFMI e FFMI normalizzato da peso, altezza e grasso stimato. Sempre come intervallo (± punti), mai come numero clinico.
- **Affidabilità %** per ogni valore = affidabilità di base del metodo × qualità dello scatto (luce, ombre, esposizione, sagoma completa, visibilità dei punti). Per il confronto nel tempo si moltiplica anche per la corrispondenza delle condizioni (distanza, posa, luce, orario).
- Prima dello scatto la fotocamera controlla in diretta luce frontale, ombre, distanza e posa, e confronta con l'ultimo scatto della stessa posa.

## Opzioni considerate

### A: Sul telefono con ML Kit + calcoli in Kotlin (scelta)
| Dimensione | Valutazione |
|---|---|
| Privacy | Le foto non lasciano mai il telefono |
| Costo | Nessun server né chiave API |
| Accuratezza | Buona per simmetria e proporzioni; bassa per definizione e grasso, dichiarata come tale |
| Complessità | Media: integrazione ML Kit, matematica testabile in Kotlin puro |

### B: Modello visivo nel cloud (LLM multimodale)
| Dimensione | Valutazione |
|---|---|
| Privacy | Foto del corpo inviate a un server: richiede consenso esplicito e una policy |
| Costo | Server proxy, chiave, costo per analisi |
| Accuratezza | Giudizio qualitativo migliore sulla definizione, ma non ripetibile e non misurabile |
| Complessità | Media: backend, gestione errori di rete |

### C: Solo questionario manuale (misure col metro)
Scartata come soluzione unica: non usa le foto. Resta utile come integrazione futura (circonferenza vita misurata migliora RFM).

## Compromessi
La A rinuncia al giudizio "umano" sulla definizione in cambio di privacy, costo zero e valori ripetibili. Per non ingannare l'utente, definizione e grasso corporeo hanno affidabilità di base bassa (40–65%) e la UI lo dice. La B resta possibile in futuro come opzione con consenso, sopra lo stesso modello dati.

## Conseguenze
- Più facile: test unitari di tutta la matematica con dati sintetici; nessuna dipendenza di rete.
- Più difficile: le soglie (rapporti di riferimento, mappature in punteggi) sono euristiche e andranno tarate su foto reali.
- Le percentuali di affidabilità sono **stime della qualità della misura**, non accuratezza validata su un campione: va scritto così nell'app e nel codice.
- Da rivedere: taratura delle costanti, eventuale opzione cloud, misura manuale della vita.

## Azioni
1. [ ] Modello di dominio e calcoli in Kotlin puro con test (Task 1–2 del piano).
2. [ ] Integrazione ML Kit e salvataggio (Task 3).
3. [ ] Fotocamera guidata con controlli in diretta (Task 4).
4. [ ] Report con affidabilità %, confronto e dati del profilo (Task 5–6).
