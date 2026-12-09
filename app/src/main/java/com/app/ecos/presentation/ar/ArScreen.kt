package com.app.ecos.presentation.ar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ecos.core.ar.AugmentedImageDatabaseBuilder
import com.app.ecos.core.ar.VideoProjectionPlane
import com.app.ecos.core.media.SlotStateMap
import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.presentation.components.ActiveAuraBorder
import com.app.ecos.presentation.components.CameraPermissionScreen
import com.app.ecos.presentation.components.EcosHud
import com.app.ecos.presentation.components.LivingReticle
import com.app.ecos.ui.theme.EcosGradients
import com.app.ecos.ui.theme.EcosPalette
import com.google.ar.core.AugmentedImage
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Config
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.ar.ARScene
import io.github.sceneview.math.Position
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun ArScreen(
    viewModel: ArViewModel,
    isScreenActive: Boolean,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val targets by viewModel.targets.collectAsStateWithLifecycle()
    val slotStates by viewModel.slotStates.collectAsStateWithLifecycle()

    val isTargetLocked = isScreenActive &&
            uiState.hasCameraPermission &&
            uiState.trackingStatus == TrackingStatus.TARGET_LOCKED &&
            uiState.isAnyVideoFrameReady

    val targetsSignature = remember(targets) {
        targets.joinToString(separator = "|") { target ->
            "${target.id}:${target.targetImage}:${target.format.name}:${target.effectiveOrientation.name}"
        }
    }

    BackHandler(enabled = isScreenActive && onBackClick != null) {
        viewModel.onScannerInactive()
        onBackClick?.invoke()
    }

    ImmersiveSystemBarsEffect(isImmersive = isTargetLocked)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onCameraPermissionChanged(granted)
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onCameraPermissionChanged(granted)
    }

    LaunchedEffect(isScreenActive) {
        if (!isScreenActive) {
            viewModel.onScannerInactive()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.onScannerInactive()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.onScannerInactive()
        }
    }

    if (!uiState.hasCameraPermission) {
        CameraPermissionScreen(
            onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            modifier = modifier
        )
        return
    }

    val scannerLifecycleOwner = rememberScannerLifecycleOwner(isActive = isScreenActive)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EcosPalette.DeepNight)
    ) {
        CompositionLocalProvider(LocalLifecycleOwner provides scannerLifecycleOwner) {
            ArCameraViewport(
                targets = targets,
                targetsSignature = targetsSignature,
                slotStates = slotStates,
                maxSlots = viewModel.maxSimultaneousSlots,
                isScreenActive = isScreenActive,
                onSlotSurfaceChanged = viewModel::onSlotSurfaceChanged,
                onVisibleTargetsUpdated = viewModel::onVisibleTargetsUpdated,
                onAllTargetsLost = viewModel::onAllTargetsLost,
                onArError = viewModel::onArError,
                modifier = Modifier.fillMaxSize()
            )
        }

        ActiveAuraBorder(
            isActive = isTargetLocked,
            modifier = Modifier.fillMaxSize()
        )

        LivingReticle(
            status = uiState.trackingStatus,
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = isScreenActive && uiState.isPreparingVideo,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            PreparingEchoPill()
        }

        EcosHud(
            uiState = uiState,
            hasTargets = targets.isNotEmpty(),
            onBackClick = onBackClick?.let { back ->
                {
                    viewModel.onScannerInactive()
                    back()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun rememberScannerLifecycleOwner(isActive: Boolean): LifecycleOwner {
    val parentLifecycleOwner = LocalLifecycleOwner.current
    val scopedOwner = remember {
        object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle
                get() = registry
        }
    }

    var parentState by remember(parentLifecycleOwner) {
        mutableStateOf(parentLifecycleOwner.lifecycle.currentState)
    }

    DisposableEffect(parentLifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            parentState = parentLifecycleOwner.lifecycle.currentState
        }
        parentLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            parentLifecycleOwner.lifecycle.removeObserver(observer)
            if (scopedOwner.registry.currentState != Lifecycle.State.DESTROYED) {
                scopedOwner.registry.currentState = Lifecycle.State.DESTROYED
            }
        }
    }

    LaunchedEffect(isActive, parentState) {
        val targetState = when {
            parentState == Lifecycle.State.DESTROYED -> Lifecycle.State.DESTROYED
            !parentState.isAtLeast(Lifecycle.State.CREATED) -> Lifecycle.State.INITIALIZED
            !parentState.isAtLeast(Lifecycle.State.STARTED) -> Lifecycle.State.CREATED
            isActive && parentState.isAtLeast(Lifecycle.State.RESUMED) -> Lifecycle.State.RESUMED
            else -> Lifecycle.State.STARTED
        }

        if (targetState == Lifecycle.State.RESUMED &&
            scopedOwner.registry.currentState != Lifecycle.State.RESUMED
        ) {
            if (scopedOwner.registry.currentState < Lifecycle.State.STARTED) {
                scopedOwner.registry.currentState = Lifecycle.State.STARTED
            }
            // Aguarda a liberação completa do hardware por outro consumidor (ex.: CameraX do leitor QR)
            delay(250L)
        }

        if (scopedOwner.registry.currentState != targetState) {
            scopedOwner.registry.currentState = targetState
        }
    }

    return scopedOwner
}

@Composable
private fun PreparingEchoPill() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(EcosPalette.DeepNight.copy(alpha = 0.78f))
            .border(1.2.dp, EcosGradients.LivingEcho, RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            color = EcosPalette.AuraCyan,
            strokeWidth = 2.2.dp,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "Sincronizando memória...",
            style = MaterialTheme.typography.labelMedium,
            color = EcosPalette.MistWhite,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ImmersiveSystemBarsEffect(isImmersive: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return

    val window = remember(view) { view.context.findActivity()?.window } ?: return
    val controller = remember(window, view) {
        WindowCompat.getInsetsController(window, view)
    }

    LaunchedEffect(isImmersive) {
        if (isImmersive) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(controller) {
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun ArCameraViewport(
    targets: List<ArTargetMedia>,
    targetsSignature: String,
    slotStates: SlotStateMap,
    maxSlots: Int,
    isScreenActive: Boolean,
    onSlotSurfaceChanged: (Int, android.view.Surface?) -> Unit,
    onVisibleTargetsUpdated: (List<String>, String?) -> Unit,
    onAllTargetsLost: () -> Unit,
    onArError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val engine = rememberEngine()
    val materialLoader = rememberMaterialLoader(engine)
    val databaseBuilder = remember(context) { AugmentedImageDatabaseBuilder(context) }

    val latestTargets by rememberUpdatedState(targets)
    val latestTargetsSignature by rememberUpdatedState(targetsSignature)
    val latestSlotStates by rememberUpdatedState(slotStates)
    val latestIsActive by rememberUpdatedState(isScreenActive)
    val latestTargetsById by rememberUpdatedState(
        remember(targets) { targets.associateBy(ArTargetMedia::id) }
    )

    var arSession by remember { mutableStateOf<Session?>(null) }
    var configuredSignature by remember { mutableStateOf<String?>(null) }
    var pendingDatabase by remember { mutableStateOf<Pair<String, AugmentedImageDatabase?>?>(null) }

    LaunchedEffect(arSession, targetsSignature, isScreenActive) {
        if (!isScreenActive) return@LaunchedEffect
        val session = arSession ?: return@LaunchedEffect
        if (configuredSignature == targetsSignature) return@LaunchedEffect

        if (latestTargets.isEmpty()) {
            pendingDatabase = targetsSignature to null
            return@LaunchedEffect
        }

        try {
            val database = databaseBuilder.buildAsync(session, latestTargets)
            pendingDatabase = targetsSignature to database
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            onArError(
                error.localizedMessage
                    ?: "Não foi possível preparar o banco de imagens do scanner."
            )
        }
    }

    val videoPlanes = remember(engine, materialLoader, maxSlots) {
        List(maxSlots) { VideoProjectionPlane(engine = engine, materialLoader = materialLoader) }
    }

    val sceneNodes = remember(videoPlanes) { videoPlanes.map { it.node } }

    DisposableEffect(videoPlanes) {
        videoPlanes.forEachIndexed { index, plane ->
            onSlotSurfaceChanged(index, plane.surface)
        }
        onDispose {
            videoPlanes.forEachIndexed { index, plane ->
                onSlotSurfaceChanged(index, null)
                plane.release()
            }
        }
    }

    ARScene(
        modifier = modifier,
        childNodes = sceneNodes,
        engine = engine,
        materialLoader = materialLoader,
        planeRenderer = false,
        sessionConfiguration = { session, config ->
            config.focusMode = Config.FocusMode.AUTO
            config.planeFindingMode = Config.PlaneFindingMode.DISABLED
            config.lightEstimationMode = Config.LightEstimationMode.DISABLED
            arSession = session
        },
        onSessionFailed = { exception ->
            onArError(
                exception.localizedMessage
                    ?: "Não foi possível iniciar a câmera de Realidade Aumentada."
            )
        },
        onSessionUpdated = { session, frame ->
            if (arSession !== session) {
                arSession = session
            }

            pendingDatabase?.let { (signature, database) ->
                pendingDatabase = null
                runCatching {
                    val config = session.config
                    config.augmentedImageDatabase = database ?: AugmentedImageDatabase(session)
                    session.configure(config)
                    configuredSignature = signature
                }.onFailure { error ->
                    onArError(
                        error.localizedMessage
                            ?: "Não foi possível atualizar o banco de fotos do scanner."
                    )
                }
            }

            if (!latestIsActive ||
                configuredSignature != latestTargetsSignature ||
                latestTargets.isEmpty()
            ) {
                videoPlanes.forEach { it.hide() }
                onAllTargetsLost()
                return@ARScene
            }

            val trackedImages = runCatching {
                findActivelyTrackedImages(
                    session = session,
                    cameraPose = frame.camera.pose,
                    validTargetIds = latestTargetsById.keys,
                    maxCount = maxSlots
                )
            }.getOrDefault(emptyList())

            if (trackedImages.isEmpty()) {
                videoPlanes.forEach { it.hide() }
                onAllTargetsLost()
                return@ARScene
            }

            val orderedIds = trackedImages.map(AugmentedImage::getName)
            val audioFocusTargetId = orderedIds.firstOrNull()
            onVisibleTargetsUpdated(orderedIds, audioFocusTargetId)

            val usedSlots = HashSet<Int>(trackedImages.size)
            val currentSlots = latestSlotStates

            trackedImages.forEach { image ->
                val slotState = currentSlots[image.name] ?: return@forEach
                val plane = videoPlanes.getOrNull(slotState.slotIndex) ?: return@forEach
                usedSlots.add(slotState.slotIndex)

                val target = latestTargetsById[image.name]
                val width = image.extentX.takeIf { it > 0f }
                    ?: target?.physicalWidthMeters
                    ?: 0.10f
                val height = image.extentZ.takeIf { it > 0f }
                    ?: target?.physicalHeightMeters
                    ?: 0.15f

                val pose = image.centerPose
                plane.updatePoseAndDimensions(
                    position = Position(pose.tx(), pose.ty(), pose.tz()),
                    poseQuaternion = Quaternion(pose.qx(), pose.qy(), pose.qz(), pose.qw()),
                    widthMeters = width,
                    heightMeters = height,
                    videoRotationDegrees = slotState.videoRotationDegrees,
                    isVisible = slotState.isFrameReady
                )
            }

            videoPlanes.forEachIndexed { index, plane ->
                if (index !in usedSlots) {
                    plane.hide()
                }
            }
        }
    )
}

private fun findActivelyTrackedImages(
    session: Session,
    cameraPose: Pose,
    validTargetIds: Set<String>,
    maxCount: Int
): List<AugmentedImage> {
    return session
        .getAllTrackables(AugmentedImage::class.java)
        .asSequence()
        .filter { image ->
            image.name in validTargetIds &&
                    image.trackingState == TrackingState.TRACKING &&
                    image.trackingMethod == AugmentedImage.TrackingMethod.FULL_TRACKING
        }
        .sortedBy { image ->
            val dx = image.centerPose.tx() - cameraPose.tx()
            val dy = image.centerPose.ty() - cameraPose.ty()
            val dz = image.centerPose.tz() - cameraPose.tz()
            dx * dx + dy * dy + dz * dz
        }
        .take(maxCount)
        .toList()
}