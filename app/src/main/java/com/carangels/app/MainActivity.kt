package com.carangels.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.carangels.app.ui.car.CarScreen
import com.carangels.app.ui.car.CarViewModel
import com.carangels.app.ui.car.ServiceViewModel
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
    override fun attachBaseContext(base: Context) = super.attachBaseContext(LanguageSetting.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CarAngelsApp).container
        setContent { CarAngelsTheme { CarAngelsNavigation(container) } }
    }
}

@Composable
private fun CarAngelsNavigation(container: AppContainer) {
    val nav = rememberNavController()
    LanguageQuestion(container.language)
    NavHost(nav, startDestination = "garage") {
        composable("garage") {
            GarageScreen(
                viewModel = viewModelOf { GarageViewModel(container.garage) },
                onOpenCar = { nav.navigate("car/$it") },
                onAddCar = { nav.navigate("edit") },
                onOpenSettings = { nav.navigate("settings/${SettingsTab.MODELS}") },
            )
        }
        composable("car/{carId}") { entry ->
            val carId = checkNotNull(entry.arguments?.getString("carId"))
            CarScreen(
                viewModel = viewModelOf { CarViewModel(carId, container) },
                serviceViewModel = viewModelOf { ServiceViewModel(carId, container) },
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("edit?carId=$carId") },
                onOpenCard = { nav.navigate("card/$carId") },
                onOpenModels = { nav.navigate("settings/${SettingsTab.MODELS}") },
                onOpenStore = { nav.navigate("settings/${SettingsTab.STORE}") },
            )
        }
        composable("card/{carId}") { entry ->
            val carId = checkNotNull(entry.arguments?.getString("carId"))
            CardScreen(
                viewModel = viewModelOf { CardViewModel(carId, container.garage) },
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("edit?carId=$carId") },
            )
        }
        composable("edit?carId={carId}") { entry ->
            val carId = entry.arguments?.getString("carId")
            EditCarScreen(
                viewModel = viewModelOf { EditCarViewModel(carId, container.garage, container.photoFinder, container.language.phoneCountry) },
                onDone = { nav.popBackStack() },
                onDeleted = { nav.popBackStack("garage", inclusive = false) },
            )
        }
        composable("settings/{tab}") { entry ->
            SettingsScreen(
                viewModel = viewModelOf { SettingsViewModel(container) },
                startTab = SettingsTab.valueOf(checkNotNull(entry.arguments?.getString("tab"))),
                onBack = { nav.popBackStack() },
            )
        }
    }
}

@Composable
private inline fun <reified T : ViewModel> viewModelOf(crossinline create: () -> T): T =
    viewModel(factory = viewModelFactory { initializer { create() } })
