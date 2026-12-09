package com.app.ecos

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.app.ecos.core.media.AndroidVideoFrameExtractor
import com.app.ecos.core.media.EcosExoPlayerController
import com.app.ecos.core.media.EcosVideoCache
import com.app.ecos.core.media.LocalTrackingQualityAnalyzer
import com.app.ecos.core.media.Media3VideoTranscoder
import com.app.ecos.core.print.AndroidPrintPdfGenerator
import com.app.ecos.core.print.EcosFileShareHelper
import com.app.ecos.data.remote.EcosMediaCacheManager
import com.app.ecos.data.repository.CloudEchoTargetRepository
import com.app.ecos.data.repository.FirebaseAuthRepository
import com.app.ecos.data.repository.FirestoreAlbumRepository
import com.app.ecos.data.repository.FirestoreGuestAccessRepository
import com.app.ecos.presentation.albums.AlbumsScreen
import com.app.ecos.presentation.albums.AlbumsViewModel
import com.app.ecos.presentation.ar.ArScreen
import com.app.ecos.presentation.ar.ArViewModel
import com.app.ecos.presentation.auth.AuthScreen
import com.app.ecos.presentation.auth.AuthViewModel
import com.app.ecos.presentation.create.CreateEchoScreen
import com.app.ecos.presentation.create.CreateEchoViewModel
import com.app.ecos.presentation.guest.GuestJoinScreen
import com.app.ecos.presentation.guest.GuestJoinViewModel
import com.app.ecos.presentation.home.HomeScreen
import com.app.ecos.presentation.library.MyEchoesScreen
import com.app.ecos.presentation.library.MyEchoesViewModel
import com.app.ecos.ui.theme.EcosTheme
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class EcosDestination {
    HOME,
    ALBUMS,
    SCANNER,
    CREATE_STUDIO,
    MY_ECHOES,
    GUEST_JOIN
}

class MainActivity : ComponentActivity() {

    private val mediaCacheManager: EcosMediaCacheManager by lazy {
        EcosMediaCacheManager(context = applicationContext)
    }

    private val authRepository: FirebaseAuthRepository by lazy {
        FirebaseAuthRepository(context = applicationContext)
    }

    private val albumRepository: FirestoreAlbumRepository by lazy {
        FirestoreAlbumRepository(
            context = applicationContext,
            mediaCacheManager = mediaCacheManager
        )
    }

    private val guestAccessRepository: FirestoreGuestAccessRepository by lazy {
        FirestoreGuestAccessRepository(
            authRepository = authRepository,
            albumRepository = albumRepository
        )
    }

    private val targetRepository: CloudEchoTargetRepository by lazy {
        CloudEchoTargetRepository(
            authRepository = authRepository,
            albumRepository = albumRepository,
            mediaCacheManager = mediaCacheManager
        )
    }

    private val pdfGenerator: AndroidPrintPdfGenerator by lazy {
        AndroidPrintPdfGenerator()
    }

    private val fileShareHelper: EcosFileShareHelper by lazy {
        EcosFileShareHelper(context = this)
    }

    private val authViewModel: AuthViewModel by lazy {
        ViewModelProvider(
            this,
            AuthViewModel.factory(authRepository = authRepository)
        )[AuthViewModel::class.java]
    }

    private val albumsViewModel: AlbumsViewModel by lazy {
        ViewModelProvider(
            this,
            AlbumsViewModel.factory(
                authRepository = authRepository,
                albumRepository = albumRepository,
                guestAccessRepository = guestAccessRepository
            )
        )[AlbumsViewModel::class.java]
    }

    private val guestJoinViewModel: GuestJoinViewModel by lazy {
        ViewModelProvider(
            this,
            GuestJoinViewModel.factory(guestAccessRepository = guestAccessRepository)
        )[GuestJoinViewModel::class.java]
    }

    private val arViewModel: ArViewModel by lazy {
        ViewModelProvider(
            this,
            ArViewModel.provideFactory(
                repository = targetRepository,
                playbackController = EcosExoPlayerController(applicationContext)
            )
        )[ArViewModel::class.java]
    }

    private val createEchoViewModel: CreateEchoViewModel by lazy {
        ViewModelProvider(
            this,
            CreateEchoViewModel.factory(
                frameExtractor = AndroidVideoFrameExtractor(applicationContext),
                qualityAnalyzer = LocalTrackingQualityAnalyzer(),
                videoTranscoder = Media3VideoTranscoder(applicationContext),
                pdfGenerator = pdfGenerator,
                targetRepository = targetRepository,
                stagingRootDir = File(cacheDir, "ecos_staging"),
                createPdfOutputFile = fileShareHelper::createPrintPdfOutputFile
            )
        )[CreateEchoViewModel::class.java]
    }

    private val myEchoesViewModel: MyEchoesViewModel by lazy {
        ViewModelProvider(
            this,
            MyEchoesViewModel.factory(
                targetRepository = targetRepository,
                pdfGenerator = pdfGenerator,
                createPdfOutputFile = fileShareHelper::createPrintPdfOutputFile
            )
        )[MyEchoesViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fileShareHelper.cleanupStaleCaptures()

        if (savedInstanceState == null) {
            val hadAnonymousSession = authRepository.currentUser.value?.isAnonymous == true
            authRepository.signOutAnonymousOnColdStart()
            guestAccessRepository.clearInMemorySession()
            if (hadAnonymousSession) {
                albumRepository.selectActiveAlbum(null)
                lifecycleScope.launch {
                    mediaCacheManager.clearAll()
                    EcosVideoCache.getInstance(applicationContext).clearAll()
                }
            }
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            EcosTheme {
                val currentUser by authViewModel.currentUser.collectAsStateWithLifecycle()
                val authUiState by authViewModel.uiState.collectAsStateWithLifecycle()
                val albumsUiState by albumsViewModel.uiState.collectAsStateWithLifecycle()
                val myEchoesState by myEchoesViewModel.uiState.collectAsStateWithLifecycle()
                val guestSession by guestJoinViewModel.activeGuestSession.collectAsStateWithLifecycle()

                var destination by rememberSaveable { mutableStateOf(EcosDestination.HOME) }
                var studioReturnDestination by rememberSaveable { mutableStateOf(EcosDestination.HOME) }
                var hasInitializedScanner by rememberSaveable { mutableStateOf(false) }

                val isAuthenticatedOwner = currentUser != null && !currentUser!!.isAnonymous
                val isActiveGuest = currentUser != null && currentUser!!.isAnonymous && guestSession != null
                val hasActiveAccess = isAuthenticatedOwner || isActiveGuest
                val isScannerActive = hasActiveAccess && destination == EcosDestination.SCANNER

                LaunchedEffect(hasActiveAccess) {
                    if (!hasActiveAccess) {
                        if (destination != EcosDestination.GUEST_JOIN) {
                            destination = EcosDestination.HOME
                        }
                        mediaCacheManager.clearAll()
                        EcosVideoCache.getInstance(applicationContext).clearAll()
                    }
                }

                fun openScanner() {
                    hasInitializedScanner = true
                    destination = EcosDestination.SCANNER
                }

                fun openGuestJoin() {
                    arViewModel.onScannerInactive()
                    guestJoinViewModel.resetForm()
                    destination = EcosDestination.GUEST_JOIN
                }

                fun openCreateStudio(returnTo: EcosDestination) {
                    if (createEchoViewModel.uiState.value.createdResult != null) {
                        createEchoViewModel.startNewEcho()
                    }
                    studioReturnDestination = returnTo
                    destination = EcosDestination.CREATE_STUDIO
                }

                val visitorExpiresLabel = remember(guestSession?.expiresAtMillis) {
                    guestSession?.expiresAtMillis?.let { millis ->
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (hasInitializedScanner) {
                        ArScreen(
                            viewModel = arViewModel,
                            isScreenActive = isScannerActive,
                            onBackClick = { destination = EcosDestination.HOME },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isScannerActive) 1f else 0f)
                                .alpha(if (isScannerActive) 1f else 0f)
                        )
                    }

                    if (destination == EcosDestination.GUEST_JOIN) {
                        GuestJoinScreen(
                            viewModel = guestJoinViewModel,
                            isSwitchingRoom = isActiveGuest,
                            onBack = {
                                destination = EcosDestination.HOME
                            },
                            onJoinedSuccess = {
                                openScanner()
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(4f)
                        )
                    } else if (!hasActiveAccess) {
                        AuthScreen(
                            uiState = authUiState,
                            onSignInWithGoogle = authViewModel::signInWithGoogle,
                            onEnterAsVisitor = ::openGuestJoin,
                            onDismissError = authViewModel::clearError,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(3f)
                        )
                    } else if (!isScannerActive) {
                        val blockerInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                                .clickable(
                                    interactionSource = blockerInteraction,
                                    indication = null,
                                    onClick = {}
                                )
                        ) {
                            when (destination) {
                                EcosDestination.HOME -> {
                                    HomeScreen(
                                        savedEchoesCount = myEchoesState.targets.size,
                                        albumsCount = albumsUiState.albums.size,
                                        activeAlbumName = if (isActiveGuest) {
                                            guestSession?.activeAlbumName
                                        } else {
                                            albumsUiState.activeAlbum?.name
                                        },
                                        userName = if (isActiveGuest) null else currentUser?.firstName,
                                        isVisitorMode = isActiveGuest,
                                        visitorSessionExpiresLabel = visitorExpiresLabel,
                                        onOpenScanner = ::openScanner,
                                        onOpenAlbums = { destination = EcosDestination.ALBUMS },
                                        onCreateEcho = { openCreateStudio(EcosDestination.HOME) },
                                        onOpenMyEchoes = { destination = EcosDestination.MY_ECHOES },
                                        onScanAnotherRoomQr = if (isActiveGuest) ::openGuestJoin else null,
                                        onSignOut = {
                                            arViewModel.onScannerInactive()
                                            if (isActiveGuest) {
                                                guestJoinViewModel.endGuestSession()
                                            } else {
                                                albumRepository.selectActiveAlbum(null)
                                                authViewModel.signOut()
                                            }
                                        }
                                    )
                                }

                                EcosDestination.ALBUMS -> {
                                    AlbumsScreen(
                                        viewModel = albumsViewModel,
                                        onBack = { destination = EcosDestination.HOME }
                                    )
                                }

                                EcosDestination.CREATE_STUDIO -> {
                                    CreateEchoScreen(
                                        viewModel = createEchoViewModel,
                                        fileShareHelper = fileShareHelper,
                                        onBackToScanner = { destination = studioReturnDestination },
                                        backLabel = if (studioReturnDestination == EcosDestination.MY_ECHOES) {
                                            "← Meus Ecos"
                                        } else {
                                            "← Início"
                                        }
                                    )
                                }

                                EcosDestination.MY_ECHOES -> {
                                    MyEchoesScreen(
                                        viewModel = myEchoesViewModel,
                                        fileShareHelper = fileShareHelper,
                                        activeAlbumName = albumsUiState.activeAlbum?.name,
                                        onBack = { destination = EcosDestination.HOME },
                                        onCreateNewEcho = { openCreateStudio(EcosDestination.MY_ECHOES) }
                                    )
                                }

                                EcosDestination.SCANNER,
                                EcosDestination.GUEST_JOIN -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}