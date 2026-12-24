package com.carangels.app

import android.app.Application
import com.carangels.app.ai.AiSettings
import com.carangels.app.ai.DeviceProbe
import com.carangels.app.ai.LiteRtLlmEngine
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.ModelStore
import com.carangels.app.data.CarPhotoFinder
import com.carangels.app.data.DocumentReader
import com.carangels.app.data.GarageDatabase
import com.carangels.app.data.GarageFiles
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.PagePictures
import com.carangels.app.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

class CarAngelsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Everything that lives as long as the app. The LLM engine is shared; cars never are. */
class AppContainer(app: Application) {
    private val scope = CoroutineScope(SupervisorJob())
    private val dao = GarageDatabase.open(app).dao()
    private val files = GarageFiles(app)

    val store = Store(app)
    val garage = GarageRepository(dao, files, documentLimit = { store.plan.value.limit })
    val pictures = PagePictures(files)
    val photoFinder = CarPhotoFinder()
    val models = ModelStore(app, scope)
    val aiSettings = AiSettings(app)
    val deviceProbe = DeviceProbe(app)
    val llm: LlmEngine = LiteRtLlmEngine(app, deviceProbe, aiSettings)

    init {
        DocumentReader(app, dao, files, pictures).start(scope)
    }
}
