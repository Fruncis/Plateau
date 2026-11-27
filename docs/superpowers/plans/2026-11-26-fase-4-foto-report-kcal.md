# Fase 4: foto guidate, report con overlay, kcal adattivi. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** L'utente scatta foto guidate (stessa posa, distanza e luce della precedente), l'app le confronta con la foto cronologicamente precedente e mostra un report con overlay per regione (variazione stimata con margine, parti carenti) e un obiettivo calorico calcolato dai dati, rispettando l'obiettivo Volume/Definizione.

**Architecture:** Tutto on-device. La logica di calcolo (kcal, qualità, metriche per regione, confronto, parti carenti) è codice Kotlin puro e testabile in JVM; ML Kit e CameraX stanno dietro interfacce (`BodyAnalyzer`, `CameraController`) così i test usano doppi fittizi. Le foto restano nello storage privato dell'app, escluse dal backup. Nessun servizio cloud in questa fase.

**Tech Stack:** CameraX (già in dipendenze), ML Kit Pose Detection e Selfie Segmentation (versioni *bundled*, quindi offline), `kotlinx-coroutines-play-services` (per `Task.await()`), Room, DataStore, Jetpack Compose Material3, Coil, JUnit4, Robolectric.

**Spec:** `README.md` (sezione Roadmap, Fase 4); ADR-003 (analisi delle foto) dell'architettura di Plateau; `Plateau-diagnostica-build.md` per i vincoli emersi dalla build. **Dipendenza:** il Task 5 della Fase 3 (`GoalType`, `GoalRepository`, `GoalToggle`) deve essere completato.

## Global Constraints

- **Cancello di compilazione.** Ogni task termina con `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` verdi prima del commit (il codice delle fasi 1-2 non era mai stato compilato, vedi diagnostica).
- **Hilt, date, serializzazione, stub puliti, UI:** stessi vincoli della Fase 3 (`javax.inject.Singleton`, `::class` senza `.java`, `@HiltViewModel`, `java.time`, niente `Map<String, Any>`, `grep NonExistentClass` vuoto, solo token del tema e nessuno stato solo-colore).
- **Privacy.** Le foto sono dati sensibili: salvate solo in `filesDir/photos/` (storage privato), mai in galleria, mai nel backup Android, mai esposte da `FileProvider`; elaborazione solo on-device; eliminazione completa disponibile dalle impostazioni della schermata Foto.
- **Stime, non misure.** Ogni variazione percentuale è mostrata con un margine (`+3,0% ±1,0`) e un livello di confidenza; nessuna percentuale senza margine. Ogni cifra kcal è accompagnata dall'avviso "Stima indicativa, non è un consiglio medico".
- **Le kcal sono globali.** Nessun testo associa kcal a una singola parte del corpo: per le zone carenti il consiglio è sempre di allenamento (serie ed esercizi).
- **ML Kit fuori dal thread principale** e dietro interfaccia; versioni librerie verificate su Maven/Google ML Kit prima di aggiungerle.
- **Room.** Nessun cambio di schema previsto. Se serve: `version = 2`, `exportSchema = true`, `Migration(1, 2)`; `fallbackToDestructiveMigration()` va rimosso prima del primo rilascio (cancellerebbe foto e log).
- **Soglie da calibrare.** Le soglie numeriche (luce, inquadratura, qualità minima, pavimenti kcal, tassi di variazione del peso) sono decisioni di questo piano, raccolte in costanti con nome in un solo file (`domain/service/PhotoThresholds.kt`, `NutritionThresholds.kt`) per poterle regolare senza toccare la logica. I pavimenti calorici e le soglie di salute vanno validati da un professionista prima della pubblicazione.

## Review Focus

1. **Foto non valide**: nessuna persona, più persone, corpo tagliato. L'app spiega il motivo e non salva un'analisi. Test: `noPerson_emitsError_andSavesNoAnalysis`, `multiplePeople_emitsError` (Task 12), `countBlobs_*` (Task 7).
2. **Poca luce o controluce, o inquadratura diversa dalla foto precedente**: qualità sotto soglia, nessuna percentuale mostrata. Test: `darkPhoto_scoreBelowThreshold` (Task 5), `lowQuality_returnsUnavailable` (Task 9).
3. **Prima foto, o posa diversa dalla precedente**: niente confronto, la foto viene salvata come riferimento. Test: `noPrevious_returnsUnavailable`, `differentPose_returnsUnavailable` (Task 9), `firstPhoto_savesAsReference_noComparison` (Task 12).
4. **Dati personali mancanti o a rischio**: peso assente, minore di 18 anni, BMI basso con obiettivo Definizione, profilo incompleto. Nessun numero kcal, messaggio chiaro. Test: `age17_isBlocked`, `lowBmiCut_isBlocked`, `missingWeight_needsWeight`, `floorApplies` (Task 2).
5. **Privacy delle foto**: backup, `FileProvider`, permessi superflui, eliminazione. Test: `save_writesInsideFilesDirPhotos`, `deleteAll_removesFilesAndRows` (Task 4); verifica del manifest unito (Task 0).

---

### Task 0: Prerequisiti, dipendenze e pulizia del manifest

**Files:**
- Modify: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/file_paths.xml`
- Create: `app/src/main/res/xml/data_extraction_rules.xml`

**Interfaces:**
- Produces: dipendenze ML Kit e `kotlinx-coroutines-play-services`; manifest con soli permessi necessari; foto escluse dal backup.

- [ ] **Step 1: Verificare il prerequisito** `GoalType` e `GoalRepository` (Fase 3, Task 5) e la build verde: `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`.
- [ ] **Step 2: Aggiungere le dipendenze** (sotto il commento "ML Kit" oggi vuoto): `com.google.mlkit:pose-detection` e `com.google.mlkit:segmentation-selfie` (modelli inclusi nell'app, funzionano offline) più `org.jetbrains.kotlinx:kotlinx-coroutines-play-services`. Non usare Subject Segmentation: dipende da Google Play Services e scarica il modello a runtime. Versioni da verificare.
- [ ] **Step 3: Pulire il manifest.** Rimuovere `READ_MEDIA_IMAGES`, `READ_MEDIA_VISUAL_USER_SELECTED`, `FOREGROUND_SERVICE` e `FOREGROUND_SERVICE_CAMERA` (la fotocamera in primo piano con CameraX non li richiede e la galleria non è usata); tenere `CAMERA`; aggiungere `<uses-feature android:name="android.hardware.camera" android:required="false"/>`.
- [ ] **Step 4: Escludere `photos/` dal backup** in `backup_rules.xml` (`<exclude domain="file" path="photos/"/>`) e in `data_extraction_rules.xml` (sezioni `cloud-backup` e `device-transfer`), collegando il secondo file con `android:dataExtractionRules` nel manifest. Verificare che `file_paths.xml` non esponga `filesDir/photos`.
- [ ] **Step 5: Run** `./gradlew :app:assembleDebug` e controllare il manifest unito: `find app/build/intermediates -name AndroidManifest.xml -path "*merged_manifests/debug*" | xargs grep -c "READ_MEDIA\|FOREGROUND_SERVICE"`. Expected: `0`.
- [ ] **Step 6: Commit** `git commit -m "chore: dipendenze ML Kit, manifest minimo e foto fuori dal backup"`

---

### Task 1: NutritionAdvisor (calcolo delle kcal)

**Files:**
- Create: `domain/service/NutritionAdvisor.kt`, `domain/service/NutritionThresholds.kt`
- Test: `domain/service/NutritionAdvisorTest.kt`

**Interfaces:**
- Consumes: `GoalType`, `KcalTarget` (esistente in `domain/model/PhotoMetrics.kt`).
- Produces: `object NutritionAdvisor { fun bmr(sex: String, weightKg: Double, heightCm: Double, age: Int): Double; fun activityFactor(sessionsPerWeek: Double): Double; fun target(sex: String, weightKg: Double, heightCm: Double, age: Int, sessionsPerWeek: Double, goal: GoalType, adjustmentKcal: Int = 0): KcalTarget }`

- [ ] **Step 1: Write the failing tests** (valori calcolati a mano):
  - `bmr_male30_80kg_180cm_is1780`: 10·80 + 6,25·180 − 5·30 + 5.
  - `bmr_female25_60kg_165cm_is1345_25`: 10·60 + 6,25·165 − 5·25 − 161.
  - `activityFactor_table`: <1 → 1,2; 1 ≤ s < 3 → 1,375; 3 ≤ s < 5 → 1,55; 5 ≤ s < 7 → 1,725; ≥7 → 1,9.
  - `tdee_male_3sessions_is2759`: 1780 × 1,55.
  - `cut_target_is2345_15`: deficit = clamp(15% del TDEE, 300, 500) = 413,85.
  - `bulk_target_is2965_925`: surplus = clamp(7,5% del TDEE, 200, 300) = 206,925.
  - `maintenance_target_equalsTdee`.
  - `adjustmentKcal_isAddedToTarget`.
  - `proteinPerKg`: BULK 1,8, CUT 2,2, MAINTENANCE 1,8 (dentro l'intervallo 1,6-2,2 dell'ADR); per 80 kg in CUT = 176 g.
  - `macros_sumToTarget`: `|proteine·4 + carboidrati·4 + grassi·9 − targetKcal| < 1` con grassi = 25% delle kcal e carboidrati = resto.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*NutritionAdvisorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** con formula di Mifflin-St Jeor (+5 per M, −161 per F), fattori di attività tipo Harris-Benedict, limiti e percentuali in `NutritionThresholds`. `KcalTarget.goalType = goal.name`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: calcolo kcal con Mifflin-St Jeor e TDEE"`

---

### Task 2: NutritionGuard (protezioni)

**Files:**
- Create: `domain/service/NutritionGuard.kt`
- Test: `domain/service/NutritionGuardTest.kt`

**Interfaces:**
- Consumes: `NutritionAdvisor.target`, `UserProfile`, `GoalType`, `KcalTarget`.
- Produces: `enum class BlockReason { UNDER_18, LOW_BMI_FOR_CUT, MISSING_PROFILE }`; `sealed interface KcalAdvice { data class Allowed(val target: KcalTarget) : KcalAdvice; data class Blocked(val reason: BlockReason) : KcalAdvice; data object NeedsWeight : KcalAdvice }`; `object NutritionGuard { fun advise(profile: UserProfile?, weightKg: Double?, sessionsPerWeek: Double, goal: GoalType, adjustmentKcal: Int, today: LocalDate): KcalAdvice }`

- [ ] **Step 1: Write the failing tests:**
  - `missingProfile_isBlocked` (`MISSING_PROFILE`).
  - `age17_isBlocked_forEveryGoal` (`UNDER_18`; età = anno di `today` − `birthYear`).
  - `missingWeight_needsWeight`.
  - `lowBmiCut_isBlocked`: BMI < 18,5 con `CUT` → `LOW_BMI_FOR_CUT`; stesso profilo con `BULK` → `Allowed`.
  - `floorApplies`: donna 25 anni, 50 kg, 155 cm, 0 sedute, `CUT`: TDEE 1419,3; deficit 300 → 1119,3; il pavimento di 1200 kcal porta il target a 1200.
  - `floors_are1500Male_1200Female`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*NutritionGuardTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Ordine dei controlli: profilo → età → peso → BMI (solo `CUT`) → calcolo → pavimento (1500 kcal maschi, 1200 femmine, in `NutritionThresholds`, da validare).
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: protezioni sui consigli calorici"`

---

### Task 3: Trend del peso e correzione adattiva

**Files:**
- Create: `domain/service/WeightTrend.kt`, `domain/service/AdaptiveKcal.kt`, `data/repository/KcalAdjustmentStore.kt`
- Test: `domain/service/WeightTrendTest.kt`, `domain/service/AdaptiveKcalTest.kt`

**Interfaces:**
- Consumes: `BodyMetric` (`date` è l'inizio giorno in millisecondi), `GoalType`.
- Produces: `object WeightTrend { fun movingAverage7(metrics: List<BodyMetric>, today: LocalDate): Double?; fun weeklyChangePercent(metrics: List<BodyMetric>, today: LocalDate): Double? }`; `object AdaptiveKcal { fun nextAdjustment(goal: GoalType, weeklyChangePercent: Double?, currentAdjustment: Int): Int }`; `class KcalAdjustmentStore @Inject constructor(dataStore: DataStore<Preferences>) { suspend fun get(): Int; suspend fun applyIfDue(goal: GoalType, weeklyChangePercent: Double?, today: LocalDate): Int }` (al massimo un aggiustamento ogni 7 giorni).

- [ ] **Step 1: Write the failing tests:**
  - `movingAverage7_averagesLast7Days`, `movingAverage7_lessThan3Points_isNull`, `weeklyChangePercent_comparesLast7WithPrevious7`, `weeklyChangePercent_missingWindow_isNull`.
  - `AdaptiveKcal`: BULK +0,1%/sett. → +100; BULK +0,6% → −100; BULK +0,35% (dentro 0,25-0,5%) → invariato; CUT −0,2% → −100; CUT −1,4% → +100; CUT −0,7% → invariato; MAINTENANCE → invariato; `null` → invariato; il totale resta nell'intervallo ±300.
  - `applyIfDue_secondCallWithin7Days_isNoOp`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*WeightTrendTest" --tests "*AdaptiveKcalTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Intervalli attesi (in `NutritionThresholds`, da validare): BULK da +0,25% a +0,5% del peso a settimana; CUT da −1,0% a −0,5%; passo di correzione 100 kcal; la data dell'ultimo aggiustamento sta in DataStore.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: trend del peso e correzione adattiva delle kcal"`

---

### Task 4: PhotoRepository e storage privato

**Files:**
- Create: `data/repository/PhotoRepository.kt`, `domain/model/Pose.kt`
- Modify: `data/local/dao/BodyPhotoDao.kt` (`suspend fun deleteById`, `suspend fun deleteAll`, `suspend fun getAllOnce()`)
- Test: `data/repository/PhotoRepositoryTest.kt` (Robolectric)

**Interfaces:**
- Consumes: `BodyPhoto`, `BodyPhotoDao`, `PhotoAnalysisDao`, `GoalType`.
- Produces: `enum class Pose(val key: String) { FRONT("front"), SIDE("side"), BACK("back") }`; `class PhotoRepository @Inject constructor(@ApplicationContext context: Context, photoDao: BodyPhotoDao, analysisDao: PhotoAnalysisDao) { suspend fun save(jpeg: ByteArray, pose: Pose, quality: Double, goal: GoalType, now: Long): BodyPhoto; suspend fun delete(id: String); suspend fun deleteAll(); fun latestByPose(pose: Pose): Flow<BodyPhoto?> }`

- [ ] **Step 1: Write the failing tests:**
  - `save_writesInsideFilesDirPhotos` (il percorso inizia con `context.filesDir/photos/`, non con lo storage esterno).
  - `save_storesGoalAtCapture_andPoseKey`.
  - `save_whenFileWriteFails_leavesNoOrphanRow`.
  - `delete_removesFile_andAnalysisRows` (cascata già prevista da `PhotoAnalysis`).
  - `deleteAll_removesFilesAndRows`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PhotoRepositoryTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Scrivere il JPEG con nome `UUID.jpg` in `filesDir/photos/` prima di inserire la riga; se la scrittura fallisce non si inserisce nulla. Cifratura aggiuntiva: fuori scope (la cifratura del dispositivo e l'esclusione dal backup bastano per la v1; se serve, valutare Keystore/Tink verificando prima lo stato di `androidx.security:security-crypto`, che risulta in via di dismissione).
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: PhotoRepository con storage privato"`

---

### Task 5: Controlli di cattura e qualità della foto

**Files:**
- Create: `domain/service/PhotoThresholds.kt`, `domain/service/CaptureChecks.kt`, `domain/service/PhotoQuality.kt`, `domain/service/CaptureTimer.kt`
- Test: `domain/service/CaptureChecksTest.kt`, `domain/service/PhotoQualityTest.kt`, `domain/service/CaptureTimerTest.kt`

**Interfaces:**
- Produces:
  - `enum class LightingResult { OK, TOO_DARK, TOO_BRIGHT }`; `object LightingChecker { fun evaluate(meanLuma: Double): LightingResult }` (TOO_DARK sotto 70, TOO_BRIGHT sopra 190, su scala 0-255).
  - `enum class FramingResult { OK, TOO_FAR, TOO_CLOSE }`; `object FramingChecker { fun evaluate(bodyHeightFraction: Double, reference: Double? = null): FramingResult }` (senza riferimento: OK tra 0,70 e 0,95; con riferimento: OK entro ±0,05 dalla frazione della foto precedente).
  - `object TiltChecker { fun isLevel(rollDegrees: Double): Boolean }` (|rollio| ≤ 3°); `object TiltSensorMath { fun rollDegrees(gx: Double, gy: Double, gz: Double): Double }`.
  - `object CaptureTimer { fun countdown(seconds: Int = 10): Flow<Int> }` (emette da 10 a 0, uno al secondo).
  - `object PhotoQuality { const val COMPARISON_MIN_QUALITY = 0.6; fun score(lighting: LightingResult, framing: FramingResult, isLevel: Boolean, poseConfidence: Double): Double }`

- [ ] **Step 1: Write the failing tests:**
  - `lighting_thresholds` (69 → TOO_DARK, 70 → OK, 190 → OK, 191 → TOO_BRIGHT).
  - `framing_withoutReference`, `framing_withReference_within005_isOk`.
  - `tilt_within3Degrees_isLevel`, `rollDegrees_fromGravity_flatPortrait_isZero`.
  - `countdown_emits10To0` (con `runTest` e tempo virtuale).
  - `score_allOkAndConfidence09_is0_965`: 0,25 + 0,25 + 0,15 + 0,35 × 0,9.
  - `darkPhoto_scoreBelowThreshold`: con luce non OK il punteggio è limitato a 0,5 (blocco rigido), anche con confidenza alta.
  - `badFraming_scoreBelowThreshold`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*CaptureChecksTest" --tests "*PhotoQualityTest" --tests "*CaptureTimerTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Punteggio = 0,25·luce + 0,25·inquadratura + 0,15·livella + 0,35·confidenza della posa (componenti binarie per luce, inquadratura e livella); se luce o inquadratura non sono OK, `min(punteggio, 0,5)`. I pesi e le soglie stanno in `PhotoThresholds`, da calibrare su foto reali.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: controlli di cattura e punteggio di qualità"`

---

### Task 6: Schermata di cattura guidata (CameraX)

**Files:**
- Create: `ui/photo/capture/CaptureScreen.kt`, `ui/photo/capture/CameraController.kt`, `ui/photo/capture/TiltSensor.kt`
- Modify: `ui/photo/PhotoScreen.kt` (collegamento alla cattura)
- Test: manuale su dispositivo (la parte pura è già coperta dal Task 5)

**Interfaces:**
- Consumes: `CaptureChecks`, `CaptureTimer`, `Pose`, `PhotoRepository.latestByPose`.
- Produces: `interface CameraController { fun bind(lifecycleOwner: LifecycleOwner, previewView: PreviewView, useFrontCamera: Boolean); fun lumaFlow(): Flow<Double>; suspend fun capture(): CapturedImage }`; `data class CapturedImage(val jpeg: ByteArray, val rotationDegrees: Int, val mirrored: Boolean)`.

- [ ] **Step 1: Implementare** `PreviewView` in `AndroidView` con `Preview` + `ImageCapture` + `ImageAnalysis` (luma media dal piano Y). Permesso `CAMERA` richiesto con `rememberLauncherForActivityResult` (nessuna dipendenza Accompanist); se negato in modo permanente, pulsante "Apri impostazioni".
- [ ] **Step 2: Sovrapposizione fantasma** della foto precedente della stessa posa con Coil, trasparenza 35% (decisione di questo piano), indicatori di luce, distanza e livella con testo oltre al colore, selettore posa (frontale, laterale, dorsale), timer da 10 secondi con annullamento.
- [ ] **Step 3: Gestire orientamento e specchio.** Applicare `rotationDegrees` all'immagine salvata; con la fotocamera frontale la preview è speculare ma il JPEG salvato non lo è (`mirrored = false` nel file).
- [ ] **Step 4: Run** `./gradlew :app:assembleDebug` e installare su dispositivo.
- [ ] **Step 5: Verifica manuale** (checklist): permesso negato e negato in modo permanente; rotazione schermo; fotocamera frontale non speculare nel file salvato; poca luce → messaggio; foto precedente → sagoma fantasma visibile; "Indietro" durante il timer lo annulla.
- [ ] **Step 6: Commit** `git commit -m "feat: cattura guidata con CameraX"`

---

### Task 7: Analisi del corpo on-device (adattatori ML Kit)

**Files:**
- Create: `domain/service/BodyAnalyzer.kt` (interfaccia e tipi), `domain/service/BlobCounter.kt`, `data/ml/MlKitBodyAnalyzer.kt`
- Test: `domain/service/BlobCounterTest.kt`; `app/src/androidTest/.../MlKitBodyAnalyzerTest.kt` (fixture proprie)

**Interfaces:**
- Produces:
  - `enum class Landmark { LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST, LEFT_HIP, RIGHT_HIP, LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE }`
  - `class BooleanMask(val width: Int, val height: Int, val data: BooleanArray)`
  - `sealed interface BodyAnalysis { data class Success(val landmarks: Map<Landmark, PointF>, val mask: BooleanMask, val poseConfidence: Double, val bodyHeightFraction: Double) : BodyAnalysis; data object NoPerson : BodyAnalysis; data object MultiplePeople : BodyAnalysis; data object LowConfidence : BodyAnalysis }`
  - `interface BodyAnalyzer { suspend fun analyze(bitmap: Bitmap): BodyAnalysis }`
  - `object BlobCounter { fun countBlobs(mask: BooleanMask, minAreaFraction: Double = 0.05): Int }`

- [ ] **Step 1: Write the failing tests** (JVM): `countBlobs_emptyMask_isZero`; `countBlobs_oneRectangle_isOne`; `countBlobs_twoSeparatedRectangles_isTwo`; `countBlobs_ignoresSpecksBelowMinArea`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*BlobCounterTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** `BlobCounter` (componenti connesse 4-vicini) e `MlKitBodyAnalyzer`: pose detection in modalità single image e selfie segmentation, chiamate con `Task.await()` su `Dispatchers.Default`. Regole: nessuna posa → `NoPerson`; `countBlobs > 1` → `MultiplePeople`; punteggio medio di `inFrameLikelihood` sotto 0,5 o landmark principali mancanti → `LowConfidence`. `bodyHeightFraction` = altezza della maschera / altezza dell'immagine.
- [ ] **Step 4: Run** il comando dello Step 2. Expected: PASS.
- [ ] **Step 5: Test strumentato** con tre fixture scattate da te con consenso (una persona a figura intera, stanza vuota, due persone): `MlKitBodyAnalyzerTest` verifica `Success`, `NoPerson`, `MultiplePeople`. Non usare foto di persone trovate online.
- [ ] **Step 6: Commit** `git commit -m "feat: analisi pose e segmentazione on-device"`

---

### Task 8: RegionMetricsCalculator

**Files:**
- Create: `domain/service/RegionMetricsCalculator.kt`, `domain/model/Region.kt`
- Test: `domain/service/RegionMetricsCalculatorTest.kt` (maschere sintetiche)

**Interfaces:**
- Consumes: `BodyAnalysis.Success`, `Pose`, `BooleanMask`, `Landmark`.
- Produces: `enum class Region { SHOULDERS, CHEST, ARMS, WAIST, THIGHS, CALVES }`; `data class RegionMeasure(val widthRatio: Double)`; `object RegionMetricsCalculator { fun compute(analysis: BodyAnalysis.Success, pose: Pose): Map<Region, RegionMeasure> }`

- [ ] **Step 1: Write the failing tests** con maschere e landmark sintetici:
  - `scaleInvariance`: la stessa figura ingrandita di 1,3 (più vicina alla camera) dà gli stessi rapporti con tolleranza dell'1%.
  - `widerShoulders5Percent_raisesShouldersRatioBy5Percent` (± 1 punto).
  - `missingLandmark_omitsRegion_notNaN`.
  - `zeroTorsoLength_returnsEmptyMap`.
  - `sideAndBackPoses_returnEmptyMap` (v1).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*RegionMetricsCalculatorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Il rapporto = larghezza della silhouette alla riga della regione ÷ lunghezza del busto (punto medio delle spalle → punto medio delle anche). Righe: spalle = riga dei landmark delle spalle; petto = spalle + 25% del busto; vita = spalle + 80% del busto; braccia = punto medio spalla-gomito (larghezza esterna al busto, richiede posa a "A" con braccia leggermente staccate); cosce = punto medio anca-ginocchio; polpacci = punto medio ginocchio-caviglia. **Scelta di questo piano:** la v1 analizza solo la posa frontale; laterale e dorsale vengono scattate, salvate e confrontate a vista con la sagoma fantasma, ma non producono metriche. La "definizione" da texture è fuori scope (proxy troppo debole, vedi ADR-003).
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: metriche per regione normalizzate"`

---

### Task 9: PhotoComparator

**Files:**
- Create: `domain/service/PhotoComparator.kt`
- Modify: `domain/model/PhotoMetrics.kt` (`RegionMetric`: aggiungere `val rangeLow: Double = changePercent` e `val rangeHigh: Double = changePercent`, `val significant: Boolean = true`; i default mantengono la compatibilità con i JSON già salvati)
- Test: `domain/service/PhotoComparatorTest.kt`

**Interfaces:**
- Consumes: `RegionMeasure`, `Region`, `Pose`, `GoalType`, `PhotoComparison`, `RegionMetric`, `PhotoQuality.COMPARISON_MIN_QUALITY`.
- Produces: `data class AnalyzedPhoto(val photoId: String, val pose: Pose, val date: LocalDate, val quality: Double, val measures: Map<Region, RegionMeasure>)`; `enum class UnavailableReason { NO_PREVIOUS, DIFFERENT_POSE, LOW_QUALITY }`; `sealed interface ComparisonResult { data class Available(val comparison: PhotoComparison) : ComparisonResult; data class Unavailable(val reason: UnavailableReason) : ComparisonResult }`; `object PhotoComparator { fun compare(current: AnalyzedPhoto, previous: AnalyzedPhoto?, goal: GoalType): ComparisonResult }`

- [ ] **Step 1: Write the failing tests:**
  - `noPrevious_returnsUnavailable_noPrevious`; `differentPose_returnsUnavailable`; `lowQuality_returnsUnavailable` (una delle due sotto 0,6).
  - `bulk_arms_up4Percent_isPositive_withRangeContaining4`.
  - `cut_waist_down3Percent_isPositive`.
  - `cut_muscleRegion_down0_5Percent_isStillPositive` (mantenimento: tolleranza −1,0 punti).
  - `changeWithinNoise_isNotSignificant`: |variazione| < incertezza → `significant = false`.
  - `uncertainty_isAtLeast1_5Points_andGrowsAsQualityDrops`: incertezza = max(1,5; (1 − qualità minima) × 10).
  - `confidence_isMinOfQualities`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PhotoComparatorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Variazione% = (rapporto attuale ÷ precedente − 1) × 100; intervallo = variazione ± incertezza. `isPositive`: BULK → positivo se la variazione di SHOULDERS/CHEST/ARMS/THIGHS/CALVES è > 0; WAIST positivo se ≤ +1,0; CUT → WAIST positivo se < 0, regioni muscolari positive se ≥ −1,0. `overallChangePercent`: BULK = media delle regioni muscolari; CUT = −(variazione della vita). `modelVersion` da salvare in `PhotoAnalysis`: `"geometry-v1"`; `regionMetrics` = `Json.encodeToString(Map<String, RegionMetric>)`.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: confronto foto con margine di incertezza"`

---

### Task 10: WeakAreaDetector (zone carenti)

**Files:**
- Create: `domain/service/WeakAreaDetector.kt`
- Modify: `data/local/dao/SetLogDao.kt` (query `weeklySetsByMuscle(since)`, già presente dalla Fase 1 Task 4: se esiste, non ricrearla; la query unisce `set_logs` a `exercises` e raggruppa per `primaryMuscleId`; usare i nomi di colonna di `SetLog`), `data/repository/ProgressRepository.kt`
- Test: `domain/service/WeakAreaDetectorTest.kt`

**Interfaces:**
- Consumes: `PhotoComparison`, `VolumeTargets.weeklySets` (Fase 3), `WeakArea` (esistente), `Exercise`, `GoalType`.
- Produces: `object WeakAreaDetector { val REGION_TO_MUSCLES: Map<Region, List<String>>; fun detect(comparison: PhotoComparison, weeklySetsByMuscle: Map<String, Int>, level: Int, planExerciseIds: Set<String>, catalog: List<Exercise>): List<WeakArea> }` con `REGION_TO_MUSCLES`: SHOULDERS → `shoulders, rear_delts`; CHEST → `chest`; ARMS → `biceps, triceps`; THIGHS → `quads, hamstrings`; CALVES → `calves` (vita, glutei e dorso non sono misurabili dalla posa frontale).

- [ ] **Step 1: Write the failing tests:**
  - `laggingAndLowVolume_isFlagged_withMissingSets`.
  - `laggingButVolumeOk_isNotFlagged`.
  - `lowVolumeButGrowingFine_isNotFlagged`.
  - `recommendedExercises_belongToMuscle_andAreNotInPlan` (massimo 3).
  - `suggestion_neverMentionsKcal`.
  - `weeklySetsAreAveragedOverLast4Weeks` (test su `ProgressRepository`).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*WeakAreaDetectorTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Una regione è carente se la sua variazione è inferiore di più di 1,0 punto alla mediana delle regioni muscolari **e** se almeno uno dei gruppi mappati ha serie settimanali sotto l'estremo inferiore di `weeklySets(level)`. `WeakArea.suggestion` = "Aggiungi N serie settimanali per <gruppo>" con N = differenza con l'obiettivo; nessun riferimento alle kcal.
- [ ] **Step 4: Run** lo stesso comando. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: rilevamento zone carenti da foto e volume"`

---

### Task 11: UI del report (overlay e scheda kcal)

**Files:**
- Create: `ui/photo/ReportScreen.kt`, `ui/photo/components/RegionOverlay.kt`, `ui/photo/components/KcalCard.kt`, `ui/photo/ReportFormat.kt`
- Modify: `ui/photo/PhotoScreen.kt` (sostituire i segnaposto delle foto)
- Test: `ui/photo/ReportFormatTest.kt` (JVM), `ui/photo/ReportScreenTest.kt` (Compose, `androidTest`)

**Interfaces:**
- Consumes: `PhotoComparison`, `RegionMetric`, `WeakArea`, `KcalAdvice`, `GoalToggle`, `PlateauTheme.extras`.
- Produces: `object ReportFormat { fun change(changePercent: Double, margin: Double): String }`; `@Composable fun RegionOverlay(imagePath: String, regions: Map<String, RegionMetric>, boxes: Map<String, RectF>)` (le chiavi sono `Region.name`, come in `PhotoComparison.regionMetrics`); `@Composable fun KcalCard(advice: KcalAdvice, onEnterWeight: () -> Unit)`.

- [ ] **Step 1: Write the failing tests:**
  - `change_formatsWithItalianDecimalAndMargin`: `change(3.0, 1.0) == "+3,0% ±1,0"`; `change(-2.4, 1.5) == "−2,4% ±1,5"` (segno meno U+2212).
  - Compose: `overlay_showsTextForEachRegion_notOnlyColor`; `kcalCard_blocked_showsReason_andNoNumbers`; `kcalCard_needsWeight_showsEnterWeightAction`; `kcalCard_allowed_showsDisclaimerNearNumbers`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*ReportFormatTest"`. Expected: FAIL.
- [ ] **Step 3: Implement.** Overlay sulla foto con un riquadro per regione: variazione positiva e significativa = `extras.progress` con trasparenza e freccia ▲; negativa = `colorScheme.primary` con trasparenza e freccia ▼; non significativa = `colorScheme.onSurfaceVariant` e "≈"; ogni riquadro ha l'etichetta testuale ("Spalle +3,0% ±1,0") e una `contentDescription` equivalente. Sotto: chip di confidenza, elenco `WeakArea` con link a Scopri filtrato sul gruppo, `GoalToggle` in testa e `KcalCard` con le tre varianti (`Allowed`, `NeedsWeight`, `Blocked`).
- [ ] **Step 4: Run** il comando dello Step 2 e i test Compose su dispositivo. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: report foto con overlay e scheda kcal"`

---

### Task 12: PhotoViewModel (orchestrazione), consenso e privacy

**Files:**
- Modify: `ui/photo/PhotoViewModel.kt` (oggi 9 righe con un TODO)
- Create: `ui/photo/PhotoUiState.kt`, `data/repository/PhotoConsentStore.kt`, `di/DispatcherModule.kt`, `ui/photo/PrivacySettings.kt`
- Test: `ui/photo/PhotoViewModelTest.kt`

**Interfaces:**
- Consumes: `CameraController`, `BodyAnalyzer`, `RegionMetricsCalculator`, `PhotoQuality`, `PhotoComparator`, `WeakAreaDetector`, `NutritionGuard`, `WeightTrend`, `KcalAdjustmentStore`, `PhotoRepository`, `GoalRepository`, `@DefaultDispatcher CoroutineDispatcher` (qualificatore definito in `DispatcherModule`, così i test iniettano un dispatcher di test).
- Produces: `sealed interface PhotoUiState { data object Idle; data object NeedsConsent; data class Capturing(val pose: Pose); data object Analyzing; data class Report(val comparison: ComparisonResult, val weakAreas: List<WeakArea>, val kcal: KcalAdvice); data class Error(val reason: PhotoError) }`; `enum class PhotoError { NO_PERSON, MULTIPLE_PEOPLE, LOW_CONFIDENCE, LOW_QUALITY, STORAGE, CAMERA }`; `class PhotoConsentStore @Inject constructor(dataStore: DataStore<Preferences>) { val accepted: Flow<Boolean>; suspend fun accept() }`.

- [ ] **Step 1: Write the failing tests** con doppi fittizi:
  - `consentRequired_beforeCapture` (stato `NeedsConsent` finché non si accetta).
  - `noPerson_emitsError_andSavesNoAnalysis`; `multiplePeople_emitsError`.
  - `lowQuality_offersRetake_andSaveAnywayStoresQualityScore_withoutComparison`.
  - `firstPhoto_savesAsReference_noComparison`.
  - `fullFlow_savesPhotoAndAnalysis_withModelVersionGeometryV1`.
  - `kcal_blockedForUnder18_evenWhenReportAvailable`.
  - `deleteAll_clearsPhotosAndResetsState`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests "*PhotoViewModelTest"`. Expected: FAIL.
- [ ] **Step 3: Implement** il ViewModel (`@HiltViewModel`): flusso consenso → cattura → analisi su `@DefaultDispatcher` → qualità → salvataggio → confronto con l'ultima foto della stessa posa → zone carenti → kcal. Schermata di consenso prima del primo uso (cosa viene salvato, dove, come eliminarlo); `PrivacySettings` con "Elimina tutte le foto" e conferma. L'invio a un modello cloud non è implementato.
- [ ] **Step 4: Run** il comando dello Step 2. Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat: orchestrazione foto, consenso e privacy"`

---

### Task 13: Verifica della fase

**Files:**
- Modify: `README.md` (spuntare la Fase 4; correggere "Mifflin-St Jeur" in "Mifflin-St Jeor")

- [ ] **Step 1: Run** `./gradlew clean :app:assembleDebug :app:testDebugUnitTest`. Expected: `BUILD SUCCESSFUL`, nessun test rosso, `grep -rl NonExistentClass app/build/tmp/kapt3/stubs` vuoto (o log KSP senza righe `e:`).
- [ ] **Step 2: Verifica manuale** su almeno due dispositivi (uno con Android 9, minSdk 28, e uno recente): consenso, permesso fotocamera negato e concesso, tre pose, foto con poca luce, foto con due persone, stanza vuota, seconda foto frontale con sagoma fantasma, report con intervalli e zone carenti, scheda kcal con peso presente, assente e profilo minorenne, eliminazione di tutte le foto.
- [ ] **Step 3: Verifica della privacy:** `adb shell dumpsys package com.plateau.app | grep -i backup`; controllare che le foto non compaiano nella galleria né in un backup (`adb backup` o `bmgr`); controllare l'assenza di `READ_MEDIA_*` nel manifest unito.
- [ ] **Step 4: Pubblicazione** (se prevista): compilare la dichiarazione "sicurezza dei dati" di Google Play e l'informativa privacy; i dati su foto e salute rientrano nelle categorie sensibili.
- [ ] **Step 5: Commit** `git commit -m "docs: Fase 4 completata"`

---

## Fuori scope (YAGNI)

- Valutazione qualitativa con modello multimodale cloud e il proxy backend relativo (decisione futura, richiede consenso esplicito e un server).
- Metriche dalle pose laterale e dorsale; stima della "definizione" da texture.
- Importazione di foto dalla galleria.
- Cifratura aggiuntiva dei file foto e `FLAG_SECURE` sulle schermate delle foto (valutare dopo la v1).
- Consigli kcal per singola parte del corpo (non hanno base fisiologica).
