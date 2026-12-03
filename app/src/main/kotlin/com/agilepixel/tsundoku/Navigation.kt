package com.agilepixel.tsundoku

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import java.time.LocalDate
import com.agilepixel.tsundoku.auth.AuthState
import com.agilepixel.tsundoku.auth.AuthUiState
import com.agilepixel.tsundoku.auth.AuthViewModel
import com.agilepixel.tsundoku.auth.SignedInUser
import com.agilepixel.tsundoku.ui.account.AccountScreen
import com.agilepixel.tsundoku.ui.account.ReviewSettingsViewModel
import com.agilepixel.tsundoku.ui.finished.FinishedScreen
import com.agilepixel.tsundoku.ui.finished.FinishedViewModel
import com.agilepixel.tsundoku.ui.log.ReadingLogScreen
import com.agilepixel.tsundoku.ui.log.ReadingLogViewModel
import com.agilepixel.tsundoku.ui.plan.PlanScreen
import com.agilepixel.tsundoku.ui.plan.PlanViewModel
import com.agilepixel.tsundoku.ui.addbook.AddBookScreen
import com.agilepixel.tsundoku.ui.addbook.AddBookViewModel
import com.agilepixel.tsundoku.ui.addbook.ScannerOrPermission
import com.agilepixel.tsundoku.ui.editbook.EditBookScreen
import com.agilepixel.tsundoku.ui.editbook.EditBookViewModel
import com.agilepixel.tsundoku.ui.shelf.ShelfScreen
import com.agilepixel.tsundoku.ui.session.SessionScreen
import com.agilepixel.tsundoku.ui.session.SessionViewModel
import com.agilepixel.tsundoku.ui.shelf.ShelfViewModel
import com.agilepixel.tsundoku.ui.startbook.StartBookScreen
import com.agilepixel.tsundoku.ui.startbook.StartBookViewModel
import com.agilepixel.tsundoku.ui.today.TodayScreen
import com.agilepixel.tsundoku.ui.today.TodayViewModel
import com.agilepixel.tsundoku.ui.welcome.WelcomeScreen

/**
 * The sign-in gate. A reader who is not signed in sees only the welcome screen; everything else in
 * the app sits behind it.
 */
@Composable
fun AppRoot(viewModel: AuthViewModel = hiltViewModel()) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  // The Activity: Google's account sheet needs one to attach to.
  val context = LocalContext.current

  when (val auth = state.auth) {
    AuthState.Loading -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {}
    AuthState.SignedOut ->
      WelcomeScreen(
        busy = state.busy,
        message = state.message,
        onContinueWithGoogle = { viewModel.signIn(context) },
      )
    is AuthState.SignedIn ->
      MainNavigation(
        user = auth.user,
        state = state,
        onSignOut = viewModel::signOut,
        onDeleteAccount = { viewModel.deleteAccount(context) },
      )
  }
}

/** One of the main areas shown in the bottom bar. */
private data class Area(val key: NavKey, val label: Int, val icon: ImageVector)

private val areas =
  listOf(
    Area(Today, R.string.nav_today, Icons.Filled.Home),
    Area(Shelf, R.string.nav_shelf, Icons.AutoMirrored.Filled.List),
    Area(Plan, R.string.nav_plan, Icons.Filled.DateRange),
    Area(Account, R.string.nav_account, Icons.Filled.AccountCircle),
  )

/** The signed-in app: the main areas behind a bottom bar, with other screens opened on top of them. */
@Composable
private fun MainNavigation(
  user: SignedInUser,
  state: AuthUiState,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit,
) {
  val backStack = rememberNavBackStack(Today)
  val back: () -> Unit = { backStack.removeLastOrNull() }
  val current = backStack.lastOrNull()

  Scaffold(
    bottomBar = {
      // The bar belongs to the main areas; a task such as a reading session has the screen to itself.
      if (areas.any { it.key == current }) {
        NavigationBar {
          areas.forEach { area ->
            NavigationBarItem(
              selected = area.key == current,
              onClick = {
                if (area.key != current) {
                  backStack.clear()
                  backStack.add(area.key)
                }
              },
              icon = { Icon(area.icon, contentDescription = null) },
              label = { Text(stringResource(area.label)) },
              colors =
                NavigationBarItemDefaults.colors(
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
          }
        }
      }
    }
  ) { padding ->
    NavDisplay(
      backStack = backStack,
      modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
      onBack = back,
      // Each screen keeps its own saved state and its own view model, cleared when it is closed.
      entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
      entryProvider =
        entryProvider {
          entry<Today> {
            val viewModel: TodayViewModel = hiltViewModel()
            val todayState by viewModel.state.collectAsStateWithLifecycle()
            TodayScreen(
              state = todayState,
              today = LocalDate.now(),
              onStartSession = { backStack.add(Session(it, timed = true)) },
              onLogPages = { backStack.add(Session(it, timed = false)) },
              onChangePlan = { backStack.add(StartBook(it)) },
              onOpenBook = { backStack.add(EditBook(it)) },
              onOpenLog = { backStack.add(ReadingLog) },
              onStartBook = { backStack.add(StartBook(it)) },
              onOpenShelf = {
                backStack.clear()
                backStack.add(Shelf)
              },
              onAddBook = { backStack.add(AddBook) },
            )
          }
          entry<Shelf> {
            val viewModel: ShelfViewModel = hiltViewModel()
            val books by viewModel.books.collectAsStateWithLifecycle()
            ShelfScreen(
              books = books,
              onAddBook = { backStack.add(AddBook) },
              onOpenBook = { backStack.add(EditBook(it)) },
              onStartBook = { backStack.add(StartBook(it)) },
            )
          }
          entry<AddBook> {
            val viewModel: AddBookViewModel = hiltViewModel()
            val addState by viewModel.state.collectAsStateWithLifecycle()
            AddBookScreen(
              state = addState,
              onBack = back,
              onTypedIsbnChange = viewModel::onTypedIsbnChange,
              onSubmitTypedIsbn = viewModel::onSubmitTypedIsbn,
              onStartPageChange = viewModel::onStartPageChange,
              onAddToShelf = viewModel::onAddToShelf,
              onDismiss = viewModel::onDismiss,
              onRetryLookup = viewModel::onRetryLookup,
              camera = { modifier -> ScannerOrPermission(onBarcode = viewModel::onBarcode, modifier = modifier) },
            )
          }
          entry<EditBook> { key ->
            val viewModel: EditBookViewModel = hiltViewModel()
            LaunchedEffect(key.bookId) { viewModel.load(key.bookId) }
            val editState by viewModel.state.collectAsStateWithLifecycle()
            EditBookScreen(
              state = editState,
              onBack = back,
              onTitleChange = viewModel::onTitleChange,
              onAuthorsChange = viewModel::onAuthorsChange,
              onPageCountChange = viewModel::onPageCountChange,
              onAddChapter = viewModel::onAddChapter,
              onRemoveChapter = viewModel::onRemoveChapter,
              onChapterPageChange = viewModel::onChapterPageChange,
              onChapterTitleChange = viewModel::onChapterTitleChange,
              onSuggestChapters = viewModel::onSuggestChapters,
              onSave = viewModel::onSave,
              onSetAside = viewModel::onSetAside,
              onRemove = viewModel::onRemove,
            )
            // Once the book has been set aside or removed there is nothing left to edit here.
            LaunchedEffect(editState.left) { if (editState.left) back() }
          }
          entry<StartBook> { key ->
            val viewModel: StartBookViewModel = hiltViewModel()
            LaunchedEffect(key.bookId) { viewModel.load(key.bookId) }
            val startState by viewModel.state.collectAsStateWithLifecycle()
            // Once started, go to Today, where the first target is waiting.
            LaunchedEffect(startState.started) {
              if (startState.started) {
                backStack.clear()
                backStack.add(Today)
              }
            }
            StartBookScreen(
              state = startState,
              onBack = back,
              onToggleReadingDay = viewModel::onToggleReadingDay,
              onToggleLongerDay = viewModel::onToggleLongerDay,
              onCurrentPageChange = viewModel::onCurrentPageChange,
              onPickFinishDate = viewModel::onPickFinishDate,
              onUseSuggestedDate = viewModel::onUseSuggestedDate,
              onAddDetails = {
                back()
                backStack.add(EditBook(key.bookId))
              },
              onStart = viewModel::onStart,
            )
          }
          entry<Session> { key ->
            val viewModel: SessionViewModel = hiltViewModel()
            LaunchedEffect(key) { viewModel.load(key.bookId, key.timed) }
            val sessionState by viewModel.state.collectAsStateWithLifecycle()
            SessionScreen(
              state = sessionState,
              onBack = back,
              onPause = viewModel::onPause,
              onResume = viewModel::onResume,
              onFinishReading = viewModel::onFinishReading,
              onReachedPageChange = viewModel::onReachedPageChange,
              onMinutesChange = viewModel::onMinutesChange,
              onSave = viewModel::onSave,
              onDone = { finishedBook ->
                back()
                if (finishedBook) backStack.add(Finished(key.bookId))
              },
            )
          }
          entry<ReadingLog> {
            val viewModel: ReadingLogViewModel = hiltViewModel()
            val logState by viewModel.state.collectAsStateWithLifecycle()
            ReadingLogScreen(state = logState, onBack = back, onRemove = viewModel::onRemove)
          }
          entry<Plan> {
            val viewModel: PlanViewModel = hiltViewModel()
            val planState by viewModel.state.collectAsStateWithLifecycle()
            PlanScreen(state = planState, onChooseGoal = viewModel::onChooseGoal, onOpenBook = { backStack.add(EditBook(it)) })
          }
          entry<Finished> { key ->
            val viewModel: FinishedViewModel = hiltViewModel()
            LaunchedEffect(key.bookId) { viewModel.load(key.bookId) }
            val finishedState by viewModel.state.collectAsStateWithLifecycle()
            val uriHandler = LocalUriHandler.current
            FinishedScreen(
              state = finishedState,
              // A link the phone cannot open is not worth interrupting the reader for.
              onOpenLink = { url -> runCatching { uriHandler.openUri(url) } },
              onStartBook = {
                back()
                backStack.add(StartBook(it))
              },
              onFlag = viewModel::onFlag,
              onDone = back,
            )
          }
          entry<Account> {
            val reviewViewModel: ReviewSettingsViewModel = hiltViewModel()
            val reviewSites by reviewViewModel.enabled.collectAsStateWithLifecycle()
            AccountScreen(
              reviewSites = reviewSites,
              onToggleReviewSite = reviewViewModel::onToggle,
              remindersOn = reviewViewModel.remindersOn.collectAsStateWithLifecycle().value,
              onSetReminders = reviewViewModel::onSetReminders,
              user = user,
              busy = state.busy,
              message = state.message,
              onSignOut = onSignOut,
              onDeleteAccount = onDeleteAccount,
            )
          }
        },
    )
  }
}
