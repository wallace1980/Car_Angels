package com.carangels.app

import android.app.Application
import com.carangels.app.ai.AiSettings
import com.carangels.app.ai.DeviceProbe
import com.carangels.app.ai.LiteRtLlmEngine
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.ModelCheckService
import com.carangels.app.ai.ModelRegistry
import com.carangels.app.ai.ModelStore
import com.carangels.app.ai.ModelUpdates
import com.carangels.app.billing.PlayBilling
import com.carangels.app.bills.BillReader
import com.carangels.app.data.CarPhotoFinder
import com.carangels.app.data.DocumentReader
import com.carangels.app.data.DocumentStudy
import com.carangels.app.data.GarageDatabase
import com.carangels.app.data.GarageFiles
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.PagePictures
import com.carangels.app.data.Store
import com.carangels.app.guide.JobGuide
import com.carangels.app.guide.ProcedureTexts
import com.carangels.app.guide.Schematics
import com.carangels.app.guide.ServiceNotes
import com.carangels.app.notes.NoteWriter
import com.carangels.app.notes.PageFigures
import com.carangels.app.notes.StepFigures
import com.carangels.app.service.ServiceFinder
import com.carangels.app.service.SpecFinder
import com.carangels.app.state.CarConditions
import com.carangels.app.state.StateWriter
import com.carangels.app.web.SiteScanner
import com.carangels.app.web.WebFetcher
import com.carangels.app.voice.Listener
import com.carangels.app.voice.Speaker
import com.carangels.app.voice.VoiceSettings
import com.carangels.app.web.WebResearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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
    private val database = GarageDatabase.open(app)
    private val dao = database.dao()
    private val files = GarageFiles(app)

    val language = LanguageSetting(app)
    val theme = ThemeSetting(app)
    val store = Store(app)
    val billing = PlayBilling(app, store)
    val garage = GarageRepository(
        dao, files,
        carLimit = { store.cars.active.value.limit },
        documentLimit = { store.documents.active.value.limit },
        conversationLimit = { store.conversations.active.value.limit },
    )
    val service = database.service()
    val state = database.state()
    val pictures = PagePictures(files)
    val photoFinder = CarPhotoFinder()
    val models = ModelStore(app, scope)
    val aiSettings = AiSettings(app)
    val deviceProbe = DeviceProbe(app)
    val llm: LlmEngine = LiteRtLlmEngine(app, deviceProbe, aiSettings, models.files)

    val bills = BillReader(app, files, pictures, llm)
    val billFiles = files
    val conditions = CarConditions(garage, service, state)
    val stateWriter = StateWriter(state, llm, language)
    val study = DocumentStudy(dao, files, pictures, llm) { language.current }

    private val fetcher = WebFetcher()
    val updates = ModelUpdates(app, models, aiSettings, llm, ModelRegistry(fetcher), deviceProbe, scope)
    val voice = VoiceSettings(app)
    val speaker = Speaker(app, language)
    val listener = Listener(app, language)
    val web = WebResearch(fetcher)
    val siteScanner = SiteScanner(app, fetcher, garage, llm, store, scope)
    val serviceFinder = ServiceFinder(garage, web, llm, language)
    val specFinder = SpecFinder(garage, web, llm) { language.current }
    private val procedureTexts = ProcedureTexts(app)
    val guide = JobGuide(garage, web, llm, language, procedureTexts, state)
    val schematics = Schematics(app, procedureTexts)
    private val pageFigures = PageFigures()
    val stepFigures = StepFigures(pictures, pageFigures)
    val notes = NoteWriter(app, garage, service, pictures, pageFigures, stepFigures, schematics, llm, language, guide)
    val serviceNotes = ServiceNotes(notes, service, scope)

    init {
        if (models.files.recover()) aiSettings.forgetCrashes()
        scope.launch { updates.remind.collect { ModelCheckService.schedule(app, it) } }
        DocumentReader(app, dao, files, pictures).start(scope)
        study.start(scope)
    }
}
