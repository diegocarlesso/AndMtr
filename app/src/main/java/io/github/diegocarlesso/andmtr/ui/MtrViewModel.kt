package io.github.diegocarlesso.andmtr.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.diegocarlesso.andmtr.BuildConfig
import io.github.diegocarlesso.andmtr.R
import io.github.diegocarlesso.andmtr.core.AppSettings
import io.github.diegocarlesso.andmtr.core.MtrConfig
import io.github.diegocarlesso.andmtr.core.MtrSession
import io.github.diegocarlesso.andmtr.core.MtrSnapshot
import io.github.diegocarlesso.andmtr.core.NativeProbe
import io.github.diegocarlesso.andmtr.core.ProbeMode
import io.github.diegocarlesso.andmtr.core.Report
import io.github.diegocarlesso.andmtr.core.TargetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MtrViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = AppSettings(application)

    var host by mutableStateOf("")
    var config by mutableStateOf(settings.load())
        private set
    var history by mutableStateOf(settings.history())
        private set
    var snapshot by mutableStateOf(MtrSnapshot())
        private set
    var isRunning by mutableStateOf(false)
        private set
    var dialogMessage by mutableStateOf<String?>(null)

    private val lifecycle = Mutex()
    private var session: MtrSession? = null
    private var collector: Job? = null

    val version: String get() = BuildConfig.VERSION_NAME

    /** Whether this device hands out the unprivileged ICMP socket the ICMP mode needs. */
    val icmpSupported: Boolean by lazy {
        NativeProbe.isAvailable && NativeProbe.nativeSelfTest(0) > 0
    }

    init {
        if (!icmpSupported && config.mode == ProbeMode.ICMP) {
            dialogMessage = string(R.string.msg_no_icmp)
            updateConfig(config.copy(mode = ProbeMode.UDP))
        }
    }

    fun toggle() {
        if (isRunning) stop() else start()
    }

    fun start() {
        viewModelScope.launch { lifecycle.withLock { startSession() } }
    }

    fun stop() {
        viewModelScope.launch { lifecycle.withLock { stopSession() } }
    }

    fun updateConfig(updated: MtrConfig) {
        val clean = updated.sanitized()
        val restart = isRunning && clean != config
        config = clean
        settings.save(clean)
        if (restart) {
            viewModelScope.launch {
                lifecycle.withLock {
                    stopSession()
                    startSession()
                }
            }
        }
    }

    private suspend fun startSession() {
        if (isRunning) return
        val typed = host.trim()
        if (typed.isEmpty()) {
            dialogMessage = string(R.string.msg_enter_host)
            return
        }
        if (!NativeProbe.isAvailable) {
            dialogMessage = string(R.string.msg_native_missing)
            return
        }
        when (val result = withContext(Dispatchers.IO) {
            TargetResolver.resolve(typed, config.ipVersion)
        }) {
            is TargetResolver.Result.Failed -> dialogMessage = result.reason
            is TargetResolver.Result.Ok -> {
                history = settings.remember(typed, config.maxLru)
                val started = MtrSession(
                    target = result.address,
                    targetLabel = result.label,
                    config = config,
                    socketErrorTemplate = string(R.string.msg_socket_failed),
                    modeFallbackTemplate = string(R.string.msg_mode_fallback),
                )
                session = started
                isRunning = true
                collector = viewModelScope.launch {
                    started.snapshot.collect { snapshot = it }
                }
                started.start(viewModelScope)
            }
        }
    }

    private suspend fun stopSession() {
        val current = session ?: return
        session = null
        isRunning = false
        current.stop()
        collector?.cancel()
        collector = null
        snapshot = current.snapshot.value
    }

    fun clearHistory() {
        settings.clearHistory()
        history = emptyList()
    }

    fun textReport(): String = Report.asText(snapshot, version)

    fun htmlReport(): String = Report.asHtml(snapshot, version)

    fun reportFileName(extension: String): String = Report.fileName(snapshot, extension)

    val hasReport: Boolean get() = snapshot.hops.isNotEmpty()

    private fun string(id: Int): String = getApplication<Application>().getString(id)

    override fun onCleared() {
        super.onCleared()
        session?.let { current ->
            session = null
            viewModelScope.launch { current.stop() }
        }
    }
}
