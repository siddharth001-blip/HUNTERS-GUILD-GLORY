package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.bot.EngineSnapshot
import com.example.bot.GamePackage
import com.example.bot.GloryBotEngine
import com.example.bot.LogLevel
import com.example.service.GloryBotService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MainTab {
    COMMAND,
    SQUADS,
    CONSOLE,
}

enum class LogFilter(val label: String) {
    ALL("ALL"),
    MATCH("MATCH"),
    SQUAD("SQUAD"),
    GLORY("GLORY"),
    ERROR("ERRORS"),
}

class GloryViewModel(application: Application) : AndroidViewModel(application) {

    init {
        GloryBotEngine.initialize(application)
    }

    val engineState: StateFlow<EngineSnapshot> = GloryBotEngine.state

    private val _selectedTab = MutableStateFlow(MainTab.COMMAND)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _logFilter = MutableStateFlow(LogFilter.ALL)
    val logFilter: StateFlow<LogFilter> = _logFilter.asStateFlow()

    private val _autoScrollLogs = MutableStateFlow(true)
    val autoScrollLogs: StateFlow<Boolean> = _autoScrollLogs.asStateFlow()

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun setLogFilter(filter: LogFilter) {
        _logFilter.value = filter
    }

    fun toggleAutoScrollLogs() {
        _autoScrollLogs.value = !_autoScrollLogs.value
    }

    fun toggleEngine() {
        val ctx = getApplication<Application>()
        if (engineState.value.isRunning) {
            try {
                GloryBotService.stop(ctx)
            } catch (_: Throwable) {
            }
            GloryBotEngine.stopEngine()
        } else {
            try {
                GloryBotService.start(ctx)
            } catch (_: Throwable) {
                GloryBotEngine.startEngine()
            }
        }
    }

    fun toggleFloatingOverlay(show: Boolean) {
        val ctx = getApplication<Application>()
        GloryBotEngine.setFloatingEnabled(show)
        GloryBotEngine.refreshOverlayPermission(ctx)
        if (show) {
            try {
                GloryBotService.showFloating(ctx)
            } catch (_: Throwable) {
            }
        } else {
            try {
                GloryBotService.hideFloating(ctx)
            } catch (_: Throwable) {
            }
        }
    }

    fun setFloatingMinimized(minimized: Boolean) {
        GloryBotEngine.setFloatingMinimized(minimized)
    }

    fun toggleMusic(enabled: Boolean) {
        GloryBotEngine.setMusicEnabled(enabled)
    }

    fun refreshOverlayPermission() {
        val ctx = getApplication<Application>()
        GloryBotEngine.refreshOverlayPermission(ctx)
        if (engineState.value.config.floatingEnabled && engineState.value.hasOverlayPermission) {
            GloryBotService.showFloating(ctx)
        }
    }

    fun updateClanUid(uid: String) {
        val digitsOnly = uid.filter { it.isDigit() }.take(16)
        GloryBotEngine.updateConfig { it.copy(clanUid = digitsOnly) }
    }

    fun updateRegion(region: String) {
        GloryBotEngine.updateConfig { it.copy(region = region) }
    }

    fun updateGamePackage(gamePackage: GamePackage) {
        GloryBotEngine.updateConfig { it.copy(gamePackage = gamePackage) }
    }

    fun adjustBotCount(delta: Int) {
        GloryBotEngine.setBotCount(engineState.value.config.botCount + delta)
    }

    fun setBotCount(count: Int) {
        GloryBotEngine.setBotCount(count)
    }

    fun setSquadCount(squads: Int) {
        GloryBotEngine.setSquadCount(squads)
    }

    fun setTargetGlory(target: Long) {
        GloryBotEngine.adjustTargetGlory(target)
    }

    fun adjustTargetGlory(delta: Long) {
        val current = engineState.value.config.targetGlory
        GloryBotEngine.adjustTargetGlory(current + delta)
    }

    fun updateCaptainUid(uid: String) {
        val digitsOnly = uid.filter { it.isDigit() }.take(16)
        GloryBotEngine.updateConfig { it.copy(captainUid = digitsOnly) }
    }

    fun setAutoJoinClan(enabled: Boolean) {
        GloryBotEngine.updateConfig { it.copy(autoJoinClan = enabled) }
    }

    fun refreshGuildInfo() {
        GloryBotEngine.refreshGuildInfo()
    }

    fun generateBotsBatch(count: Int) {
        GloryBotEngine.generateBotsBatch(count)
    }

    fun addManualBot(uid: String, password: String): Boolean =
        GloryBotEngine.addManualBot(uid, password)

    fun togglePauseBot(uid: String) {
        GloryBotEngine.togglePauseBot(uid)
    }

    fun deleteBot(uid: String) {
        GloryBotEngine.deleteBot(uid)
    }

    fun importAccountsJson(rawJson: String): Int =
        GloryBotEngine.importAccountsJson(rawJson)

    fun exportAccountsJson(): String =
        GloryBotEngine.exportAccountsJson()

    fun clearLogs() {
        GloryBotEngine.clearLogs()
    }

    fun matchesFilter(level: LogLevel, filter: LogFilter): Boolean = when (filter) {
        LogFilter.ALL -> true
        LogFilter.MATCH -> level == LogLevel.MATCH
        LogFilter.SQUAD -> level == LogLevel.SQUAD
        LogFilter.GLORY -> level == LogLevel.GLORY || level == LogLevel.SUCCESS
        LogFilter.ERROR -> level == LogLevel.ERROR || level == LogLevel.WARNING
    }
}
