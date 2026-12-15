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
| `PlateauTheme.extras.chartProgress` | #2DBE8C | #17744D | segni grafici dei dati: arco degli anelli, linea e1RM, barre a target (almeno 3:1 sulla superficie); è lo stesso valore di `progressText` |
| `PlateauTheme.extras.glow1/2/3` | #FFB36B · #FF5FA2 · #A98BFF | stessi | aloni dello sfondo e sfumatura dell'orb |
| `PlateauTheme.extras.glowAlpha` | 0.34 | 0.6 | opacità degli aloni |
| `PlateauTheme.extras.glass` / `glassBorder` / `glassChip` | grafite 72% / bianco 9% / bianco 8% | bianco 72% / bianco 85% / inchiostro 6% | vetro: tab bar e superfici flottanti |

Regole: l'arancione `primary` non va mai usato come testo su sfondo chiaro (usa `accentText`); il verde come testo usa sempre `progressText`; i segni grafici dei dati usano `chartProgress` (WCAG 1.4.11).
Il tema segue il sistema (`isSystemInDarkTheme()`).

## Materiali
- **Aloni:** solo tramite `GlowBackdrop` (gradienti radiali già sfumati, niente `Modifier.blur`). Mai sopra il testo, mai sotto i numeri delle serie.
- **L'ora del giorno (`GlowMood`):** stessi tre aloni, composti in modo diverso per tab, così ogni schermata ha la sua luce senza uscire dalla palette. Oggi `Dawn` (alba, albicocca da sinistra) · Schede `Day` (luce chiara, aloni lontani dal testo) · Scopri `Dusk` (tramonto, rosa in alto a destra) · Progressi `Evening` (sera, lilla in alto) · Foto `Studio` (quasi neutra, per giudicare le foto). Le schermate figlie usano l'ora della tab da cui si aprono. Nel tema scuro l'albicocca pesa il 55% (sul grafite diventerebbe marrone).
- **Vetro:** `Modifier.glass(shape)` (= `extras.glass` + bordo `Size.hairline` `extras.glassBorder`). Card: `GlassCard` (`shapes.medium`, 22 dp). Niente sfocatura reale dello sfondo per ora. Mai `Surface` opache `surface`/`surfaceVariant` nelle schermate.
- **Ombre:** morbide e colorate, `Modifier.shadow(elevation, shape, ambientColor = onBackground 8%, spotColor = primary 25%)`. Solo su elementi flottanti (tab bar, azione primaria).

## Tipografia
Fraunces (serif, `res/font/fraunces_medium*.ttf`) solo per titoli di schermata e frasi del brand: `headlineLarge/Medium/Small`, `displayLarge`. Space Grotesk per bottoni, valori e numeri; Inter per il testo. Usa solo `MaterialTheme.typography.*`, più `NumberLarge`, `NumberMedium` e `NumberDisplay` per carichi e ripetizioni.
Titolo schermata: `ScreenHeader` (titolo `headlineMedium` serif). L'etichetta maiuscola sopra (`eyebrow`) solo quando aggiunge qualcosa che il titolo non dice ("Scheda attiva", il muscolo dell'esercizio): la sezione la dice già la tab bar. Il corsivo `accentText` sull'ultima parola (`accent`) è la firma del brand: solo dove la frase la regge ("Cosa ti *manca*", "Rivedi la *scheda*"), non su ogni titolo. Nome esercizio in Sessione: `headlineLarge`. Nome in card: `titleMedium`. Dati secondari: `bodySmall` in `onSurfaceVariant`.
Testo d'accento su fondo chiaro: sempre `extras.accentText`, mai `colorScheme.primary` (Ember sul chiaro è 2,9:1).

## Forme e spaziatura
Card di vetro `shapes.medium` (22), card principali `shapes.large` (24), righe serie e cornici `shapes.small` (16), bottom sheet `shapes.extraLarge` (32); bottoni, chip, ricerca e tab bar `PillShape`.
Spaziatura da `Spacing.*` (4/8 dp), margine laterale `Spacing.lg` (16). Misure solo da `Size.*` (bottone `buttonHeight` 52, bottone tondo `iconButton` 44, orb `orb`/`orbSmall`/`orbLarge`, grafici `chartHeight`, ecc.). Le schermate con tab bar riservano `Size.tabBarHeight` (96) in fondo come `contentPadding` di una `LazyColumn`: ogni schermata scorre.
Icone: solo `PlateauIcons` (`ui/icons/PlateauIcons.kt`), al tratto da 2 dp con estremi arrotondati come nel brand. Niente icone Material piene e niente emoji.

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
| Cambio tab | La nuova tab arriva e si posa come il masso: sale di poco, cresce da 0.97 a 1 e dissolve, sovrapposta alla vecchia che svanisce. Mai un vuoto tra le due; dietro c'è sempre `GlowBackdrop`, quindi niente lampi bianchi. | `Motion.tabEnter` / `tabExit` (uscita 150 ms, entrata 250–350 ms, nessun ritardo) |
| Tab bar, voce selezionata | **L'orb rotola** da una voce all'altra: una sola pallina (la stessa sfumatura del logo) che durante il tragitto si allunga nella direzione del moto, si schiaccia un poco e si posa con una molla; la luce sull'orb scivola col movimento. | molla damping 0.72, stiffness medium-low; allungamento = velocità / 900 dp/s, max +45% |
| Tab bar, icona attiva | Ogni icona ha il suo gesto (560 ms, `Easing.standard`): **Oggi** due saltelli · **Sessione** il manubrio oscilla · **Schede** la pagina gira su se stessa · **Scopri** la lente fa un giro e si ingrandisce · **Progressi** la freccia scatta in diagonale verso l'alto · **Foto** l'otturatore si chiude e si riapre. | `tabIconMotion()` in `BottomNavBar.kt` |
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
| Nuovo record | Gli aloni dello sfondo fanno un solo respiro (alpha +40% e ritorno); il numero conta fino al valore; vibrazione lunga. Niente coriandoli. | `rememberBreath()` → `GlowBackdrop(breath = …)`; in Sessione quando l'e1RM della serie supera il migliore (riga "Nuovo record" in `progressText` nella card del recupero) |
| **Barra di progresso** (sessione, programma, obiettivi) | La traccia si riempie con la sfumatura Alba; in punta c'è il masso che **rotola**: ruota esattamente di quanto ha percorso (un segno bianco sulla superficie rende visibile la rotazione). Alla prima apparizione cresce da 0. Se il valore cala torna indietro più in fretta. Al 100% il masso fa un pop e manda un anello di luce. | crescita `extraLong` decelerate · calo `medium` accelerate · arrivo `extraLong` |
| Anelli della settimana (Home) | Alla prima apparizione si disegnano da zero, uno dopo l'altro. Non si ripete se torni sulla tab. | `extraLong`, ritardo 40 ms per anello |
| Lista che appare (schede, esercizi, risultati) | Gli elementi salgono di 8 dp con dissolvenza, in sequenza; sequenza solo per i primi 6, solo la prima volta (non si ripete tornando sulla tab). Il catalogo filtrato si allunga o accorcia con `settle()`. | `Modifier.staggerIn(i)`, `animateContentSize(settle())` |
| Caricamento | Riquadri scheletro con un riflesso sfumato che scorre ogni 1.2 s. Niente spinner. | `SkeletonList(rows)` (Schede e Scopri), `Easing.linear` |
| Errore di inserimento | Il campo oscilla 3 volte di 4 dp, il bordo diventa errore con icona; vibrazione di rifiuto. Negli stepper scatta premendo − o + oltre il limite (`canMinus`/`canPlus`). | `rememberShake()` + `Modifier.shake()`, 300 ms totali, `HapticFeedbackConstants.REJECT` |
| Elimina serie (scorrimento) | La riga segue il dito; oltre il 40% compare l'icona cestino e la riga esce a sinistra; le altre si ricompattano. Snackbar "Serie eliminata · Annulla". | uscita `exit(medium)`, ricompattamento `settle()` |
| Snackbar | Sale dal basso sopra la tab bar, resta 4 s. | `riseIn` / `sinkOut` |
| Splash | L'orb rotola su per il pendio e si posa sull'altopiano, poi dissolve sulla Home; una volta per avvio, dopo lo splash di sistema. Il masso ruota di quanto ha percorso (segno chiaro sulla superficie). | `SplashOverlay` (`Splash.kt`): `extraLong` decelerate, uscita `exit(medium)` |
| Aloni dello sfondo | Fermi. Si muovono solo per il record. | - |
| Controlli sopra la fotocamera | Ogni controllo (inquadratura, distanza, luce, esposizione, ombre) è un cerchio di vetro con il simbolo e un distintivo di stato: verde con spunta = ok, diamante Ember con ! = da migliorare, rosso con × = da sistemare. Il tocco apre un fumetto (cosa misura, valore, consiglio) che si chiude da solo dopo 4 s o toccando fuori. Sopra, una pillola dice la cosa più importante da fare. | `CheckOverlay`, `CheckHeadline` (`ui/photo/capture/CheckOverlay.kt`), testi in `CheckAdvice` |
| Modi di scatto | Manuale · Tutto a posto · Con la mano, in una `SegmentedPill`; la scelta resta per le foto successive. "Tutto a posto": dopo 1 s con tutti i controlli ok parte il conto. "Con la mano": il palmo aperto verso la fotocamera avvia il conto. "Scatta" scatta subito in ogni modo. | `ShutterMode`, `ShutterModeStore` |
| Conto alla rovescia dello scatto | Numero enorme (5 → 1) in un riquadro di vetro al centro dell'anteprima, un bip a ogni secondo e un suono diverso allo scatto. Un controllo che diventa rosso lo mette in pausa con il motivo; toccare l'anteprima lo annulla. | `NumberCountdown`, `CountdownBeeper` |
| Galleria e foto aperta | "Tutte le foto" apre la griglia per mese (filtro per posa); una miniatura apre la foto a schermo intero, si scorre tra le foto. Sostituisci (scatto nuovo o dalla galleria del telefono) ed Elimina, con conferma "Non si può annullare". | `Motion.pushEnter` / `pushExit`, `HorizontalPager` |
| Rotella tipo sveglia | Si scorre e si ferma su una riga; quella al centro è grande, le altre più piccole e sbiadite; vibrazione leggera a ogni valore. Toccare una riga vicina la porta al centro. Con TalkBack è un cursore. | `WheelPicker`, `HapticFeedbackType.TextHandleMove` |

### Movimento ridotto
Se `rememberReducedMotion()` è vero (animazioni di sistema disattivate): niente scale, rimbalzi, sequenze e rotolamenti; ogni transizione diventa una dissolvenza da 150 ms o meno. Vibrazioni e cambi di colore restano, perché portano informazione.

## Componenti
- `PlateauMark`: logo "Masso in quota" (altopiano + orb sfumata), per header e splash. Da 16 dp in su. `plateauColor` e `orbColors` sovrascrivibili.
- `GlowBackdrop(mood, breath)`: sfondo di ogni schermata principale, con i tre aloni composti secondo `GlowMood`; `breath` (0..1) li alza per un momento, solo per il nuovo record.
- `BottomNavBar`: pillola di vetro flottante, una voce per cerchio senza etichetta; inattive = cerchio `glassChip`, attiva = l'orb che rotola sotto l'icona `onPrimary`. È una sola, dentro `AppNavHost` sopra il `NavHost` (non nelle schermate), così l'orb sa da dove parte; si nasconde sulle schermate figlie. Sotto c'è `TabBarScrim`: lo sfondo sale da trasparente a pieno, così le liste sfumano prima delle icone (usalo anche dietro un bottone primario fisso).
- `PlateauProgressBar`: avanzamento con il masso che rotola in punta. Usala per ogni progresso lineare (serie della sessione, settimane del programma, obiettivi).
- `PlateauButton`: azione principale, pillola piena con bagliore; al massimo una per schermata. `PlateauSecondaryButton`: pillola di vetro con bordo Ember per azioni secondarie.
- `MuscleChip`: gruppo muscolare, filtro o stato. `emphasized` = accento al 20% + `accentText` (mai Ember pieno); con `onClick` diventa un filtro con area di tocco da 48 dp.
- `GlassCard`, `CircleIconButton`, `ScreenHeader`, `SectionLabel`, `SearchPill`, `SegmentedPill` (`Glass.kt`): superfici e controlli di vetro.
- `OrbIcon`, `ProfileAvatar`, `muscleIcon()`/`muscleName()` (`Orb.kt`): icona bianca dentro l'orb, tre toni (`Ember`, `Dusk`, `Fresh`).
- `MetricCard`, `StatPill`, `RollingNumber`, `MuscleCarousel`, `MiniBar`, `EmptyState` (`Metrics.kt`). `EmptyState` sostituisce ogni emoji negli stati vuoti. `StatPill(positive = true)` è un velo verde con testo `progressText`, mai una pillola scura che pesa più del numero. `MiniBar(reached = true)` è piena di `progressText` (target raggiunto), altrimenti sfumatura Alba (manca ancora); il valore è sempre scritto accanto.
- `Sparkline`, `TrendChart`, `VolumeBars` (con `onSelect` si tocca o si scorre: barra scelta piena, le altre tenui), `WeekRings`, `RestTimerRing` (`Charts.kt`). `TrendChart` è il grafico grande da esplorare col dito: trascina o tocca per scegliere un punto, il valore sopra cambia con `RollingNumber`.: grafici su Canvas con le animazioni di "Movimento".
- `SetRow`, `ValueStepper`, `FilterSheet` (`SetRow.kt`): righe serie con check a pop, correzione kg/reps, pannello dal basso.
- `ChoiceTile`, `LevelTiles`, `MultiChoiceChips`, `MiniChoices`, `BigStepper`, `ReliabilityDot` (`Choice.kt`): scelte distinguibili con forma e colore insieme. Voce scelta = bordo continuo, velo colorato e spunta; le altre = bordo tratteggiato e vuote. Livello = barrette crescenti (lilla se scelto), attrezzi = verdi con spunta. `ReliabilityDot` è l'affidabilità compatta (pallino + numero, stesse soglie di `ReliabilityLabel`).
- `ExerciseSummaryRow`, `PrescriptionSheet`, `CatalogPickerSheet` (`ui/plans/ExerciseRows.kt`): la lista si legge, il foglio si modifica. Riga = orb del muscolo · nome su tutta la riga · "muscolo · attrezzo" e "4 × 6–10 · 2:00" in `NumberSmall`; `RoleTag` Principale/Complementare quando serve. Il foglio ha quattro livelli: risultato in grande, serie e intervallo di ripetizioni, dettagli (recupero), azioni.
- `ActiveWorkoutBar` (`ActiveWorkoutBar.kt`): barra "Allenamento in corso" sopra la tab bar quando c'è una seduta aperta (orb del muscolo, "giorno · N di M", esercizio, recupero che scende in `NumberSmall` o "In corso"); tocco → Sessione. `PlateauConfirmDialog`: testo, azione sicura piena (`PlateauButton`) e azione distruttiva in `error` sotto.
- `PlateauSwitch` (`PlateauSwitch.kt`): interruttore acceso/spento, binario `primary` quando acceso e `surfaceVariant` quando spento. Va in una riga tutta toccabile (`toggleable`, `Role.Switch`) con titolo e didascalia a sinistra.
- `WheelPicker`, `TimeWheels`, `BirthYearWheel` (`WheelPicker.kt`): rotella tipo sveglia, 5 righe da `Size.wheelRow`, valore centrale in `NumberWheel` su una fascia `glassChip`. Ore e minuti sono ciclici (i minuti vanno di 5 in 5); l'anno di nascita parte da quello salvato o da 30 anni fa. Si usa per ogni orario e per l'anno: mai un campo in cui scrivere un tempo.
- `CheckOverlay`, `CheckHeadline` (`ui/photo/capture/CheckOverlay.kt`): controlli dello scatto sopra l'anteprima a schermo intero, cerchi da `Size.checkChip` con distintivo `Size.statusBadge`, fumetto largo al massimo `Size.tooltipWidth`. Lo stato si legge da forma e simbolo, non solo dal colore.
- `PhotoGalleryScreen`, `PhotoViewerScreen` (`ui/photo/gallery/`): galleria per mese con filtro di posa e foto a schermo intero con Sostituisci ed Elimina (`PlateauSecondaryButton`, nessun bottone primario).
- `GoalToggle`: obiettivo Volume/Definizione come `SegmentedPill` (mantenimento = nessuna voce scelta). In Progressi sotto l'intestazione.
- `Stepper`: valore con − e + (serie, ripetizioni, carico a passi di 2,5 kg, recupero), bersagli da 44 dp e numero in `NumberLarge`. Usato dal generatore e dall'editor con esercizi; nelle schermate nuove preferisci `ValueStepper`.
- `StepIndicator` e `StepErrorCard`: ogni processo a passi (generatore) mostra gli step; quelli già raggiunti si toccano per tornarci. Un errore si mostra dove va corretto (sotto il campo o nel giorno) oppure con un tasto che porta allo step da correggere.
- Grafici di Progressi della prima versione (`ui/progress/chart/`: `E1RMChart`, `VolumeChart`, `CompletionRing`): restano disponibili con i token `chart*` e `ring*`; la schermata attuale usa `TrendChart`, `VolumeBars` e `MiniBar`.
Prima di creare un componente nuovo, controlla se uno esistente basta. I nuovi componenti vanno in `ui/components/` con un `@Preview` scuro e uno chiaro.

## Schermate di riferimento
Riferimento visivo: [design/design-review.html](design/design-review.html) (prima/dopo di ogni schermata).
- **Tab bar a 5 voci:** Oggi, Schede, Progressi, Foto, Profilo (icona `PlateauIcons.User`). Il profilo è solo nella tab bar, non nelle intestazioni. Scopri è una schermata figlia (tasto indietro in alto, niente tab bar) che si apre dalla card "Scopri esercizi" in Schede o da "Allena in Scopri" in Foto. La Sessione non è una tab: si apre a tutto schermo (transizione push, tab bar nascosta). Con una seduta aperta le schermate con tab bar aggiungono `Size.workoutBarInset` (72) in fondo, così la barra "Allenamento in corso" non copre l'ultimo elemento.
- Ogni tab ha un protagonista diverso (stessi token, peso diverso): Oggi il carosello del giorno o il prossimo allenamento, Schede la timeline dei giorni, Scopri il carosello dei consigliati, Progressi il `TrendChart` dell'e1RM, Foto il confronto prima/dopo. Le liste lunghe sono righe dentro un solo vetro, non una card per voce.
- **Oggi:** spazio dell'avatar (resta vuoto: la data sta al centro), data, "+" · `WeekRings` con la didascalia "Ogni anello si riempie con il volume fatto quel giorno" · frase serif · `MuscleCarousel` · riepilogo in `accentText` · `PlateauButton` "Inizia allenamento" · `MetricCard` dell'ultimo record. Riposo: `EmptyState` più la card del prossimo allenamento (giorno, nome, muscoli in orb, durata; tocca per aprirlo). Nessuna scheda: `EmptyState`.
- **Sessione:** indietro · "Esercizio N di M" · altro; titolo `headlineLarge`; `MuscleChip`; `PlateauProgressBar` della sessione; "Ultima volta" in una riga; `SetRow` (completate, corrente, prossime); `ValueStepper` kg e reps; card con `RestTimerRing` ed e1RM; `PlateauButton` "Completa serie N" in fondo.
- **Sessione in sottofondo:** indietro non chiude la seduta (senza serie la scarta); notifica fissa con conto alla rovescia e "Salta recupero", vibrazione a fine recupero anche a schermo spento. "Termina" con serie mancanti chiede conferma; "Inizia" su un altro giorno con una seduta aperta chiede se terminarla.
- **Schede:** `ScreenHeader` con "+" (pannello `FilterSheet` con le quattro strade: vuota, con gli esercizi, generata, importata da file o testo), bozze da rivedere in cima (rotazione automatica: esercizi vecchio → nuovo, Attiva/Scarta), chip di stato, giorni come timeline in una `GlassCard` (linea che li collega, orb più grande sul giorno di oggi; un giorno vuoto mostra "Aggiungi esercizi" e apre l'editor), card "Scopri esercizi" dopo i giorni (orb con la lente, "N esercizi · M consigliati per te", chevron), archivio in `MetricCard`. Gli errori dicono cosa correggere con i nomi ("Push A non ha esercizi: aggiungine almeno uno", "Rematore: le ripetizioni minime (12) superano le massime (8)"): bordo `error` sulla card del giorno, esercizio in `error`, la lista scorre al primo. Il generatore senza esercizi per un gruppo propone "Aggiungi <attrezzo>" (`PlateauSecondaryButton`) e "Togli <gruppo>" e rigenera; l'importazione elenca gli avvisi ("Riga N: «…» non riconosciuta"; "<esercizio>: usati valori predefiniti …", tocco → giorno dell'esercizio).
- **Scopri:** `SearchPill` con filtri (`FilterSheet`), riga di `MuscleChip` che esce fino al bordo, consigliati in un carosello orizzontale (un esercizio per muscolo, ordinati per serie mancanti, il deficit in `NumberLarge` `accentText`), catalogo come righe in un solo vetro.
- **Progressi:** filtro esercizio in `FilterSheet`, e1RM in `TrendChart` grande in cima, card volume con `StatPill` e `VolumeBars` interattivo (tocca o scorri una barra: valore, "settimana del …" e confronto con la media delle altre settimane; ogni barra ha la sua descrizione per TalkBack), stati vuoti a parole al posto di "0 kg" e delle barre a 0%, card del completamento settimanale (settimana, esercizio, muscolo con `MiniBar`), record recenti come righe in un solo vetro ("Nuovo record" in `progressText`), doppia progressione dai dati reali, `GoalToggle` in alto.
- **Foto:** confronto prima/dopo compatto con le date sotto (tocca per confrontare, tieni premuto per eliminare) e la pillola "Condizioni N/M"; riepilogo in tre numeri; tre schede (Muscoli in griglia 2 × 3, Proporzioni, Corpo con grasso, FFMI e calorie reali); toccando una regione sale il dettaglio con "Allena in Scopri". Affidabilità sempre accanto al valore con `ReliabilityDot`, spiegata una volta nella "i". `PlateauButton` "Scatta foto guidata" fisso sopra la tab bar.
- **Profilo:** card "Tu" e "Allenamento", poi "Promemoria" (`RemindersCard`): interruttore dei promemoria, orario del mattino, interruttore e orario del richiamo serale (il richiamo arriva solo se oggi non c'è una seduta). Orari in un `FilterSheet` con `TimePicker` 24 h; la sera resta sempre dopo il mattino. Righe di stato: "Notifiche bloccate" in `error` con "Apri" (impostazioni di sistema), scheda senza giorni della settimana. Un solo `PlateauButton` ("Inizia" al primo avvio, a tutto schermo; "Salva" nella tab, con "Profilo salvato" in `progressText` dopo il salvataggio).

## Da non fare
- Colori, dimensioni di testo o raggi scritti a mano nelle schermate.
- Più di un bottone Ember per schermata.
- Rosso/verde come unica differenza tra due stati: aggiungi sempre icona o testo.
- Animazioni oltre 500 ms (salvo `Duration.count`), rimbalzi fuori dalle conferme, transizioni che bloccano l'inserimento di una serie.
- Gradienti fuori da `GlowBackdrop`, dall'orb, dai grafici del brand e da `TabBarScrim`; ombre grigie pesanti; emoji nell'interfaccia.
- Bottoni o card Ember pieni dentro altre card Ember; Ember come colore del testo sul chiaro.
- Fotografie come sfondo o decorazione: solo grafiche.

## Icona dell'app
`mipmap-anydpi-v26/ic_launcher*.xml` (adattiva: sfondo `ic_launcher_background_glow` con aloni Alba, marchio bianco con orb sfumata, livello monocromatico per le icone tematiche).
L'icona da 512 px per il Play Store va esportata dalla tavola "Logo" del riferimento visivo.
