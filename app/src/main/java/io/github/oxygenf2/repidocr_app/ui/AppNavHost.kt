package io.github.oxygenf2.repidocr_app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.oxygenf2.repidocr_app.ui.components.FieldToast
import io.github.oxygenf2.repidocr_app.ui.components.NavRoot
import io.github.oxygenf2.repidocr_app.ui.screens.BatchScreen
import io.github.oxygenf2.repidocr_app.ui.screens.CameraScreen
import io.github.oxygenf2.repidocr_app.ui.screens.EditScreen
import io.github.oxygenf2.repidocr_app.ui.screens.HistoryScreen
import io.github.oxygenf2.repidocr_app.ui.screens.HomeScreen
import io.github.oxygenf2.repidocr_app.ui.screens.RecognizingScreen
import io.github.oxygenf2.repidocr_app.ui.screens.ResultScreen
import io.github.oxygenf2.repidocr_app.ui.screens.ReviewScreen
import io.github.oxygenf2.repidocr_app.ui.screens.SettingsScreen

/** Route names double as back-stack entries; roots carry the bottom nav. */
object Routes {
    const val HOME = "home"
    const val BATCH = "batch"
    const val HISTORY = "history"
    const val CAMERA = "camera"
    const val REVIEW = "review"
    const val RECOGNIZING = "recognizing"
    const val RESULT = "result"
    const val EDIT = "edit"
    const val SETTINGS = "settings"
}

@Composable
fun AppNavHost(vm: AppViewModel) {
    val nav = rememberNavController()
    val toastRes by vm.toastRes.collectAsStateWithLifecycle()
    val engineState by vm.engineState.collectAsStateWithLifecycle()

    val toastMessage = toastRes?.let { id -> androidx.compose.ui.platform.LocalContext.current.getString(id) }
    androidx.compose.runtime.LaunchedEffect(toastRes) {
        if (toastRes != null) {
            kotlinx.coroutines.delay(4000)
            vm.consumeToast()
        }
    }

    fun navigateTop(target: NavRoot) {
        nav.navigate(when (target) {
            NavRoot.SCAN -> Routes.HOME
            NavRoot.BATCH -> Routes.BATCH
            NavRoot.HISTORY -> Routes.HISTORY
        }) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openResult() {
        nav.navigate(Routes.RESULT)
    }

    // React to completed batch items and batch insertions.
    val openResultEvent by vm.openResultEvent.collectAsStateWithLifecycle()
    val batchTick by vm.batchAddedTick.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(openResultEvent) {
        if (openResultEvent != null) {
            vm.openJobResult(openResultEvent!!)
            vm.consumeOpenResultEvent()
            openResult()
        }
    }
    androidx.compose.runtime.LaunchedEffect(batchTick) {
        if (batchTick > 0) navigateTop(NavRoot.BATCH)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            NavHost(navController = nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) {
                    HomeScreen(
                        vm = vm,
                        engineState = engineState,
                        onCapture = { nav.navigate(Routes.CAMERA) },
                        onOpenHistory = { vm.openHistoryEntry(it); openResult() },
                        onSettings = { nav.navigate(Routes.SETTINGS) },
                        onSeeAll = { navigateTop(NavRoot.HISTORY) },
                        onNavigateRoot = ::navigateTop,
                        onImageReady = { nav.navigate(Routes.REVIEW) },
                    )
                }
                composable(Routes.BATCH) {
                    BatchScreen(vm = vm, onOpenResult = { vm.openJobResult(it); openResult() }, onNavigateRoot = ::navigateTop)
                }
                composable(Routes.HISTORY) {
                    HistoryScreen(vm = vm, onOpenEntry = { vm.openHistoryEntry(it); openResult() }, onNavigateRoot = ::navigateTop)
                }
                composable(Routes.CAMERA) {
                    CameraScreen(vm = vm, onCaptured = { nav.navigate(Routes.REVIEW) }, onClose = { nav.popBackStack() })
                }
                composable(Routes.REVIEW) {
                    ReviewScreen(
                        vm = vm,
                        onRecognized = { nav.navigate(Routes.RECOGNIZING) { popUpTo(Routes.HOME) } },
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(Routes.RECOGNIZING) {
                    RecognizingScreen(
                        vm = vm,
                        onResult = {
                            nav.navigate(Routes.RESULT) { popUpTo(Routes.RECOGNIZING) { inclusive = true } }
                        },
                        onBack = {
                            nav.navigate(Routes.REVIEW) { popUpTo(Routes.RECOGNIZING) { inclusive = true } }
                        },
                        onExitToHome = { navigateTop(NavRoot.SCAN) },
                    )
                }
                composable(Routes.RESULT) {
                    ResultScreen(vm = vm, onEdit = { nav.navigate(Routes.EDIT) }, onClose = { nav.popBackStack() })
                }
                composable(Routes.EDIT) {
                    EditScreen(vm = vm, onClose = { nav.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(vm = vm, onClose = { nav.popBackStack() })
                }
            }

            FieldToast(
                message = toastMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
            )
        }
    }
}
