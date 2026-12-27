package com.foldreader.app.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.foldreader.app.data.preferences.ReadingPreferencesStore
import com.foldreader.app.data.repository.BookRepository
import com.foldreader.app.domain.model.FoldState
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.ui.library.LibraryScreen
import com.foldreader.app.ui.library.LibraryViewModel
import com.foldreader.app.ui.reader.ReaderScreen
import com.foldreader.app.ui.reader.ReaderViewModel
import kotlinx.coroutines.flow.first

private object Routes {
    const val LIBRARY = "library"
    const val READER = "reader/{bookId}"
    fun reader(bookId: String) = "reader/${Uri.encode(bookId)}"
}

@Composable
fun FoldReaderNav(
    repository: BookRepository,
    preferencesStore: ReadingPreferencesStore,
    preferences: ReadingPreferences,
    foldState: FoldState,
    incomingFileUri: Uri?,
    onIncomingFileHandled: () -> Unit
) {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.factory(repository, preferencesStore)
    )
    var didAutoOpen by remember { mutableStateOf(false) }

    // Open last read book automatically once on launch when enabled
    LaunchedEffect(Unit) {
        if (!didAutoOpen && incomingFileUri == null) {
            didAutoOpen = true
            val initialPrefs = preferencesStore.preferencesFlow.first()
            if (initialPrefs.autoOpenLastBook) {
                val lastBook = repository.observeLibrary().first().firstOrNull { it.lastReadAt != null }
                if (lastBook != null) {
                    navController.navigate(Routes.reader(lastBook.id))
                }
            }
        }
    }

    // Handle books opened directly from Samsung My Files via ACTION_VIEW
    LaunchedEffect(incomingFileUri) {
        if (incomingFileUri != null) {
            didAutoOpen = true
            val importedBook = libraryViewModel.importAndGetBook(incomingFileUri)
            onIncomingFileHandled()
            if (importedBook != null) {
                navController.navigate(Routes.reader(importedBook.id))
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.LIBRARY
    ) {
        composable(Routes.LIBRARY) {
            LibraryScreen(
                viewModel = libraryViewModel,
                foldState = foldState,
                preferences = preferences,
                onThemeChange = { newTheme ->
                    libraryViewModel.updateTheme(preferencesStore, newTheme)
                },
                onOpenBook = { bookId ->
                    navController.navigate(Routes.reader(bookId))
                }
            )
        }

        composable(
            route = Routes.READER,
            arguments = listOf(navArgument("bookId") { type = NavType.StringType })
        ) { backStackEntry ->
            val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
            val readerViewModel: ReaderViewModel = viewModel(
                key = "reader_$bookId",
                factory = ReaderViewModel.factory(bookId, repository, preferencesStore)
            )
            ReaderScreen(
                viewModel = readerViewModel,
                foldState = foldState,
                preferences = preferences,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
