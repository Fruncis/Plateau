package com.plateau.app.ui.photo.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size as AndroidSize
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview as CameraXPreview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.plateau.app.data.body.LiveBodyChecker
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.domain.body.ShutterMode
import com.plateau.app.ui.components.CircleIconButton
import com.plateau.app.ui.components.EmptyState
import com.plateau.app.ui.components.GlassCard
import com.plateau.app.ui.components.GlowBackdrop
import com.plateau.app.ui.components.PlateauButton
import com.plateau.app.ui.components.PlateauSecondaryButton
import com.plateau.app.ui.components.SegmentedPill
import com.plateau.app.ui.components.glass
import com.plateau.app.ui.icons.PlateauIcons
import com.plateau.app.BuildConfig
import com.plateau.app.ui.theme.Motion
import com.plateau.app.ui.theme.NumberCountdown
import com.plateau.app.ui.theme.PlateauTheme
import com.plateau.app.ui.theme.Size
import com.plateau.app.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlin.math.max

/** Permesso fotocamera: Unknown finché il sistema non ha risposto. */
enum class CameraPermission { Unknown, Granted, Denied }

private val Poses = listOf(CapturePose.FRONT, CapturePose.SIDE, CapturePose.BACK)
private val PoseLabels = listOf("Fronte", "Lato", "Schiena")
private val Modes = listOf(ShutterMode.MANUAL, ShutterMode.WHEN_READY, ShutterMode.PALM)
private val ModeLabels = listOf("Manuale", "Tutto a posto", "Con la mano")
/** Analisi e scatto in 3:4; l'anteprima a tutto schermo taglia solo i lati, testa e piedi restano visibili. */
private const val OutlineHeightFraction = 0.8f
private const val OutlineAlpha = 0.5f
private const val OutlineAspect = 60f / 90f // viewport di PlateauIcons.BodyOutline
private const val MaxSide = 2560

/** [onCaptured]: scatto analizzato e salvato, con la posa usata; la schermata va chiusa. */
@Composable
fun PhotoCaptureScreen(viewModel: PhotoCaptureViewModel, onBack: () -> Unit, onCaptured: (CapturePose) -> Unit) {
    val context = LocalContext.current
    val pose by viewModel.pose.collectAsState()
    val checks by viewModel.checks.collectAsState()
    val state by viewModel.state.collectAsState()
    val shutterMode by viewModel.shutterMode.collectAsState()

    var permission by remember {
        mutableStateOf(if (hasCameraPermission(context)) CameraPermission.Granted else CameraPermission.Unknown)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permission = if (granted) CameraPermission.Granted else CameraPermission.Denied
    }
    LaunchedEffect(Unit) {
        if (permission == CameraPermission.Unknown) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importFromGallery(uri)
    }

    var lensFacing by rememberSaveable { mutableStateOf(CameraSelector.LENS_FACING_FRONT) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(captureResolution())
            .build()
    }
    val currentLens by rememberUpdatedState(lensFacing)
    LaunchedEffect(viewModel) {
        viewModel.shutter.collect {
            takePhoto(imageCapture, mirror = currentLens == CameraSelector.LENS_FACING_FRONT, viewModel)
        }
    }
    // anche con valori identici (utente immobile) il tempo passa: si ricontrolla ogni 250 ms
    LaunchedEffect(checks) {
        while (true) {
            viewModel.onChecks(checks, SystemClock.elapsedRealtime())
            kotlinx.coroutines.delay(250)
        }
    }
    val palmProbe by viewModel.liveChecker.palmProbe.collectAsState()
    val captured by rememberUpdatedState(onCaptured)
    LaunchedEffect(state) {
        if (state is CaptureState.Done) captured(viewModel.pose.value)
    }
    // Durante l'analisi il tasto indietro non fa nulla: si esce a salvataggio finito.
    BackHandler(enabled = state is CaptureState.Analyzing) {}

    val palmStarted by viewModel.palmStarted.collectAsState()
    PhotoCaptureContent(
        palmStarted = palmStarted,
        pose = pose,
        checks = checks,
        state = state,
        shutterMode = shutterMode,
        permission = permission,
        onBack = onBack,
        onSwitchCamera = {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.LENS_FACING_BACK else CameraSelector.LENS_FACING_FRONT
            viewModel.cancelCountdown()
            viewModel.liveChecker.reset()
        },
        switchLabel = if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Usa la fotocamera posteriore" else "Usa la fotocamera frontale",
        onSelectPose = viewModel::selectPose,
        onSelectMode = viewModel::selectMode,
        onCancelCountdown = viewModel::cancelCountdown,
        onShoot = viewModel::requestShot,
        onGallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRetryPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
        onDismissError = viewModel::dismissError,
        palmProbe = palmProbe.takeIf { BuildConfig.PALM_PROBE },
        cameraPreview = {
            CameraPreview(lensFacing, imageCapture, viewModel.liveChecker, onLensUnavailable = { lensFacing = it }, modifier = Modifier.fillMaxSize())
        },
    )
}

/** La parte della schermata che non dipende dalla fotocamera: l'anteprima arriva da [cameraPreview]. */
@Composable
fun PhotoCaptureContent(
    pose: CapturePose,
    checks: List<CaptureCheck>,
    state: CaptureState,
    shutterMode: ShutterMode,
    permission: CameraPermission,
    onBack: () -> Unit,
    onSwitchCamera: () -> Unit,
    switchLabel: String,
    onSelectPose: (CapturePose) -> Unit,
    onSelectMode: (ShutterMode) -> Unit,
    onCancelCountdown: () -> Unit,
    onShoot: () -> Unit,
    onGallery: () -> Unit,
    onRetryPermission: () -> Unit,
    onDismissError: () -> Unit,
    palmProbe: String? = null,
    palmStarted: Boolean = false,
    cameraPreview: @Composable BoxScope.() -> Unit = {},
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val busy = state is CaptureState.Countdown || state is CaptureState.Analyzing || state is CaptureState.Done

    GlowBackdrop {
        if (permission != CameraPermission.Denied) {
            // anteprima a tutto schermo: i controlli ci stanno sopra, così ti vedi mentre li sistemi
            Viewfinder(
                countdown = (state as? CaptureState.Countdown)?.n,
                palmSeen = palmStarted,
                showCamera = permission == CameraPermission.Granted,
                onCancelCountdown = onCancelCountdown,
                cameraPreview = cameraPreview,
            )
        }
        Column(Modifier.fillMaxSize().padding(top = top + Spacing.sm, bottom = bottom + Spacing.lg)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(PlateauIcons.Back, contentDescription = "Indietro", onClick = onBack)
                Spacer(Modifier.weight(1f))
                if (permission == CameraPermission.Granted) {
                    CircleIconButton(PlateauIcons.CameraSwitch, contentDescription = switchLabel, onClick = { if (!busy) onSwitchCamera() })
                }
            }
            if (palmProbe != null) {
                Text(
                    palmProbe, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs).glass(MaterialTheme.shapes.medium).padding(Spacing.sm),
                )
            }
            when (permission) {
                CameraPermission.Denied -> {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg), contentAlignment = Alignment.Center) {
                        EmptyState(
                            title = "Serve la fotocamera",
                            body = "Plateau la usa per guidarti nello scatto: luce, distanza e posa. Le foto restano sul telefono. Puoi anche scegliere una foto dalla galleria.",
                        )
                    }
                    ErrorCard(state, onDismissError)
                    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PlateauButton("Riprova", onClick = onRetryPermission, icon = PlateauIcons.Camera, modifier = Modifier.fillMaxWidth())
                        PlateauSecondaryButton("Dalla galleria", onClick = onGallery, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    }
                }
                else -> {
                    CheckHeadline(checks, Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md))
                    CheckOverlay(checks, Modifier.weight(1f).fillMaxWidth().padding(Spacing.lg))
                    ErrorCard(state, onDismissError)
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        SegmentedPill(PoseLabels, Poses.indexOf(pose), onSelect = { if (!busy) onSelectPose(Poses[it]) })
                        SegmentedPill(ModeLabels, Modes.indexOf(shutterMode), onSelect = { if (!busy) onSelectMode(Modes[it]) })
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                            PlateauSecondaryButton("Dalla galleria", onClick = onGallery, enabled = !busy, modifier = Modifier.weight(1f))
                            PlateauButton(
                                "Scatta",
                                onClick = onShoot,
                                // durante il conto resta attivo: scatta subito
                                enabled = (!busy || state is CaptureState.Countdown) && permission == CameraPermission.Granted,
                                icon = PlateauIcons.Camera,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = state is CaptureState.Analyzing,
            enter = fadeIn(Motion.enter()),
            exit = fadeOut(Motion.exit()),
            modifier = Modifier.fillMaxSize(),
        ) { AnalyzingOverlay() }
    }
}

@Composable
private fun Viewfinder(countdown: Int?, palmSeen: Boolean, showCamera: Boolean, onCancelCountdown: () -> Unit, cameraPreview: @Composable BoxScope.() -> Unit) {
    // durante il conto un tocco ovunque sull'anteprima lo annulla
    val cancel = if (countdown != null) {
        Modifier.clickable(onClickLabel = "Annulla il conto alla rovescia", onClick = onCancelCountdown)
    } else Modifier
    Box(Modifier.fillMaxSize().then(cancel), contentAlignment = Alignment.Center) {
        if (showCamera) cameraPreview()
        Icon(
            PlateauIcons.BodyOutline,
            contentDescription = "Sagoma guida: allinea il corpo",
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = OutlineAlpha),
            modifier = Modifier.fillMaxHeight(OutlineHeightFraction).aspectRatio(OutlineAspect),
        )
        if (countdown != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                // modo "Con la mano": il conto è partito perché il palmo è stato visto
                if (palmSeen) {
                    Row(
                        Modifier.glass(MaterialTheme.shapes.medium).padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Icon(PlateauIcons.Hand, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Size.icon))
                        Text("Palmo visto", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Text(
                    countdown.toString(),
                    style = NumberCountdown,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.glass(MaterialTheme.shapes.extraLarge).padding(horizontal = Spacing.xxxl),
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(state: CaptureState, onDismiss: () -> Unit) {
    val message = (state as? CaptureState.Error)?.message ?: return
    GlassCard(
        modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
        onClick = onDismiss,
        onClickLabel = "Chiudi il messaggio",
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
            Icon(PlateauIcons.Info, contentDescription = null, tint = PlateauTheme.extras.accentText, modifier = Modifier.size(Size.icon))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AnalyzingOverlay() {
    Box(
        Modifier
            .fillMaxSize()
            .background(PlateauTheme.extras.glass)
            // blocca i tocchi sotto il velo mentre l'analisi è in corso
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        GlassCard(Modifier.padding(horizontal = Spacing.xxxl)) {
            Text("Analisi in corso…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("Resta tutto sul telefono.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Anteprima CameraX con scatto e controlli dal vivo; slega tutto quando esce dalla composizione. */
@Composable
private fun CameraPreview(
    lensFacing: Int,
    imageCapture: ImageCapture,
    checker: LiveBodyChecker,
    onLensUnavailable: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE // TextureView: rispetta gli angoli arrotondati
        }
    }
    val fallback by rememberUpdatedState(onLensUnavailable)
    DisposableEffect(lensFacing, lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val preview = CameraXPreview.Builder().setResolutionSelector(ratio43()).build()
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(ratio43())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (disposed) return@addListener
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            if (!runCatching { p.hasCamera(selector) }.getOrDefault(false)) {
                val other = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.LENS_FACING_BACK else CameraSelector.LENS_FACING_FRONT
                val otherSelector = CameraSelector.Builder().requireLensFacing(other).build()
                if (runCatching { p.hasCamera(otherSelector) }.getOrDefault(false)) fallback(other)
                return@addListener
            }
            checker.mirrored = lensFacing == CameraSelector.LENS_FACING_FRONT
            preview.surfaceProvider = previewView.surfaceProvider
            analysis.setAnalyzer(checker.executor, checker)
            runCatching {
                p.unbind(preview, imageCapture, analysis)
                p.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            analysis.clearAnalyzer()
            provider?.unbind(preview, imageCapture, analysis)
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

/**
 * Scatto limitato a circa 2560 × 1920: sui sensori da 12–50 MP CameraX sceglierebbe l'uscita più grande
 * e toBitmap() la decodificherebbe intera (decine o centinaia di MB). Prima la misura più vicina sotto, poi sopra.
 */
private fun captureResolution() = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .setResolutionStrategy(
        ResolutionStrategy(
            AndroidSize(MaxSide, MaxSide * 3 / 4),
            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
        )
    )
    .build()

private fun ratio43() = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Scatta e consegna al ViewModel una bitmap dritta (e specchiata per la frontale, come l'anteprima). */
private fun takePhoto(imageCapture: ImageCapture, mirror: Boolean, viewModel: PhotoCaptureViewModel) {
    imageCapture.takePicture(
        Dispatchers.Default.asExecutor(),
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bitmap = try {
                    image.toUprightBitmap(mirror)
                } catch (e: Exception) {
                    null
                } catch (e: OutOfMemoryError) {
                    null
                } finally {
                    image.close()
                }
                if (bitmap == null) viewModel.onCaptureFailed() else viewModel.capture(bitmap)
            }

            override fun onError(exception: ImageCaptureException) = viewModel.onCaptureFailed()
        },
    )
}

/**
 * ImageProxy JPEG -> Bitmap dritta: ruota di rotationDegrees (rotazione oraria che la raddrizza),
 * specchia in orizzontale per la frontale e riduce il lato lungo a [MaxSide] in un solo passaggio.
 */
private fun ImageProxy.toUprightBitmap(mirror: Boolean): Bitmap {
    val source = toBitmap()
    val scale = (MaxSide.toFloat() / max(source.width, source.height)).coerceAtMost(1f)
    val rotation = imageInfo.rotationDegrees
    if (rotation == 0 && !mirror && scale == 1f) return source
    val matrix = Matrix().apply {
        postRotate(rotation.toFloat())
        postScale(if (mirror) -scale else scale, scale)
    }
    val upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    if (upright !== source) source.recycle()
    return upright
}

private val SampleChecks = listOf(
    CaptureCheck("light", "Luce frontale e uniforme", CheckStatus.OK, "Equilibrio tra i due lati 91%"),
    CaptureCheck("shadows", "Niente ombre dure", CheckStatus.WARN, "Bordi duri sul 14% del corpo"),
    CaptureCheck("exposure", "Esposizione", CheckStatus.OK, "Luminosità del corpo 52%"),
    CaptureCheck("framing", "Corpo intero nell'inquadratura", CheckStatus.FAIL, "Testa o piedi fuori dall'inquadratura"),
    CaptureCheck("distance", "Stessa distanza dell'ultima foto", CheckStatus.OK, "Differenza 3%"),
)

@Composable
private fun SamplePhotoCapture(state: CaptureState = CaptureState.Countdown(3)) = PhotoCaptureContent(
    pose = CapturePose.FRONT,
    checks = SampleChecks,
    state = state,
    shutterMode = ShutterMode.WHEN_READY,
    permission = CameraPermission.Granted,
    onBack = {}, onSwitchCamera = {}, switchLabel = "Usa la fotocamera posteriore",
    onSelectPose = {}, onSelectMode = {}, onCancelCountdown = {}, onShoot = {}, onGallery = {}, onRetryPermission = {}, onDismissError = {},
)

@Preview(name = "Scatta foto · scuro", widthDp = 380, heightDp = 820)
@Composable
private fun PhotoCaptureDarkPreview() = PlateauTheme(darkTheme = true) { SamplePhotoCapture() }

@Preview(name = "Scatta foto · chiaro", widthDp = 380, heightDp = 820)
@Composable
private fun PhotoCaptureLightPreview() = PlateauTheme(darkTheme = false) { SamplePhotoCapture(CaptureState.Idle) }
