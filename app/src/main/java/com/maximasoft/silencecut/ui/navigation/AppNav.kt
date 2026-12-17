package com.maximasoft.silencecut.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.maximasoft.silencecut.App
import com.maximasoft.silencecut.MainActivity
import com.maximasoft.silencecut.service.ProcessingController
import com.maximasoft.silencecut.service.ProcessingState
import com.maximasoft.silencecut.ui.home.HomeScreen
import com.maximasoft.silencecut.ui.process.ProcessScreen
import com.maximasoft.silencecut.ui.result.ResultScreen

object Routes {
    const val HOME = "home"
    const val PROCESS = "process"
    const val RESULT = "result/{id}"
    fun result(id: Long) = "result/$id"
}

@Composable
fun AppNav(activity: MainActivity) {
    val nav = rememberNavController()
    val app = App.of(activity)

    // Share / Open with → straight to the settings screen.
    val incoming by activity.incoming.collectAsStateWithLifecycle()
    LaunchedEffect(incoming) {
        val uri = incoming ?: return@LaunchedEffect
        activity.incoming.value = null
        if (!ProcessingController.isRunning) app.input.select(uri)
        nav.openProcess()
    }

    // Tap on the "done" notification.
    val openResult by activity.openResult.collectAsStateWithLifecycle()
    LaunchedEffect(openResult) {
        val id = openResult ?: return@LaunchedEffect
        activity.openResult.value = null
        if (ProcessingController.state.value is ProcessingState.Finished) ProcessingController.acknowledge()
        nav.openResult(id)
    }

    // Processing finished while we are on screen (or when we come back): natural break, then the result.
    val processing by ProcessingController.state.collectAsStateWithLifecycle()
    LaunchedEffect(processing) {
        val done = processing as? ProcessingState.Finished ?: return@LaunchedEffect
        ProcessingController.acknowledge()
        app.ads.onNaturalBreak(activity)
        nav.openResult(done.resultId)
    }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                activity = activity,
                onPicked = { uri -> app.input.select(uri); nav.openProcess() },
                onOpenProcess = { nav.openProcess() },
                onOpenResult = { nav.openResult(it) },
            )
        }
        composable(Routes.PROCESS) {
            ProcessScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.RESULT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            ResultScreen(
                activity = activity,
                id = entry.arguments?.getLong("id") ?: 0L,
                onBack = { nav.popBackStack(Routes.HOME, inclusive = false) },
                onRetry = { nav.openProcess() },
            )
        }
    }
}

private fun NavHostController.openProcess() = navigate(Routes.PROCESS) {
    popUpTo(Routes.HOME)
    launchSingleTop = true
}

private fun NavHostController.openResult(id: Long) = navigate(Routes.result(id)) {
    popUpTo(Routes.HOME)
    launchSingleTop = true
}
