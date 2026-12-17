package com.maximasoft.silencecut.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.maximasoft.silencecut.App

/** viewModel() with the App locator passed in. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (App) -> VM): VM {
    val app = App.of(LocalContext.current)
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app) } })
}

const val PRIVACY_URL = "https://erhancppur-oss.github.io/SilenceCut/privacy.html"
