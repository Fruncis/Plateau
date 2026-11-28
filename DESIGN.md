# Plateau: design system

Riferimento visivo: https://claude.ai/artifact/Gt3yVG2EBdLZiTCfJfxuuF (brand identity v2: logo, palette "Alba in quota", materiali, mockup).
Valori numerici: `design/tokens.json`. Implementazione: `ui/theme/` e `ui/components/`.
Se cambia un valore, aggiorna `tokens.json`, il codice Kotlin e questo file nello stesso commit.

## Principi
- **Il masso è arrivato in cima.** Il masso del logo è un'orb sfumata e torna in anelli, avatar e icone. Una sola azione primaria per schermata, in Ember. Tutto il resto resta calmo.
- **Luce dietro, vetro davanti.** Lo sfondo è un campo di aloni (`GlowBackdrop`); tab bar e card flottanti sono vetro traslucido.
- **I numeri sono i protagonisti.** Carichi e ripetizioni sono grandi, in Space Grotesk, a cifre tabulari.
- **Si usa in palestra:** contrasto alto, bersagli touch da almeno 44 dp, inserimento con pochi tap.
- **Tono:** diretto e calmo, frasi in minuscolo dopo la prima lettera. Le azioni dicono cosa succede ("Completa serie 3", non "Invia").

## Colori: palette "Alba in quota" (usa sempre i ruoli, mai gli esadecimali)
| Ruolo (codice) | Scuro | Chiaro | Uso |
|---|---|---|---|
| `colorScheme.background` | #121216 | #FBF7F3 | sfondo schermata (sotto gli aloni) |
| `colorScheme.surface` | #1D1D25 | #FFFFFF | card, campi |
| `colorScheme.surfaceVariant` / `outline` | #2A2A34 | #EFE6DF | chip, bordi, tracce |
| `colorScheme.onBackground` / `onSurface` | #F6F2EE | #1B1613 | testo principale |
| `colorScheme.onSurfaceVariant` | #A9A3AE | #6E6460 | testo secondario, icone inattive |
| `colorScheme.primary` / `onPrimary` | #FF6A2B / #1A1210 | stessi | azione principale, tab attiva, orb |
| `PlateauTheme.extras.progress` | #2DBE8C | #2DBE8C | riempimenti positivi (check, pallini) |
| `PlateauTheme.extras.progressText` | #2DBE8C | #17744D | numeri/testo positivi (record, +kg) |
| `PlateauTheme.extras.accentText` | #FF6A2B | #9E421B | arancione usato come testo |
| `PlateauTheme.extras.chartProgress` | #2DBE8C | #17744D | segni grafici dei dati: arco degli anelli, linea e1RM, barre a target (almeno 3:1 sulla superficie) |
| `PlateauTheme.extras.glow1/2/3` | #FFB36B · #FF5FA2 · #A98BFF | stessi | aloni dello sfondo e sfumatura dell'orb |
| `PlateauTheme.extras.glowAlpha` | 0.34 | 0.6 | opacità degli aloni |
| `PlateauTheme.extras.glass` / `glassBorder` / `glassChip` | grafite 72% / bianco 9% / bianco 8% | bianco 72% / bianco 85% / inchiostro 6% | vetro: tab bar e superfici flottanti |

Regole: l'arancione `primary` non va mai usato come testo su sfondo chiaro (usa `accentText`); il verde come testo usa sempre `progressText`; i segni grafici dei dati usano `chartProgress` (WCAG 1.4.11).
Il tema segue il sistema (`isSystemInDarkTheme()`).

## Materiali
- **Aloni:** solo tramite `GlowBackdrop` (gradienti radiali già sfumati, niente `Modifier.blur`). Mai sopra il testo, mai sotto i numeri delle serie.
- **Vetro:** `extras.glass` + bordo 1 dp `extras.glassBorder` + `PillShape` o `shapes.extraLarge`. Niente sfocatura reale dello sfondo per ora.
- **Ombre:** morbide e colorate, `Modifier.shadow(elevation, shape, ambientColor = onBackground 8%, spotColor = primary 25%)`. Solo su elementi flottanti (tab bar, azione primaria).

## Tipografia
Space Grotesk (titoli, numeri, bottoni) e Inter (testo). Usa solo `MaterialTheme.typography.*`, più `NumberLarge` e `NumberDisplay` per carichi e ripetizioni.
Titolo schermata: `headlineLarge`. Nome esercizio: `titleMedium`. Dati secondari: `bodySmall` in `onSurfaceVariant`.

## Forme e spaziatura
Card principali `shapes.large` (24), bottoni `shapes.medium` (18), campi e righe serie `shapes.small` (14), chip `PillShape`.
Spaziatura da `Spacing.*` (4/8 dp), margine laterale `Spacing.xl` (20). Bottone alto `Size.buttonHeight` (56). Le schermate riservano `Size.tabBarHeight` (84) in fondo; la pillola della tab bar è alta `Size.tabBarPill` (64) con voci da `Size.tabBarItem` (48).
Icone a tratto da 2 dp con estremi arrotondati (Material Symbols "rounded", peso 400 o il più vicino).

## Movimento
Codice: `ui/theme/Motion.kt`. Usa solo `Motion.Duration.*`, `Motion.Easing.*` e le molle `Motion.press()`, `Motion.pop()`, `Motion.settle()`: mai durate o curve scritte a mano.
**Principio:** il masso arriva e si posa. Ciò che entra decelera (`Easing.decelerate`), ciò che esce accelera (`Easing.accelerate`) ed è più breve dell'entrata. Un solo rimbalzo, solo per le conferme.

| Token | Valore | Uso |
|---|---|---|
| `Duration.instant` | 100 ms | cambi di colore minimi |
| `Duration.short` | 150 ms | chip, toggle, numeri che cambiano, uscite |
| `Duration.medium` | 250 ms | tab attiva, righe serie, dialog |
| `Duration.long` | 350 ms | cambio schermata, bottom sheet |
| `Duration.extraLong` | 500 ms | anelli della settimana, splash |
| `Duration.count` | 600 ms | numeri che contano fino al valore |
| `Duration.stagger` | 30 ms | ritardo tra elementi di una lista |
| `Easing.standard` | (0.2, 0, 0, 1) | cambi di stato sul posto |
| `Easing.decelerate` | (0.05, 0.7, 0.1, 1) | entrate |
| `Easing.accelerate` | (0.3, 0, 0.8, 0.15) | uscite |
| `press()` | damping 0.7, stiffness medium | pressione |
| `pop()` | damping 0.5, stiffness medium-low | conferme (un rimbalzo) |
| `settle()` | senza rimbalzo, stiffness medium-low | indicatori, bordi, posizioni |

### Interazioni
| Interazione | Transizione | Specifica |
|---|---|---|
| Cambio tab | Dissolvenza incrociata, la nuova schermata cresce da 0.97 a 1. Nessuno scorrimento. | `Motion.tabEnter` / `tabExit` (uscita 90 ms, entrata 210 ms dopo 90 ms) |
| Tab bar, voce selezionata | **L'orb rotola** da una voce all'altra: una sola pallina (la stessa sfumatura del logo) che durante il tragitto si allunga nella direzione del moto, si schiaccia un poco e si posa con una molla; la luce sull'orb scivola col movimento. | molla damping 0.72, stiffness medium-low; allungamento = velocità / 900 dp/s, max +45% |
| Tab bar, icona attiva | Ogni icona ha il suo gesto (560 ms, `Easing.standard`): **Oggi** due saltelli · **Schede** la pagina gira su se stessa · **Scopri** la lente fa un giro e si ingrandisce · **Progressi** la freccia scatta in diagonale verso l'alto · **Foto** l'otturatore si chiude e si riapre. | `tabIconMotion()` in `BottomNavBar.kt` |
| Tab bar, pressione | La voce scende a 0.92, senza ripple. | `pressScale(0.92f)` |
| Apertura schermata figlia (dettaglio esercizio, scheda, import) | Entra da destra del 12% con dissolvenza; quella sotto scivola a sinistra del 12%. Indietro: l'inverso. Il gesto indietro predittivo segue il dito. | `Motion.pushEnter` / `pushExit` / `popEnter` / `popExit` |
| Bottone primario | Premuto scende a 0.97, rilasciato torna con molla; l'ombra colorata si intensifica. | `pressScale()` + `press()` |
| Card o riga premuta | Scende a 0.985, nessun cambio di colore. | `pressScale(0.985f)` |
| Bottom sheet (aggiungi esercizio, filtri) | Sale dal basso, lo sfondo si scurisce fino al 32%. Chiusura più rapida verso il basso. | `riseIn` (350 ms), `sinkOut` (250 ms) |
| Dialog di conferma | Dissolvenza e scala da 0.92 a 1. | `enter(medium)`, uscita `exit(short)` |
| Chip / filtro selezionato | Il colore cambia, l'icona di spunta si allarga da sinistra. | `standard(short)` |
| Numero che cambia (stepper kg e reps) | La cifra vecchia esce e la nuova entra: verso l'alto se aumenta, verso il basso se diminuisce. | `AnimatedContent` + `numberShift()`, 150 ms |
| **Completa serie** (momento di brand) | Il cerchio di spunta si riempie di `progress` con un pop (0 → 1.15 → 1); la riga sfuma al 60%; il bordo `primary` passa alla serie successiva; vibrazione di conferma; parte il timer. | check `pop()`, riga `standard(medium)`, bordo `settle()`, vibrazione `HapticFeedbackConstants.CONFIRM` (Android 11+, altrimenti `VIRTUAL_KEY`) |
| Timer di recupero | L'anello si svuota in modo continuo; negli ultimi 3 s l'orb pulsa una volta al secondo; a zero l'anello diventa `progress` e vibra. | `Easing.linear`, pulsazione 1.0 → 1.06 |
| Nuovo record | Gli aloni dello sfondo fanno un solo respiro (alpha +40% e ritorno); il numero conta fino al valore; vibrazione lunga. Niente coriandoli. | `Duration.count`, `Easing.decelerate` |
| **Barra di progresso** (sessione, programma, obiettivi) | La traccia si riempie con la sfumatura Alba; in punta c'è il masso che **rotola**: ruota esattamente di quanto ha percorso (un segno bianco sulla superficie rende visibile la rotazione). Alla prima apparizione cresce da 0. Se il valore cala torna indietro più in fretta. Al 100% il masso fa un pop e manda un anello di luce. | crescita `extraLong` decelerate · calo `medium` accelerate · arrivo `extraLong` |
| Anelli della settimana (Home) | Alla prima apparizione si disegnano da zero, uno dopo l'altro. Non si ripete se torni sulla tab. | `extraLong`, ritardo 40 ms per anello |
| Lista che appare (schede, esercizi, risultati) | Gli elementi salgono di 8 dp con dissolvenza, in sequenza; sequenza solo per i primi 6. | `enter(medium, i * stagger)` |
| Caricamento | Riquadri scheletro con un riflesso sfumato che scorre ogni 1.2 s. Indicatore circolare solo dopo 1 s. | `Easing.linear` |
| Errore di inserimento | Il campo oscilla 3 volte di 4 dp, il bordo diventa errore con icona; vibrazione di rifiuto. | 300 ms totali, `HapticFeedbackConstants.REJECT` |
| Elimina serie (scorrimento) | La riga segue il dito; oltre il 40% compare l'icona cestino e la riga esce a sinistra; le altre si ricompattano. Snackbar "Serie eliminata · Annulla". | uscita `exit(medium)`, ricompattamento `settle()` |
| Snackbar | Sale dal basso sopra la tab bar, resta 4 s. | `riseIn` / `sinkOut` |
| Splash | L'orb rotola su per il pendio e si posa sull'altopiano, poi dissolve sulla Home. | `extraLong` + `settle()` |
| Aloni dello sfondo | Fermi. Si muovono solo per il record. | - |

### Movimento ridotto
Se `rememberReducedMotion()` è vero (animazioni di sistema disattivate): niente scale, rimbalzi, sequenze e rotolamenti; ogni transizione diventa una dissolvenza da 150 ms o meno. Vibrazioni e cambi di colore restano, perché portano informazione.

## Componenti
- `PlateauMark`: logo "Masso in quota" (altopiano + orb sfumata), per header e splash. Da 16 dp in su. `plateauColor` e `orbColors` sovrascrivibili.
- `GlowBackdrop`: sfondo di ogni schermata principale, con i tre aloni.
- `BottomNavBar`: pillola di vetro flottante con cinque voci (Oggi, Schede, Scopri, Progressi, Foto; la Sessione si apre dalla Home), una voce per cerchio senza etichetta; inattive = cerchio `glassChip`, attiva = l'orb che rotola sotto l'icona `onPrimary`. È una sola, dentro `AppNavHost` sopra il `NavHost` (non nelle schermate), così l'orb sa da dove parte; si nasconde sulle schermate figlie.
- `PlateauProgressBar`: avanzamento con il masso che rotola in punta. Usala per ogni progresso lineare (serie della sessione, settimane del programma, obiettivi).
- `PlateauButton`: azione principale. Le azioni secondarie di una schermata sono icone piccole (`IconButton` con `contentDescription`), non bottoni con testo.
- `Stepper`: valore con − e + (serie, ripetizioni, carico a passi di 2,5 kg, recupero), bersagli da 44 dp e numero in `NumberLarge`.
- `StepIndicator` e `StepErrorCard`: ogni processo a passi mostra gli step; quelli già raggiunti si toccano per tornarci. Un errore si mostra dove va corretto (sotto il campo o nel giorno) oppure con un tasto che porta allo step da correggere.
- `GoalToggle`: obiettivo Volume/Definizione, con la spunta sul selezionato.
- `MuscleChip`: gruppo muscolare (`emphasized` per il primario).
Prima di creare un componente nuovo, controlla se uno esistente basta. I nuovi componenti vanno in `ui/components/` con un `@Preview` scuro e uno chiaro.

## Schermate di riferimento
- **Home (Oggi):** intestazione con data e titolo del giorno, striscia della settimana, card dell'allenamento (righe con nome, serie×reps e `MuscleChip`), `PlateauButton` "Inizia allenamento", card dell'ultimo record, tab bar a 6 voci (Oggi, Sessione, Schede, Scopri, Progressi, Foto).
- **Sessione:** titolo esercizio con chip dei gruppi, riga "Ultima volta", righe serie (#, kg, reps, stato), timer di recupero, e1RM stimato, bottone fisso in basso "Completa serie N". La serie in corso ha bordo `primary` e numeri in `NumberLarge`.

## Da non fare
- Colori, dimensioni di testo o raggi scritti a mano nelle schermate.
- Più di un bottone Ember per schermata.
- Rosso/verde come unica differenza tra due stati: aggiungi sempre icona o testo.
- Animazioni oltre 500 ms (salvo `Duration.count`), rimbalzi fuori dalle conferme, transizioni che bloccano l'inserimento di una serie.
- Gradienti fuori da `GlowBackdrop` e dall'orb, ombre grigie pesanti, emoji nell'interfaccia.
- Fotografie come sfondo o decorazione: solo grafiche.

## Icona dell'app
`mipmap-anydpi-v26/ic_launcher*.xml` (adattiva: sfondo `ic_launcher_background_glow` con aloni Alba, marchio bianco con orb sfumata, livello monocromatico per le icone tematiche).
L'icona da 512 px per il Play Store va esportata dalla tavola "Logo" del riferimento visivo.
