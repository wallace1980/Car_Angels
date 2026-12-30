package com.carangels.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.carangels.app.ui.car.CarScreen
import com.carangels.app.ui.car.CarViewModel
import com.carangels.app.ui.car.OutServiceViewModel
import com.carangels.app.ui.car.ServiceViewModel
import com.carangels.app.ui.car.StateViewModel
import com.carangels.app.ui.card.CardScreen
import com.carangels.app.ui.card.CardViewModel
import com.carangels.app.ui.garage.EditCarScreen
import com.carangels.app.ui.garage.EditCarViewModel
import com.carangels.app.ui.garage.GarageScreen
import com.carangels.app.ui.garage.GarageViewModel
import com.carangels.app.ui.settings.LanguageQuestion
import com.carangels.app.ui.settings.SettingsScreen
import com.carangels.app.ui.settings.SettingsTab
import com.carangels.app.ui.settings.SettingsViewModel
import com.carangels.app.ui.theme.CarAngelsTheme

class MainActivity : ComponentActivity() {
    /** True after a tap on the notification about a new model version, until the list of models is open. */
    private var openModels by mutableStateOf(false)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(LanguageSetting.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the same intent comes again, but the list was already opened.
        if (savedInstanceState == null) openModels = intent.action == OPEN_MODELS
        setContent { CarAngelsTheme { CarAngelsNavigation(container, openModels, onModelsOpened = { openModels = false }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == OPEN_MODELS) openModels = true
    }

    override fun onResume() {
        super.onResume()
        container.billing.refresh()
    }

    private val container get() = (application as CarAngelsApp).container

    companion object {
        const val OPEN_MODELS = "com.carangels.app.OPEN_MODELS"
    }
}

@Composable
private fun CarAngelsNavigation(container: AppContainer, openModels: Boolean, onModelsOpened: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(openModels) {
        if (!openModels) return@LaunchedEffect
        nav.navigate("settings/${SettingsTab.MODELS}")
        onModelsOpened()
    }
    LanguageQuestion(container.language)
    NavHost(
        nav,
        startDestination = "garage",
        enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(280)) { it / 8 } },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(240)) { it / 8 } },
    ) {
        composable("garage") { entry ->
            GarageScreen(
                viewModel = viewModelOf { GarageViewModel(container.garage, container.store, container.theme, container.updates) },
                onOpenCar = { nav.from(entry) { navigate("car/$it") } },
                onAddCar = { nav.from(entry) { navigate("edit") } },
                onOpenSettings = { nav.from(entry) { navigate("settings/${SettingsTab.MODELS}") } },
                onOpenStore = { nav.from(entry) { navigate("settings/${SettingsTab.STORE}") } },
            )
        }
        composable("car/{carId}") { entry ->
            val carId = checkNotNull(entry.arguments?.getString("carId"))
            CarScreen(
                viewModel = viewModelOf { CarViewModel(carId, container) },
                serviceViewModel = viewModelOf { ServiceViewModel(carId, container) },
                outServiceViewModel = viewModelOf { OutServiceViewModel(carId, container) },
                stateViewModel = viewModelOf { StateViewModel(carId, container) },
                onBack = { nav.from(entry) { popBackStack() } },
                onEdit = { nav.from(entry) { navigate("edit?carId=$carId") } },
                onOpenCard = { nav.from(entry) { navigate("card/$carId") } },
                onOpenModels = { nav.from(entry) { navigate("settings/${SettingsTab.MODELS}") } },
                onOpenStore = { nav.from(entry) { navigate("settings/${SettingsTab.STORE}") } },
            )
        }
        composable("card/{carId}") { entry ->
            val carId = checkNotNull(entry.arguments?.getString("carId"))
            CardScreen(
                viewModel = viewModelOf { CardViewModel(carId, container.garage) },
                onBack = { nav.from(entry) { popBackStack() } },
                onEdit = { nav.from(entry) { navigate("edit?carId=$carId") } },
            )
        }
        composable("edit?carId={carId}") { entry ->
            val carId = entry.arguments?.getString("carId")
            EditCarScreen(
                viewModel = viewModelOf { EditCarViewModel(carId, container) },
                onDone = { nav.from(entry) { popBackStack() } },
                onDeleted = { nav.from(entry) { popBackStack("garage", inclusive = false) } },
                onOpenStore = { nav.from(entry) { navigate("settings/${SettingsTab.STORE}") } },
                onOpenModels = { nav.from(entry) { navigate("settings/${SettingsTab.MODELS}") } },
            )
        }
        composable("settings/{tab}") { entry ->
            SettingsScreen(
                viewModel = viewModelOf { SettingsViewModel(container) },
                startTab = SettingsTab.valueOf(checkNotNull(entry.arguments?.getString("tab"))),
                onBack = { nav.from(entry) { popBackStack() } },
            )
        }
    }
}

/**
 * Runs [action] only when [entry] is still the current screen. During the change to another screen a second quick tap
 * would otherwise go back twice, past the garage to an empty app, or open the next screen twice.
 */
private inline fun NavController.from(entry: NavBackStackEntry, action: NavController.() -> Unit) {
    if (currentBackStackEntry?.id == entry.id) action()
}

@Composable
private inline fun <reified T : ViewModel> viewModelOf(crossinline create: () -> T): T =
    viewModel(factory = viewModelFactory { initializer { create() } })
