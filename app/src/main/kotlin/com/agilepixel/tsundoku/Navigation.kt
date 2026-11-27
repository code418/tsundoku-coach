package com.agilepixel.tsundoku

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.agilepixel.tsundoku.auth.AuthState
import com.agilepixel.tsundoku.auth.AuthUiState
import com.agilepixel.tsundoku.auth.AuthViewModel
import com.agilepixel.tsundoku.auth.SignedInUser
import com.agilepixel.tsundoku.ui.account.AccountScreen
import com.agilepixel.tsundoku.ui.addbook.AddBookScreen
import com.agilepixel.tsundoku.ui.addbook.AddBookViewModel
import com.agilepixel.tsundoku.ui.addbook.ScannerOrPermission
import com.agilepixel.tsundoku.ui.editbook.EditBookScreen
import com.agilepixel.tsundoku.ui.editbook.EditBookViewModel
import com.agilepixel.tsundoku.ui.shelf.ShelfScreen
import com.agilepixel.tsundoku.ui.shelf.ShelfViewModel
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

/** The signed-in app. Screens are added here as entries as they are built. */
@Composable
private fun MainNavigation(
  user: SignedInUser,
  state: AuthUiState,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit,
) {
  val backStack = rememberNavBackStack(Shelf)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    // Each screen keeps its own saved state and its own view model, cleared when it is closed.
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<Shelf> {
          val viewModel: ShelfViewModel = hiltViewModel()
          val books by viewModel.books.collectAsStateWithLifecycle()
          ShelfScreen(
            books = books,
            onAddBook = { backStack.add(AddBook) },
            onOpenBook = { backStack.add(EditBook(it)) },
            onOpenAccount = { backStack.add(Account) },
          )
        }
        entry<AddBook> {
          val viewModel: AddBookViewModel = hiltViewModel()
          val addState by viewModel.state.collectAsStateWithLifecycle()
          AddBookScreen(
            state = addState,
            onBack = { backStack.removeLastOrNull() },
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
            onBack = { backStack.removeLastOrNull() },
            onTitleChange = viewModel::onTitleChange,
            onAuthorsChange = viewModel::onAuthorsChange,
            onPageCountChange = viewModel::onPageCountChange,
            onAddChapter = viewModel::onAddChapter,
            onRemoveChapter = viewModel::onRemoveChapter,
            onChapterPageChange = viewModel::onChapterPageChange,
            onChapterTitleChange = viewModel::onChapterTitleChange,
            onSuggestChapters = viewModel::onSuggestChapters,
            onSave = viewModel::onSave,
          )
        }
        entry<Account> {
          AccountScreen(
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
