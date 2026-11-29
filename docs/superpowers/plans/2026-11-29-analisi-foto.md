# Piano: analisi delle foto del corpo con affidabilità %

**Spec:** `docs/adr/ADR-002-analisi-foto-corpo.md` (autorità vincolante). Requisiti dell'utente, testuali:

- Sviluppo e definizione: stima visiva di spalle, petto, braccia, addome e gambe, oltre al grado di separazione muscolare.
- Simmetria e proporzioni: confronto tra lato destro e sinistro e rapporto tra parte alta, vita e parte bassa del corpo.
- Confronto nel tempo: utile per monitorare i progressi se scatti le foto sempre nelle stesse condizioni.
- Stima del grasso corporeo e FFMI: indicazioni orientative (soprattutto se inserisci altezza e peso), non valori clinici esatti.
- Usa una luce frontale e uniforme (evita ombre dure che falsano la definizione).
- Mantieni stessa distanza, posa, orario e illuminazione a ogni controllo.
- Ogni valore mostra la sua accuratezza come percentuale ("Affidabilità NN%").

## Global Constraints

- Progetto Android, Kotlin + Jetpack Compose, root del repo = la worktree corrente. Comandi di verifica dalla root: `./gradlew :app:testDebugUnitTest` e `./gradlew :app:assembleDebug`. Entrambi devono passare alla fine di ogni task.
- Package del dominio `com.plateau.app.domain.body`: **Kotlin puro**, nessun import `android.*` o `androidx.*`. Test JUnit 4 in `app/src/test/java/com/plateau/app/domain/body/`.
- **Privacy:** le foto e i loro dati non lasciano mai il telefono. Nessuna chiamata di rete nel flusso foto.
- UI: leggi `DESIGN.md` prima di toccare una schermata. Solo `MaterialTheme.*`, `PlateauTheme.extras`, `Spacing`, `Size`, componenti di `ui/components/` e icone `ui/icons/PlateauIcons`. Nessun colore, dimensione o raggio scritto a mano nelle schermate (aggiungi token in `Size` se serve). Una sola `PlateauButton` per schermata. Ogni schermata nuova ha `@Preview` scuro e chiaro.
- Testi in italiano, frasi semplici. Ogni percentuale di affidabilità è presentata come "Affidabilità NN%" e la UI spiega una volta che è una stima della qualità della misura, non un valore clinico.
- Tutte le costanti numeriche di soglia e mappatura stanno nell'oggetto `BodyConstants` (Task 2) con i valori esatti indicati qui: sono euristiche da tarare, vanno marcate con un commento `// TARABILE`.
- Non modificare file fuori da quelli elencati nel task, salvo import e registrazioni (DI, navigazione) necessari.
- Commit: uno o più commit per task, messaggio in italiano, che termina con la riga `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Task 1: Tipi di base e calcoli sull'immagine (Kotlin puro)

**File da creare:**
- `app/src/main/java/com/plateau/app/domain/body/BodyTypes.kt`
- `app/src/main/java/com/plateau/app/domain/body/MaskGeometry.kt`
- `app/src/main/java/com/plateau/app/domain/body/LumaStats.kt`
- `app/src/test/java/com/plateau/app/domain/body/MaskGeometryTest.kt`
- `app/src/test/java/com/plateau/app/domain/body/LumaStatsTest.kt`

**Tipi (BodyTypes.kt), esattamente questi nomi:**
```kotlin
data class Point(val x: Float, val y: Float)            // coordinate in pixel dell'immagine

enum class Landmark {
    NOSE, LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST,
    LEFT_HIP, RIGHT_HIP, LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE, LEFT_HEEL, RIGHT_HEEL,
}

/** visibility: 0..1 per landmark (probabilità che sia nell'inquadratura e visibile). */
data class PoseLandmarks(val points: Map<Landmark, Point>, val visibility: Map<Landmark, Float>) {
    operator fun get(l: Landmark): Point? = points[l]
}

/** Maschera del corpo, riga per riga: values[y * width + x] in 0..1. Un pixel è corpo se value >= 0.5. */
class BodyMask(val width: Int, val height: Int, val values: FloatArray) {
    fun isBody(x: Int, y: Int): Boolean
}

/** Luminanza 0..1, riga per riga. */
class LumaImage(val width: Int, val height: Int, val luma: FloatArray) {
    operator fun get(x: Int, y: Int): Float
}

/** Rettangolo intero, estremi inclusi; va sempre limitato all'immagine con clampTo(width, height). */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun clampTo(width: Int, height: Int): PixelRect
    val isEmpty: Boolean
}
```
`BodyMask` e `LumaImage` lanciano `IllegalArgumentException` se `values.size != width * height`. Accesso fuori dai bordi: `isBody` ritorna `false`; `LumaImage.get` lancia `IndexOutOfBoundsException`.

**MaskGeometry.kt** — `object MaskGeometry`:
- `fun runAt(mask: BodyMask, y: Int, x: Int): IntRange?` — sequenza contigua di pixel corpo nella riga `y` che contiene la colonna `x`; `null` se `(x, y)` non è corpo o la riga è fuori dall'immagine.
- `fun widthAt(mask: BodyMask, y: Int, x: Int): Int` — lunghezza di `runAt`, 0 se `null`.
- `fun halfWidths(mask: BodyMask, y: Int, midX: Int): Pair<Int, Int>` — dal run che contiene `midX`: `(midX - first, last - midX)`; `(0, 0)` se `midX` non è corpo.
- `fun minWidth(mask: BodyMask, yFrom: Int, yTo: Int, x: Int): Int` e `fun maxWidth(...)` — min/max di `widthAt` sulle righe `yFrom..yTo` (estremi inclusi, limitati all'immagine), ignorando le righe con larghezza 0. Ritornano 0 se nessuna riga è valida.
- `fun bodyTop(mask: BodyMask): Int?` e `fun bodyBottom(mask: BodyMask): Int?` — prima e ultima riga che contengono almeno un pixel corpo; `null` se la maschera è vuota.

**LumaStats.kt** — `object LumaStats`:
- `fun mean(img: LumaImage, rect: PixelRect, mask: BodyMask? = null): Float` — media della luminanza nel rettangolo (limitato all'immagine), solo sui pixel corpo se `mask != null`. Ritorna 0f se nessun pixel.
- `fun leftRightBalance(img: LumaImage, mask: BodyMask, midX: Int): Float` — media dei pixel corpo con `x < midX` e con `x >= midX`; ritorna `min/max` (1f se uguali; 0f se un lato non ha pixel).
- `fun shadowHardness(img: LumaImage, mask: BodyMask): Float` — frazione dei pixel corpo (esclusi i bordi dell'immagine) in cui il modulo del gradiente di Sobel della luminanza supera `0.35`. Sobel normalizzato dividendo per 4: `gx = ((p[x+1,y-1] + 2p[x+1,y] + p[x+1,y+1]) - (p[x-1,y-1] + 2p[x-1,y] + p[x-1,y+1])) / 4`, idem `gy`, modulo `sqrt(gx² + gy²)`.
- `fun laplacianVariance(img: LumaImage, rect: PixelRect, mask: BodyMask? = null): Float` — varianza del laplaciano a 4 vicini `L = p[x-1,y] + p[x+1,y] + p[x,y-1] + p[x,y+1] - 4p[x,y]` sui pixel interni del rettangolo (e corpo, se c'è la maschera). 0f se meno di 2 pixel.

**Test richiesti (minimo):**
- MaskGeometry: maschera 10×5 con un rettangolo di corpo da x=2 a x=6 nelle righe 1..3 → `widthAt(y=2, x=4) == 5`, `runAt(y=0, x=4) == null`, `halfWidths(y=2, midX=4) == (2 to 2)`, `bodyTop == 1`, `bodyBottom == 3`; maschera vuota → `bodyTop == null`; due segmenti separati nella stessa riga → `runAt` sceglie quello che contiene `x`; `minWidth`/`maxWidth` su righe di larghezza diversa.
- LumaStats: immagine uniforme 0.5 → `mean == 0.5`, `shadowHardness == 0`, `laplacianVariance == 0`, `leftRightBalance == 1`; metà sinistra 0.4 e destra 0.8 → `leftRightBalance == 0.5`; immagine con un gradino netto 0→1 a metà → `shadowHardness > 0`; scacchiera 0/1 → `laplacianVariance > 0`; `BodyMask` con dimensioni sbagliate → `IllegalArgumentException`.

## Task 2: Misure, composizione, qualità dello scatto e affidabilità (Kotlin puro)

**File da creare** (tutti in `domain/body/`, test in `app/src/test/java/com/plateau/app/domain/body/`):
- `BodyConstants.kt`, `BodyAnalysisResult.kt`, `BodyMeasurer.kt`, `BodyComposition.kt`, `CaptureQuality.kt`, `BodyAnalysis.kt`, `BodyComparison.kt`
- test: `BodyMeasurerTest.kt`, `BodyCompositionTest.kt`, `CaptureQualityTest.kt`, `BodyAnalysisTest.kt`, `BodyComparisonTest.kt`

Usa i tipi e le funzioni del Task 1 (`PoseLandmarks`, `BodyMask`, `LumaImage`, `PixelRect`, `MaskGeometry`, `LumaStats`).

### Modello del risultato (BodyAnalysisResult.kt) — `@Serializable` (kotlinx.serialization), nomi esatti
```kotlin
@Serializable enum class CapturePose { FRONT, SIDE, BACK }
@Serializable enum class BodyRegion { SHOULDERS, CHEST, ARMS, ABS, LEGS }
@Serializable enum class CheckStatus { OK, WARN, FAIL }

/** value nell'unità della misura; reliability 5..95; low/high = intervallo se esiste. */
@Serializable data class Estimate(val value: Double, val reliability: Int, val low: Double? = null, val high: Double? = null)

@Serializable data class RegionEstimate(val region: BodyRegion, val development: Estimate, val definition: Estimate)

@Serializable data class Proportions(
    val shoulderToWaist: Estimate, val chestToWaist: Estimate, val waistToHip: Estimate, val upperToLower: Estimate,
)

/** items: nome → simmetria 0..100 ("Spalle", "Vita", "Braccia", "Cosce", "Polpacci", "Altezza spalle"). */
@Serializable data class Symmetry(val overall: Estimate, val items: Map<String, Double>)

/** Misure grezze in pixel, salvate per ricalcolare grasso e FFMI quando cambiano altezza o peso. */
@Serializable data class Measurements(
    val bodyHeightPx: Double, val shoulderWidthPx: Double, val chestWidthPx: Double, val waistWidthPx: Double,
    val hipWidthPx: Double, val armWidthsPx: List<Double>, val thighWidthsPx: List<Double>, val calfWidthsPx: List<Double>,
)

@Serializable data class CaptureCheck(val id: String, val label: String, val status: CheckStatus, val detail: String)

@Serializable data class CaptureConditions(
    val exposure: Double, val balance: Double, val shadowHardness: Double, val bodyHeightFraction: Double,
    val visibility: Double, val headAndFeetInFrame: Boolean, val poseAngles: List<Double>, val hourOfDay: Int,
    val quality: Double,
)

@Serializable data class BodyAnalysisResult(
    val pose: CapturePose,
    val regions: List<RegionEstimate>,          // le 5 regioni, sempre in quest'ordine: SHOULDERS, CHEST, ARMS, ABS, LEGS
    val separation: Estimate,                   // 0..100
    val separationGrade: String,                // "Bassa" | "Media" | "Alta" | "Molto alta"
    val proportions: Proportions?,              // null se pose != FRONT e != BACK
    val symmetry: Symmetry?,                    // null se pose == SIDE
    val measurements: Measurements,
    val conditions: CaptureConditions,
    val checks: List<CaptureCheck>,
    val overallReliability: Int,                // media arrotondata delle affidabilità di regioni, separazione, proporzioni e simmetria presenti
    val modelVersion: String = "plateau-body-1",
)

@Serializable data class Composition(
    val bodyFatPercent: Estimate, val ffmi: Estimate, val normalizedFfmi: Estimate, val method: String,
)

/** Dati del profilo per la composizione. sexMale = true per uomo. */
data class BodyProfile(val heightCm: Double, val weightKg: Double, val birthYear: Int, val sexMale: Boolean)
```

### BodyConstants.kt — `object BodyConstants`, valori esatti (tutti `// TARABILE`)
- Righe di misura (frazioni del torso `t = yHip - yShoulder`, con `yShoulder` = media y delle spalle e `yHip` = media y delle anche): spalle `+0.08t`, petto `+0.25t`, vita: minimo tra `+0.55t` e `+0.85t`, anche: massimo tra `yHip - 0.05t` e `yHip + 0.10t`.
- Coscia: riga `yHip + 0.35 * (yKnee - yHip)` nel run che contiene la x del ginocchio di quel lato. Polpaccio: `yKnee + 0.35 * (yAnkle - yKnee)` nel run che contiene la x della caviglia. Braccio: punto medio spalla–gomito di quel lato, run che lo contiene.
- Sviluppo (mappatura lineare `clamp((r - low) / (high - low), 0, 1) * 100`): spalle `shoulderToWaist` 1.20→1.65; petto `chestToWaist` 1.05→1.40; braccia media(larghezza braccio)/spalle 0.16→0.26; gambe media(larghezza coscia)/anche 0.45→0.62; addome = definizione dell'addome.
- Definizione: `T = laplacianVariance(regione, mask) / (mean(regione, mask)² + 0.0001)`, mappata 0.002→0.020 in 0..100.
- Rettangoli delle regioni: spalle quadrato di lato `0.25t` centrato su ciascuna spalla (media delle due); petto da `min(xSpalle)` a `max(xSpalle)`, y `yShoulder + 0.10t`..`yShoulder + 0.35t`; addome il 60% centrale del run della vita (in x), y `yShoulder + 0.45t`..`yHip - 0.05t`; braccia quadrato `0.18t` sul punto medio spalla–gomito di ciascun lato; gambe quadrato `0.22t` centrato sul punto di misura della coscia di ciascun lato.
- Separazione = media della definizione delle 5 regioni; grado: `< 25` "Bassa", `< 50` "Media", `< 75` "Alta", altrimenti "Molto alta".
- Qualità: esposizione = media luma del corpo, punteggio 1 in `[0.35, 0.75]`, lineare fino a 0 a `0.10` e a `0.95`; bilanciamento `clamp((balance - 0.60) / (0.90 - 0.60))`; ombre `clamp(1 - (hardness - 0.02) / (0.10 - 0.02))`; inquadratura (frazione d'altezza `h = bodyHeightPx / imageHeight`) 1 in `[0.70, 0.92]`, lineare fino a 0 a `0.40` e a `1.00`, e 0 se testa o piedi toccano il bordo (corpo entro il 2% dal bordo superiore o inferiore); visibilità = media delle visibility dei 15 landmark.
- `quality = 0.25*bilanciamento + 0.25*ombre + 0.20*esposizione + 0.15*inquadratura + 0.15*visibilità`; se inquadratura == 0 → `min(quality, 0.30)`.
- Affidabilità di base: simmetria 0.85, proporzioni 0.80, sviluppo 0.60, definizione 0.45, separazione 0.40, grasso solo Deurenberg 0.55, grasso combinato 0.65, FFMI = base grasso − 0.05, confronto 0.80. `reliability = round(100 * base * quality)` (per il confronto anche `* conditionMatch`), limitata a 5..95.
- Controlli dal vivo (`CaptureCheck`, id e label esatti):
  - `light` "Luce frontale e uniforme": OK se balance ≥ 0.85, WARN se ≥ 0.70, altrimenti FAIL.
  - `shadows` "Niente ombre dure": OK se hardness ≤ 0.04, WARN se ≤ 0.08.
  - `exposure` "Esposizione": OK in [0.35, 0.75], WARN in [0.25, 0.85].
  - `framing` "Corpo intero nell'inquadratura": OK se h in [0.70, 0.92] e testa e piedi dentro; WARN se h in [0.55, 0.97] e testa e piedi dentro; altrimenti FAIL.
  - Solo con uno scatto di riferimento della stessa posa: `distance` "Stessa distanza dell'ultima foto": `|h - hRef| / hRef` ≤ 0.05 OK, ≤ 0.10 WARN; `pose` "Stessa posa": differenza media degli angoli ≤ 8° OK, ≤ 15° WARN; `time` "Stesso orario": differenza circolare di ore ≤ 2 OK, ≤ 4 WARN.
- Angoli della posa (gradi, dalla verticale, nell'ordine): braccio sinistro (spalla→gomito), braccio destro, coscia sinistra (anca→ginocchio), coscia destra, inclinazione spalle (spalla sinistra→destra dall'orizzontale).
- Corrispondenza delle condizioni (0..1) = media di: distanza `clamp(1 - rel / 0.15)`, posa `clamp(1 - diffGradi / 25)`, luce `clamp(1 - |esposizione - esposizioneRef| / 0.25)`, orario `clamp(1 - ore / 6)`.
- Composizione: Deurenberg `BF = 1.20*BMI + 0.23*età - 10.8*(uomo ? 1 : 0) - 5.4`; scala cm/px = `heightCm / bodyHeightPx`; larghezza vita in cm = `waistWidthPx * scala`; profondità vita = quella misurata da una foto di lato se disponibile, altrimenti `0.75 * larghezza`; circonferenza con Ramanujan `π * (3(a+b) - sqrt((3a+b)(a+3b)))` con `a = larghezza/2`, `b = profondità/2`; RFM `64 - 20 * (heightCm / circonferenza) + (donna ? 12 : 0)`. Combinato = media di Deurenberg e RFM; intervallo ±4 punti (combinato) o ±5 (solo Deurenberg); BF limitato a 3..60. FFMI = `peso * (1 - BF/100) / altezza_m²`, normalizzato `FFMI + 6.1 * (1.8 - altezza_m)`; intervallo FFMI ricavato dagli estremi del BF. `method`: "Deurenberg + RFM dalla foto" oppure "Deurenberg (BMI, età, sesso)".

### API (nomi esatti)
- `object BodyMeasurer`: `fun measure(pose: PoseLandmarks, mask: BodyMask): Measurements?` (null se mancano spalle o anche o la maschera è vuota); `fun poseAngles(pose: PoseLandmarks): List<Double>`.
- `object CaptureQuality`: `fun conditions(pose: PoseLandmarks, mask: BodyMask, luma: LumaImage, hourOfDay: Int): CaptureConditions`; `fun checks(current: CaptureConditions, reference: CaptureConditions?): List<CaptureCheck>`; `fun conditionMatch(current: CaptureConditions, reference: CaptureConditions): Double`; `fun reliability(base: Double, quality: Double, match: Double = 1.0): Int`.
- `object BodyComposition`: `fun estimate(m: Measurements, profile: BodyProfile, quality: Double, sideWaistDepthPx: Double? = null, currentYear: Int): Composition`.
- `object BodyAnalysis`: `fun analyze(pose: CapturePose, landmarks: PoseLandmarks, mask: BodyMask, luma: LumaImage, hourOfDay: Int, reference: CaptureConditions?): BodyAnalysisResult?` (null se `BodyMeasurer.measure` è null).
- `object BodyComparison`: `fun compare(current: BodyAnalysisResult, previous: BodyAnalysisResult): ComparisonResult` con
  ```kotlin
  @Serializable data class RegionDelta(val region: BodyRegion, val developmentDelta: Double, val definitionDelta: Double)
  @Serializable data class ComparisonResult(
      val regions: List<RegionDelta>, val shoulderToWaistDelta: Double?, val symmetryDelta: Double?,
      val conditionMatch: Double, val reliability: Int, val warnings: List<String>,
  )
  ```
  `reliability = CaptureQuality.reliability(0.80, min(qualità corrente, precedente), conditionMatch)`. `warnings` contiene in italiano un messaggio per ogni controllo `distance`/`pose`/`time`/`light` non OK calcolato con `checks(current.conditions, previous.conditions)`, e "Pose diverse: confronto non possibile" se le pose differiscono (in quel caso delta a 0 e `reliability = 5`).

### Test richiesti (minimo)
Costruisci in un helper di test una sagoma sintetica (maschera rettangoli: torso, braccia staccate, gambe) con landmark coerenti e luma uniforme 0.5.
- `measure`: larghezze attese dalla sagoma (spalle, vita, anche, bracci e cosce per lato); null senza spalle.
- simmetria 100 su sagoma simmetrica; < 100 se un braccio è più largo; `Altezza spalle` < 100 con spalle a quote diverse.
- sviluppo: `shoulderToWaist = 1.65` → spalle 100; `1.20` → 0.
- qualità: luma uniforme e sagoma ben inquadrata → controlli `light`, `shadows`, `exposure`, `framing` OK e quality ≥ 0.9; metà corpo scura → `light` FAIL; corpo che tocca il bordo → `framing` FAIL e quality ≤ 0.30.
- affidabilità sempre in 5..95; `reliability(0.85, 1.0) == 85`.
- composizione: uomo 180 cm, 80 kg, nato 1996, anno 2026, senza vita misurabile → BF Deurenberg = `1.2*24.69 + 0.23*30 - 10.8 - 5.4 ≈ 20.33` (tolleranza 0.05), intervallo ±5; con misure di vita → metodo combinato e ±4; FFMI coerente con la formula.
- confronto: due risultati uguali → delta 0, `conditionMatch == 1`, nessun warning; orario diverso di 5 ore → warning sull'orario e affidabilità minore; pose diverse → reliability 5.
- `BodyAnalysisResult` serializzato in JSON e riletto è uguale all'originale.

## Task 3: ML Kit, analizzatore Android e salvataggio

**Dipendenze** in `app/build.gradle.kts`: `com.google.mlkit:pose-detection-accurate:18.0.0-beta5`, `com.google.mlkit:pose-detection:18.0.0-beta5`, `com.google.mlkit:segmentation-selfie:16.0.0-beta6`, `org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0` (sostituisci il commento "ML Kit (Pose Detection & Segmentation)").

**File da creare/modificare:**
- `app/src/main/java/com/plateau/app/data/body/MlKitMapping.kt` — mappatura dei landmark ML Kit (`PoseLandmark.NOSE`, `LEFT_SHOULDER`, …, `LEFT_HEEL`, `RIGHT_HEEL`) su `domain.body.Landmark`, con `inFrameLikelihood` come visibility; conversione `Bitmap` → `LumaImage` con `(0.299R + 0.587G + 0.114B) / 255`.
- `app/src/main/java/com/plateau/app/data/body/BodyImageAnalyzer.kt` — `@Singleton class BodyImageAnalyzer @Inject constructor()`:
  `suspend fun analyze(bitmap: Bitmap, pose: CapturePose, capturedAtMillis: Long, reference: CaptureConditions?): BodyAnalysisResult?`.
  Ridimensiona la bitmap a lato lungo massimo 1280 px; pose detector accurato in modalità `SINGLE_IMAGE_MODE`; segmenter selfie in `SINGLE_IMAGE_MODE` con `enableRawSizeMask()`, maschera riportata alla dimensione della bitmap (nearest neighbour); `hourOfDay` dall'orario di scatto (fuso del telefono); poi `BodyAnalysis.analyze`. Lavoro su `Dispatchers.Default`, `Task.await()` da kotlinx-coroutines-play-services. Chiude i detector.
- `app/src/main/java/com/plateau/app/data/repository/PhotoRepository.kt` — `@Singleton class PhotoRepository @Inject constructor(@ApplicationContext context, database: PlateauDatabase, analyzer: BodyImageAnalyzer)`:
  - `data class PhotoReport(val photo: BodyPhoto, val result: BodyAnalysisResult?)`
  - `fun observeReports(): Flow<List<PhotoReport>>` — tutte le foto dalla più recente, con il risultato decodificato dal JSON in `PhotoAnalysis.regionMetrics` (null se manca o non si decodifica).
  - `suspend fun latestConditions(pose: CapturePose): CaptureConditions?` — condizioni dell'ultimo scatto della stessa posa.
  - `suspend fun saveAndAnalyze(bitmap: Bitmap, pose: CapturePose, goal: String): Result<PhotoReport>` — analizza; se il risultato è null ritorna `Result.failure` con messaggio "Non vedo il corpo intero: inquadra dalla testa ai piedi." e **non** salva nulla; altrimenti salva JPEG qualità 90 in `filesDir/body_photos/<uuid>.jpg`, inserisce `BodyPhoto(id, date, pose.name.lowercase(), filePath, qualityScore = conditions.quality, goalAtCapture = goal)` e `PhotoAnalysis(id, photoId, comparedToPhotoId = ultima foto della stessa posa o null, regionMetrics = JSON del risultato, confidence = overallReliability / 100.0, modelVersion)`.
  - `suspend fun deletePhoto(photoId: String)` — cancella file e riga (l'analisi cade per cascata).
  - `fun observeProfile(): Flow<BodyProfile?>` — da `UserProfileRepository.getProfile()` e dall'ultimo `BodyMetric` (`getRecentBodyMetrics(1)`); null se manca altezza, anno di nascita, sesso o peso.
  - `suspend fun saveProfile(heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean)` — crea o aggiorna `UserProfile` (campi `level = 2`, `equipment = "[]"` se nuovo) e aggiunge `BodyMetric(date = inizio del giorno di oggi, weightKg)`.
- DAO: in `BodyPhotoDao` aggiungi `@Delete`/query di cancellazione per id e `fun observeAll(): Flow<List<BodyPhoto>>`; in `PhotoAnalysisDao` aggiungi `fun observeAll(): Flow<List<PhotoAnalysis>>`. Nessun cambio di schema.
- Verifica in `di/` che `PhotoRepository` sia iniettabile (costruttore `@Inject` basta) e che `UserProfileRepository` sia disponibile.

**Test:** test unitario JVM per la conversione dei colori in luma della `MlKitMapping` solo se scritta su `IntArray` di pixel ARGB (estrai `fun argbToLuma(pixels: IntArray, width: Int, height: Int): LumaImage` in Kotlin puro e testala: bianco → 1, nero → 0, rosso puro → 0.299). Il resto si verifica compilando.

## Task 4: Fotocamera guidata con controlli dal vivo

**File da creare:**
- `app/src/main/java/com/plateau/app/ui/photo/capture/PhotoCaptureScreen.kt`
- `app/src/main/java/com/plateau/app/ui/photo/capture/PhotoCaptureViewModel.kt`
- `app/src/main/java/com/plateau/app/data/body/LiveBodyChecker.kt` — analizzatore CameraX (`ImageAnalysis.Analyzer`) che al massimo ogni 500 ms usa il pose detector **veloce** in `STREAM_MODE` e la luminanza del piano Y per produrre `CaptureConditions` approssimate senza segmentazione (maschera sostituita dal rettangolo che contiene i landmark, allargato del 15%) e quindi `CaptureQuality.checks(...)` contro il riferimento della posa scelta. Espone `StateFlow<List<CaptureCheck>>`.

**Modifiche:** `ui/navigation/Destination.kt` aggiunge `data object PhotoCapture : Destination("photo-capture", "Scatta foto")`; `MainActivity.kt` registra la rotta come schermata figlia (transizioni `Motion.pushEnter/pushExit/popEnter/popExit`, tab bar nascosta); in `PhotoScreen` il bottone "Scatta foto guidata" naviga lì (aggiungi un parametro `onTakePhoto` alla firma pubblica).

**Comportamento:**
- Permesso fotocamera con `rememberLauncherForActivityResult(RequestPermission)`; se negato: `EmptyState` che spiega perché serve e bottone per riprovare, più l'importazione dalla galleria.
- Anteprima CameraX (`PreviewView` in `AndroidView`), fotocamera frontale di default con commutazione frontale/posteriore (`CircleIconButton`), `ImageCapture` per lo scatto, `LiveBodyChecker` per i controlli.
- Sovrapposta: la sagoma guida `PlateauIcons.BodyOutline` all'80% dell'altezza dell'anteprima, nel colore `onSurface` al 50%.
- Selettore posa `SegmentedPill` "Fronte" / "Lato" / "Schiena" (`CapturePose.FRONT/SIDE/BACK`).
- Card di vetro con i controlli dal vivo: un'icona (`PlateauIcons.Check` verde per OK, `PlateauIcons.Info` in `accentText` per WARN/FAIL), label e dettaglio.
- Card con i consigli, testo esatto: "Luce frontale e uniforme: evita ombre dure, falsano la definizione." · "Stessa distanza, posa, orario e luce a ogni controllo." · "Braccia leggermente staccate dal corpo, piedi alla larghezza delle anche."
- Timer: chip "Timer 5 s" attivabile; con il timer attivo lo scatto parte dopo un conto alla rovescia di 5 secondi mostrato al centro con `RollingNumber`.
- Bottone principale "Scatta" (`PlateauButton`, icona `PlateauIcons.Camera`); azione secondaria "Dalla galleria" (`PlateauSecondaryButton`) con `PickVisualMedia(ImageOnly)`.
- Dopo lo scatto o la scelta: stato "Analisi in corso…" (overlay di vetro); poi `PhotoRepository.saveAndAnalyze` con l'obiettivo attuale "BULK" (il ViewModel lo prende come parametro di default); su successo torna indietro; su errore mostra il messaggio e resta sulla fotocamera.
- `PhotoCaptureViewModel` (`@HiltViewModel`): posa scelta, controlli dal vivo, stato (`Idle`, `Countdown(n)`, `Analyzing`, `Error(message)`, `Done`), `fun capture(bitmap: Bitmap)`.
- Preview scura e chiara della parte di UI che non dipende dalla fotocamera (passa i controlli come parametro a un composable `PhotoCaptureContent`).

## Task 5: Report foto con affidabilità % e confronto nel tempo

**File da creare/modificare:**
- `app/src/main/java/com/plateau/app/ui/photo/PhotoViewModel.kt` — `@HiltViewModel class PhotoViewModel @Inject constructor(repository: PhotoRepository)`; espone `StateFlow<PhotoUiState>`:
  ```kotlin
  data class PhotoUiState(
      val loading: Boolean = true,
      val selectedPose: CapturePose = CapturePose.FRONT,
      val latest: PhotoReport? = null,          // ultima foto della posa scelta con risultato
      val previous: PhotoReport? = null,        // la precedente della stessa posa con risultato
      val comparison: ComparisonResult? = null, // BodyComparison.compare(latest, previous) se entrambi
      val composition: Composition? = null,     // BodyComposition.estimate(...) se c'è il profilo
      val profile: BodyProfile? = null,
      val history: List<PhotoReport> = emptyList(), // tutte le foto della posa scelta
  )
  ```
  `fun selectPose(pose: CapturePose)`, `fun deletePhoto(id: String)`. Per la composizione usa le misure della foto frontale più recente; se esiste una foto di lato entro 14 giorni passa la sua `waistWidthPx` come `sideWaistDepthPx` scalata al rapporto delle `bodyHeightPx` delle due foto. `currentYear` dal calendario.
- `app/src/main/java/com/plateau/app/ui/photo/PhotoScreen.kt` — sostituisci i dati d'esempio di regioni, foto e "Crescita stimata" con i dati reali. Mantieni il selettore obiettivo e la card kcal esistenti. Struttura, dall'alto:
  1. `ScreenHeader` invariato.
  2. Selettore posa (`SegmentedPill` Fronte/Lato/Schiena).
  3. Nessuna foto per la posa: `EmptyState` "Nessuna foto ancora" / "Scatta la prima foto guidata: servirà da riferimento per i prossimi controlli."
  4. Card confronto: le due foto reali (file locale) affiancate con la data, oppure una sola se non c'è la precedente; sotto, "Condizioni simili al NN%" e gli avvisi di `comparison.warnings`.
  5. Sezione "Sviluppo e definizione": una riga per regione (Spalle, Petto, Braccia, Addome, Gambe) con `OrbIcon` (`muscleIcon` di un id rappresentativo: shoulders, chest, biceps, abs, quads), sviluppo e definizione 0–100 con `MiniBar`, delta rispetto alla foto precedente se c'è, e "Affidabilità NN%"; in fondo "Separazione muscolare: <grado>" con la sua affidabilità.
  6. Sezione "Simmetria e proporzioni" (solo se presenti): simmetria complessiva % con affidabilità e le voci; rapporti spalle/vita (con nota "riferimento estetico ~1,6"), petto/vita, vita/anche, parte alta/parte bassa, ognuno con affidabilità.
  7. Sezione "Grasso corporeo e FFMI": se c'è il profilo, BF come intervallo "18–26%" e valore centrale, FFMI e FFMI normalizzato con intervallo, metodo usato e affidabilità, più la frase "Indicazione orientativa, non un valore clinico."; se manca il profilo, testo "Inserisci altezza e peso per una stima più precisa." e azione che apre il pannello del Task 6 (per ora un callback `onEditProfile`).
  8. Sezione "Condizioni dello scatto": i `checks` del risultato con lo stesso stile della fotocamera.
  9. Card kcal esistente.
  10. Nota fissa: "Le percentuali di affidabilità stimano la qualità della misura (luce, posa, inquadratura, metodo). Non sono un'accuratezza clinica."
  - Bottone principale fisso "Scatta foto guidata" (esistente) → `onTakePhoto`.
- Componente `ReliabilityLabel(reliability: Int)` in `ui/components/Metrics.kt`: testo "Affidabilità NN%" in `labelMedium`, colore `progressText` se ≥ 70, `accentText` se ≥ 45, altrimenti `onSurfaceVariant`.
- Preview scura e chiara di `PhotoContent` con uno stato d'esempio costruito a mano (nessun file reale: le cornici mostrano `BodyOutline` se il file non esiste).

## Task 6: Dati del profilo per grasso corporeo e FFMI

**File da creare/modificare:**
- `app/src/main/java/com/plateau/app/ui/photo/ProfileSheet.kt` — pannello `FilterSheet` "I tuoi dati": campi numerici (`GlassTextField` con `KeyboardType.Number`/`Decimal`) per altezza (cm, 120–230), peso (kg, 35–250, virgola o punto), anno di nascita (1930–anno corrente − 14); `SegmentedPill` "Uomo" / "Donna"; testo "Servono solo per stimare grasso e FFMI. Restano sul telefono."; bottone "Salva" (`PlateauButton`) abilitato solo con tutti i valori validi; errore sotto il campo fuori intervallo, in `colorScheme.error`.
- `PhotoViewModel`: `fun saveProfile(heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean)` → `PhotoRepository.saveProfile`; lo stato si aggiorna dal Flow del profilo.
- `PhotoScreen`: `onEditProfile` apre il pannello, precompilato con il profilo se c'è; nella sezione composizione aggiungi l'azione "Modifica i tuoi dati" anche quando il profilo esiste.
- Parsing in una funzione pura testabile `fun parseProfileInput(height: String, weight: String, birthYear: String, currentYear: Int): ProfileInputResult` (in `ui/photo/ProfileInput.kt`) con errori per campo; test JVM in `app/src/test/java/com/plateau/app/ui/photo/ProfileInputTest.kt`: valori validi; "72,5" accettato come 72.5; altezza 100 → errore altezza; anno troppo recente → errore anno; campo vuoto → errore.
