package com.carangels.app

import android.app.Application
import com.carangels.app.ai.AiSettings
import com.carangels.app.ai.DeviceProbe
import com.carangels.app.ai.LiteRtLlmEngine
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.ModelStore
import com.carangels.app.data.GarageDatabase
import com.carangels.app.data.GarageFiles
import com.carangels.app.data.GarageRepository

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
    val garage = GarageRepository(GarageDatabase.open(app).dao(), GarageFiles(app))
    val models = ModelStore(app)
    val aiSettings = AiSettings(app)
    val deviceProbe = DeviceProbe(app)
    val llm: LlmEngine = LiteRtLlmEngine(app, deviceProbe, aiSettings)
}
