package top.jorinedu.yilinreading.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import top.jorinedu.yilinreading.AppContainer
import top.jorinedu.yilinreading.feature.bookshelf.BookshelfScreen
import top.jorinedu.yilinreading.feature.bookshelf.BookshelfViewModel
import top.jorinedu.yilinreading.feature.home.HomeScreen
import top.jorinedu.yilinreading.feature.home.HomeViewModel
import top.jorinedu.yilinreading.feature.study.StudyScreen
import top.jorinedu.yilinreading.feature.study.StudyViewModel
import top.jorinedu.yilinreading.feature.login.LoginScreen
import top.jorinedu.yilinreading.feature.login.LoginViewModel

@Composable
fun YilinNavHost(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = BookshelfDest) {
        composable<LoginDest> {
            val viewModel: LoginViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { LoginViewModel(container.authApi, container.authRepository) }
                },
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            LoginScreen(
                state = state,
                onUsernameChange = viewModel::onUsernameChange,
                onPasswordChange = viewModel::onPasswordChange,
                onSubmit = viewModel::submit,
                onBack = { navController.popBackStack() },
                onDone = { navController.popBackStack() },
            )
        }

        composable<BookshelfDest> {
            val viewModel: BookshelfViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        BookshelfViewModel(
                            manifestRepository = container.manifestRepository,
                            audioManager = container.bookAudioManager,
                            authRepository = container.authRepository,
                        )
                    }
                },
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            val downloadStates by viewModel.downloadStates.collectAsStateWithLifecycle()
            val loggedIn by viewModel.loggedIn.collectAsStateWithLifecycle()
            val openBook by viewModel.openBook.collectAsStateWithLifecycle()
            BookshelfScreen(
                state = state,
                downloadStates = downloadStates,
                openBook = openBook,
                onBookClick = viewModel::onBookClick,
                onOpenBook = { bookId -> navController.navigate(UnitsDest(bookId)) },
                onOpenBookHandled = viewModel::consumeOpen,
                onRefresh = viewModel::refresh,
                loggedIn = loggedIn,
                onAccount = {
                    if (loggedIn) viewModel.logout() else navController.navigate(LoginDest)
                },
            )
        }

        composable<UnitsDest> { entry ->
            val dest = entry.toRoute<UnitsDest>()
            val viewModel: HomeViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        HomeViewModel(
                            bookId = dest.bookId,
                            manifestRepository = container.manifestRepository,
                            contentRepository = container.contentRepository,
                        )
                    }
                },
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            HomeScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onUnitClick = { unitNo -> navController.navigate(StudyDest(dest.bookId, unitNo)) },
                onRetry = viewModel::retry,
            )
        }

        composable<StudyDest> { entry ->
            val dest = entry.toRoute<StudyDest>()
            val viewModel: StudyViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        StudyViewModel(
                            bookId = dest.bookId,
                            unitNo = dest.unitNo,
                            manifestRepository = container.manifestRepository,
                            contentRepository = container.contentRepository,
                            settingsRepository = container.settingsRepository,
                            audioPlayer = container.audioPlayer,
                            shadowing = container.shadowingController,
                        )
                    }
                },
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            val shadowingState by viewModel.shadowingState.collectAsStateWithLifecycle()
            StudyScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSectionSelect = viewModel::selectSection,
                onPartSelect = viewModel::selectPart,
                onLineClick = viewModel::onLineClick,
                onPlayPause = viewModel::onPlayPause,
                onNext = viewModel::onNext,
                onPrev = viewModel::onPrev,
                onSeek = viewModel::onSeek,
                onCycleLoop = viewModel::cycleLoopMode,
                onToggleCn = viewModel::toggleShowCn,
                onCycleMask = viewModel::cycleMaskMode,
                onCycleFont = viewModel::cycleFontScale,
                onPlayWord = viewModel::playWord,
                onPlayWordExample = viewModel::playWordExample,
                onWordClick = viewModel::onWordClick,
                onDismissWordSheet = viewModel::dismissWordSheet,
                onToggleWordPlayAll = viewModel::toggleWordPlayAll,
                onToggleDictation = viewModel::toggleDictation,
                shadowingState = shadowingState,
                onShadowingClick = viewModel::openShadowing,
                onCloseShadowing = viewModel::closeShadowing,
                onToggleShadowingRecord = viewModel::toggleShadowingRecording,
                onPlayShadowingOriginal = viewModel::playShadowingOriginal,
                onPlayShadowingMine = viewModel::playShadowingMine,
                onCompareShadowing = viewModel::compareShadowing,
                onScoreShadowing = viewModel::scoreShadowing,
            )
        }
    }
}
