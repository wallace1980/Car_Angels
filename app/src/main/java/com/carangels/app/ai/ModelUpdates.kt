package com.carangels.app.ai

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.carangels.app.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A newer version of a model on this phone. */
data class ModelUpdate(val model: CatalogModel, val version: ModelVersion)

/**
 * @param update the version to change to, or null when there is none
 * @param rejected true when the newest version did not start with this version of the app
 */
data class ModelStatus(val update: ModelVersion?, val rejected: Boolean)

/** Which version an owner should have: the newest one, or the one the app was made with when the newest does not work. */
fun CatalogModel.wanted(newest: ModelVersion?, largest: Long, isRejected: (String) -> Boolean): ModelVersion =
    newest?.takeUnless { isRejected(it.sha256) || it.bytes > largest } ?: tested

/** Finds newer versions of the models, and reminds the owner when the model in use has one. */
class ModelUpdates(
    context: Context,
    private val models: ModelStore,
    private val settings: AiSettings,
    private val llm: LlmEngine,
    private val registry: ModelRegistry,
    probe: DeviceProbe,
    scope: CoroutineScope,
) {
    sealed interface Check {
        data object Idle : Check
        data object Running : Check
        data class Failed(val reason: Throwable) : Check
    }

    private val prefs = context.getSharedPreferences("model_updates", Context.MODE_PRIVATE)
    private val largest = InferencePlanner.largestModel(probe.profile())
    private val checking = Mutex()
    private val comparing = Mutex()

    /** By file name, as last seen on Hugging Face. */
    private val newest: MutableStateFlow<Map<String, ModelVersion>>

    private val _check = MutableStateFlow<Check>(Check.Idle)
    val check: StateFlow<Check> = _check.asStateFlow()

    private val _checkedAt: MutableStateFlow<Long?>
    val checkedAt: StateFlow<Long?>

    private val _remind = MutableStateFlow(prefs.getBoolean(REMIND, true))

    /** Whether the app looks for new versions by itself. */
    val remind: StateFlow<Boolean> = _remind.asStateFlow()

    /** Changes when the owner puts a reminder off or allows a rejected version again. */
    private val choices = MutableStateFlow(0)

    init {
        // A new version of the app knows newer models. What an older one saw could then be a step back.
        if (prefs.getInt(APP, 0) != BuildConfig.VERSION_CODE) {
            prefs.edit {
                ModelCatalog.models.forEach { remove(it.fileName) }
                remove(CHECKED).putInt(APP, BuildConfig.VERSION_CODE)
            }
        }
        newest = MutableStateFlow(
            ModelCatalog.models.mapNotNull { model -> ModelVersion.parse(prefs.getString(model.fileName, null))?.let { model.fileName to it } }.toMap(),
        )
        _checkedAt = MutableStateFlow(prefs.getLong(CHECKED, 0).takeIf { it > 0 })
        checkedAt = _checkedAt.asStateFlow()

        // The model that is running changes to its new version at once. An answer being written is finished first.
        scope.launch {
            models.replaced.collect {
                settings.forgetSpeed(it.name)
                if ((llm.state.value as? EngineState.Ready)?.model == it.name) llm.load(it)
            }
        }
    }

    /** For each model on this phone that the app knows, by file name. */
    val status: StateFlow<Map<String, ModelStatus>> = combine(models.models, newest, llm.state, choices) { _, _, _, _ -> compare() }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The new version to remind of inside the app, or null. */
    val reminder: StateFlow<ModelUpdate?> = combine(status, models.downloads, remind, choices) { _, downloads, remind, _ ->
        inUse()?.takeIf { remind && it.model.fileName !in downloads && !isLater(it) }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    /** The version a new download of [model] gets. */
    fun version(model: CatalogModel, newest: Map<String, ModelVersion> = this.newest.value): ModelVersion =
        model.wanted(newest[model.fileName], largest, models.files::isRejected)

    private suspend fun compare(): Map<String, ModelStatus> = withContext(Dispatchers.IO) {
        comparing.withLock {
            val newest = newest.value
            models.files.list().mapNotNull { file ->
                val model = ModelCatalog.byFile(file.name) ?: return@mapNotNull null
                val last = newest[file.name] ?: return@mapNotNull null
                val wanted = version(model, newest)
                val update = wanted.takeIf { it.sha256 != models.files.sha256(file) }
                file.name to ModelStatus(update, rejected = models.files.isRejected(last.sha256))
            }.toMap()
        }
    }

    private suspend fun inUse(): ModelUpdate? {
        val name = settings.lastModel ?: return null
        val status = compare()[name]?.takeUnless { it.rejected } ?: return null
        return ModelUpdate(ModelCatalog.byFile(name) ?: return null, status.update ?: return null)
    }

    /**
     * Asks Hugging Face for the newest version of every model in the list.
     *
     * @return the models on this phone that have a newer one, or null when the check failed
     */
    suspend fun check(): List<ModelUpdate>? = checking.withLock {
        _check.value = Check.Running
        var end: Check = Check.Idle
        try {
            val answers = withContext(Dispatchers.IO) {
                ModelCatalog.models.map { async { it.fileName to runCatching { registry.newest(it) } } }.awaitAll()
            }
            val found = answers.mapNotNull { (name, answer) -> answer.getOrNull()?.let { name to it } }.toMap()
            prefs.edit { found.forEach { (name, version) -> putString(name, version.toString()) } }
            newest.update { it + found }
            answers.firstNotNullOfOrNull { it.second.exceptionOrNull() }?.let { throw it }
            val now = System.currentTimeMillis()
            prefs.edit { putLong(CHECKED, now) }
            _checkedAt.value = now
            compare().mapNotNull { (name, status) -> status.update?.let { ModelUpdate(checkNotNull(ModelCatalog.byFile(name)), it) } }
        } catch (e: IOException) {
            Log.w(TAG, "Could not look for new versions", e)
            end = Check.Failed(e)
            null
        } catch (e: org.json.JSONException) {
            Log.w(TAG, "Hugging Face answered something else", e)
            end = Check.Failed(e)
            null
        } finally {
            _check.value = end
        }
    }

    /** When the owner opens the list of models. */
    suspend fun checkIfOld() {
        val last = _checkedAt.value ?: 0
        if (_remind.value && System.currentTimeMillis() - last > TimeUnit.DAYS.toMillis(1)) check()
    }

    fun setRemind(on: Boolean) {
        prefs.edit { putBoolean(REMIND, on) }
        _remind.value = on
    }

    fun tryRejectedAgain() {
        models.files.forgetRejections()
        choices.update { it + 1 }
    }

    /** Hides the reminder inside the app for a week. */
    fun later(update: ModelUpdate) {
        put(LATER, update)
        choices.update { it + 1 }
    }

    private fun isLater(update: ModelUpdate) = isRecent(LATER, update)

    /** The new version to send a notification about, at most once a week for the same one. */
    suspend fun dueNotification(): ModelUpdate? =
        inUse()?.takeIf { _remind.value && it.model.fileName !in models.downloads.value && !isRecent(NOTIFIED, it) && !isLater(it) }

    fun notified(update: ModelUpdate) = put(NOTIFIED, update)

    private fun put(key: String, update: ModelUpdate) = prefs.edit { putString(key, "${update.version.sha256}|${System.currentTimeMillis()}") }

    private fun isRecent(key: String, update: ModelUpdate): Boolean {
        val (sha256, time) = prefs.getString(key, null)?.split('|') ?: return false
        return sha256 == update.version.sha256 && System.currentTimeMillis() - time.toLong() < REPEAT
    }

    private companion object {
        const val TAG = "ModelUpdates"
        const val REMIND = "remind"
        const val CHECKED = "checked"
        const val APP = "app"
        const val LATER = "later"
        const val NOTIFIED = "notified"
        val REPEAT = TimeUnit.DAYS.toMillis(7)
    }
}
