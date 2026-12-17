package com.example.bot

import android.content.Context
import android.provider.Settings
import com.example.audio.AuraMusicEngine
import com.example.data.BotStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

object GloryBotEngine {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val apiClient = GarenaApiClient()

    @Volatile
    private var storage: BotStorage? = null

    @Volatile
    private var initialized = false

    private val initMutex = Mutex()
    private val persistMutex = Mutex()

    private val _state = MutableStateFlow(EngineSnapshot())
    val state: StateFlow<EngineSnapshot> = _state.asStateFlow()

    private var masterJob: Job? = null
    private var genJob: Job? = null

    private val stopRequested = AtomicBoolean(false)
    private val targetReachedNotified = AtomicBoolean(false)
    private val logSeq = AtomicLong(1L)
    private val matchSeq = AtomicInteger(1)
    private val nextBotSeq = AtomicInteger(1)
    private val joinedClanPairs = ConcurrentHashMap.newKeySet<String>()
    private val deviceMap = ConcurrentHashMap<String, DeviceProfile>()
    private val activeCoordinators = ConcurrentHashMap<Int, SquadCoordinator>()
    private val timeFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    }

    private class SquadCoordinator(
        val squadIndex: Int,
        val leaderUid: String,
        val isPlayWithCaptain: Boolean,
        val expectedBotCount: Int,
        val squadBots: List<BotAccount>,
    ) {
        val botWriters = ConcurrentHashMap<String, OutputStream>()
        val writeLocks = ConcurrentHashMap<String, Any>()
        val confirmedUids = ConcurrentHashMap.newKeySet<String>()
        val invitedOnce = ConcurrentHashMap.newKeySet<String>()

        @Volatile
        var matchSearchStarted = false

        @Volatile
        var lastTeamCreatedAt = 0L

        @Volatile
        var lastStartSentAt = 0L

        @Volatile
        var stage: SquadStage = SquadStage.IDLE

        @Volatile
        var detail: String = "Standby"

        fun joinedCount(): Int = squadBots.count { b ->
            b.uid in confirmedUids || (b.accountId.isNotBlank() && b.accountId in confirmedUids)
        }.coerceAtMost(expectedBotCount)

        fun sendPacket(uid: String, bytes: ByteArray): Boolean {
            val out = botWriters[uid] ?: return false
            val lock = writeLocks.getOrPut(uid) { Any() }
            return synchronized(lock) {
                try {
                    out.write(bytes)
                    out.flush()
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        fun resetForNextMatch() {
            confirmedUids.clear()
            invitedOnce.clear()
            matchSearchStarted = false
            lastTeamCreatedAt = 0L
            lastStartSentAt = 0L
            stage = SquadStage.IDLE
            detail = "Re-queuing squad..."
        }
    }

    private fun publishSquadTelemetry() {
        val telemetries = activeCoordinators.values
            .sortedBy { it.squadIndex }
            .map { coord ->
                val target = coord.expectedBotCount.coerceAtLeast(1)
                val joined = coord.joinedCount()
                val invited = coord.invitedOnce.size
                SquadTelemetry(
                    squadIndex = coord.squadIndex,
                    invitedCount = invited,
                    joinedCount = joined,
                    targetSize = target,
                    stage = coord.stage,
                    detail = coord.detail,
                )
            }
        val totalInvited = telemetries.sumOf { it.invitedCount }
        val totalJoined = telemetries.sumOf { it.joinedCount }
        val totalSlots = telemetries.sumOf { it.targetSize }
        _state.update { cur ->
            cur.copy(
                squadTelemetries = telemetries,
                totalInvitedBots = totalInvited,
                totalJoinedSquadBots = totalJoined,
                totalSquadSlots = totalSlots,
            )
        }
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        val canDraw = Settings.canDrawOverlays(appCtx)
        _state.update { it.copy(hasOverlayPermission = canDraw) }

        if (initialized) return
        val store = BotStorage(appCtx)
        storage = store
        initialized = true

        engineScope.launch {
            initMutex.withLock {
                try {
                    val header = store.loadHeaderState()
                    val cfg = header.config
                    val accounts = store.loadAccounts()
                    val devices = store.loadDevices()
                    val joined = store.loadJoinedClans()
                    val clan = store.loadClanInfo()

                    deviceMap.putAll(devices)
                    joinedClanPairs.addAll(joined)
                    val maxExistingSeq = accounts.mapNotNull { HunterNaming.extractBotNumber(it.nickname) }.maxOrNull() ?: 0
                    val resolvedNextSeq = if (accounts.isEmpty()) 1 else maxOf(header.nextBotSeq, maxExistingSeq + 1, accounts.size + 1)
                    nextBotSeq.set(resolvedNextSeq)
                    if (resolvedNextSeq != header.nextBotSeq) {
                        store.saveNextBotSeq(resolvedNextSeq)
                    }
                    AuraMusicEngine.setEnabled(cfg.musicEnabled)

                    val cid = cfg.clanUid.trim()
                    val initialJoinState = computeIdleGuildJoinState(cid, accounts)

                    _state.update { cur ->
                        cur.copy(
                            config = cfg,
                            totalGlory = header.totalGlory,
                            totalMatchesCompleted = header.totalMatches,
                            bots = accounts,
                            clanInfo = clan,
                            guildJoinState = initialJoinState,
                            hasOverlayPermission = Settings.canDrawOverlays(appCtx),
                        )
                    }
                    addLog(
                        "Engine ready • ${accounts.size} bots • Next ${HunterNaming.formatBotName(resolvedNextSeq)} • ${cfg.region}",
                        LogLevel.INFO,
                    )
                } catch (e: Exception) {
                    addLog("Startup recovery: ${e.message}", LogLevel.WARNING)
                }
            }
        }
    }

    private fun allocateNextBotNumber(): Int {
        val currentBots = _state.value.bots
        if (currentBots.isEmpty()) {
            nextBotSeq.set(1)
        }
        val used = currentBots
            .mapNotNull { HunterNaming.extractBotNumber(it.nickname) }
            .toHashSet()
        var seq = nextBotSeq.getAndIncrement()
        while (seq in used) {
            seq = nextBotSeq.getAndIncrement()
        }
        engineScope.launch { storage?.saveNextBotSeq(seq + 1) }
        return seq
    }

    fun setMusicEnabled(enabled: Boolean) {
        updateConfig { it.copy(musicEnabled = enabled) }
        AuraMusicEngine.setEnabled(enabled)
        addLog("Aura Music ${if (enabled) "ON" else "OFF"}", LogLevel.INFO)
    }

    fun refreshOverlayPermission(context: Context) {
        val canDraw = Settings.canDrawOverlays(context.applicationContext)
        _state.update { it.copy(hasOverlayPermission = canDraw) }
    }

    fun setFloatingEnabled(enabled: Boolean) {
        updateConfig { it.copy(floatingEnabled = enabled) }
        if (!enabled) {
            _state.update { it.copy(floatingMinimized = false) }
        }
    }

    fun setFloatingMinimized(minimized: Boolean) {
        _state.update { it.copy(floatingMinimized = minimized) }
    }

    fun adjustTargetGlory(target: Long) {
        val clamped = target.coerceIn(100L, 100_000_000L)
        updateConfig { it.copy(targetGlory = clamped) }
    }

    fun setBotCount(count: Int) {
        updateConfig { cur ->
            val clamped = count.coerceIn(1, HunterNaming.MAX_BOT_LIMIT)
            val perSquad = if (cur.captainUid.trim().length >= 6) 3 else 4
            val squads = ((clamped + perSquad - 1) / perSquad).coerceIn(1, 8)
            cur.copy(botCount = clamped, squadCount = squads)
        }
    }

    fun setSquadCount(squads: Int) {
        updateConfig { cur ->
            val clampedSquads = squads.coerceIn(1, 8)
            val perSquad = if (cur.captainUid.trim().length >= 6) 3 else 4
            val bots = (clampedSquads * perSquad).coerceIn(1, HunterNaming.MAX_BOT_LIMIT)
            cur.copy(squadCount = clampedSquads, botCount = bots)
        }
    }

    fun updateConfig(transform: (BotConfig) -> BotConfig) {
        _state.update { cur ->
            val updated = transform(cur.config).let {
                it.copy(
                    botCount = it.botCount.coerceIn(1, HunterNaming.MAX_BOT_LIMIT),
                    squadCount = it.squadCount.coerceIn(1, 8),
                    targetGlory = it.targetGlory.coerceIn(100L, 100_000_000L),
                )
            }
            val nextJoinState = if (cur.isRunning && cur.guildJoinState == GuildJoinState.JOINING) {
                GuildJoinState.JOINING
            } else {
                computeIdleGuildJoinState(updated.clanUid.trim(), cur.bots)
            }
            cur.copy(
                config = updated,
                guildJoinState = nextJoinState,
            )
        }
        val latest = _state.value.config
        engineScope.launch {
            storage?.saveConfig(latest)
        }
    }

    private fun computeIdleGuildJoinState(clanUid: String, bots: List<BotAccount>): GuildJoinState {
        if (clanUid.isBlank()) return GuildJoinState.NOT_SET
        val hasJoined = bots.any { it.clanJoined && it.clanId == clanUid } ||
            joinedClanPairs.any { it.endsWith(":$clanUid") }
        return if (hasJoined) GuildJoinState.JOINED else GuildJoinState.PENDING
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    fun addManualBot(uidRaw: String, passwordRaw: String): Boolean {
        val uid = uidRaw.trim()
        val pwd = passwordRaw.trim()
        if (uid.length < 4 || !uid.all(Char::isDigit) || pwd.length < 6) {
            addLog("Invalid UID or Password format", LogLevel.WARNING)
            return false
        }
        val reg = _state.value.config.region
        var added = false
        _state.update { cur ->
            if (cur.bots.any { it.uid == uid }) {
                cur
            } else {
                added = true
                val seq = allocateNextBotNumber()
                val newBot = BotAccount(
                    uid = uid,
                    password = pwd,
                    nickname = HunterNaming.formatBotName(seq),
                    region = reg,
                    status = BotRuntimeStatus.IDLE,
                    statusDetail = "Manual account",
                    dateCreated = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()),
                )
                cur.copy(bots = cur.bots + newBot)
            }
        }
        if (added) {
            persistBotsSnapshot()
            addLog("Added manual bot UID $uid ($reg)", LogLevel.SUCCESS)
        } else {
            addLog("Bot UID $uid already exists in roster", LogLevel.WARNING)
        }
        return added
    }

    fun deleteBot(uid: String) {
        _state.update { cur ->
            cur.copy(bots = cur.bots.filterNot { it.uid == uid })
        }
        persistBotsSnapshot()
        addLog("Removed bot $uid from squad roster", LogLevel.INFO)
    }

    fun togglePauseBot(uid: String) {
        var nowPaused = false
        _state.update { cur ->
            cur.copy(
                bots = cur.bots.map { b ->
                    if (b.uid == uid) {
                        nowPaused = !b.isPaused
                        b.copy(
                            isPaused = nowPaused,
                            status = if (nowPaused) BotRuntimeStatus.PAUSED else BotRuntimeStatus.IDLE,
                            statusDetail = if (nowPaused) "Paused by user" else "Ready",
                        )
                    } else {
                        b
                    }
                },
            )
        }
        persistBotsSnapshot()
        addLog("Bot $uid ${if (nowPaused) "paused" else "resumed"}", LogLevel.INFO)
    }

    fun importAccountsJson(rawJson: String): Int {
        val store = storage ?: return 0
        return try {
            val parsed = store.parseAccountsJson(rawJson)
            if (parsed.isEmpty()) {
                addLog("Import failed: no valid uid/password entries found", LogLevel.WARNING)
                0
            } else {
                var addedCount = 0
                _state.update { cur ->
                    val existingUids = cur.bots.map { it.uid }.toHashSet()
                    val fresh = parsed.filter { it.uid !in existingUids }
                    addedCount = fresh.size
                    cur.copy(bots = cur.bots + fresh)
                }
                persistBotsSnapshot()
                addLog("Imported $addedCount new bot accounts from JSON", LogLevel.SUCCESS)
                addedCount
            }
        } catch (e: Exception) {
            addLog("JSON import error: ${e.message}", LogLevel.ERROR)
            0
        }
    }

    fun exportAccountsJson(): String {
        val store = storage ?: return "[]"
        return store.serializeAccountsJson(_state.value.bots)
    }

    fun generateBotsBatch(count: Int) {
        val target = count.coerceIn(1, HunterNaming.MAX_BOT_LIMIT)
        if (genJob?.isActive == true) {
            addLog("Guest bot generation already in progress", LogLevel.WARNING)
            return
        }
        genJob = engineScope.launch {
            generateMissingBots(target, isAutoStart = false)
        }
    }

    private suspend fun generateMissingBots(countToCreate: Int, isAutoStart: Boolean): Int {
        val cfg = _state.value.config
        var created = 0
        _state.update {
            it.copy(
                genProgress = BatchGenProgress(
                    active = true,
                    done = 0,
                    total = countToCreate,
                    stageText = "Preparing ${cfg.region} guest registration...",
                ),
            )
        }
        addLog("Generating $countToCreate guest bots on ${cfg.region} (${cfg.gamePackage.shortName})...", LogLevel.INFO)

        try {
            for (idx in 1..countToCreate) {
                if (isAutoStart && stopRequested.get()) break
                val botNumber = allocateNextBotNumber()
                val device = apiClient.createDeviceProfile(cfg.region)
                var outcome = apiClient.createGuestAccount(
                    region = cfg.region,
                    botNumber = botNumber,
                    gamePackage = cfg.gamePackage,
                    device = device,
                    routeOffset = idx - 1,
                    onRoute = { route ->
                        _state.update { cur ->
                            cur.copy(genProgress = cur.genProgress.copy(routeLabel = route))
                        }
                    },
                ) { stage ->
                    _state.update { cur ->
                        cur.copy(
                            genProgress = cur.genProgress.copy(
                                stageText = "${HunterNaming.formatBotName(botNumber)} ($idx/$countToCreate) • $stage",
                            ),
                        )
                    }
                }
                if (outcome is GuestCreateOutcome.Failed && !(isAutoStart && stopRequested.get())) {
                    addLog(
                        "Primary route blocked [${outcome.stage}] — auto-switching to backup generator route...",
                        LogLevel.WARNING,
                    )
                    delay(400L)
                    outcome = apiClient.createGuestAccount(
                        region = cfg.region,
                        botNumber = botNumber,
                        gamePackage = cfg.gamePackage,
                        device = apiClient.createDeviceProfile(cfg.region),
                        routeOffset = idx + 1,
                        onRoute = { route ->
                            _state.update { cur ->
                                cur.copy(genProgress = cur.genProgress.copy(routeLabel = "Fallback: $route"))
                            }
                        },
                    ) { stage ->
                        _state.update { cur ->
                            cur.copy(
                                genProgress = cur.genProgress.copy(
                                    stageText = "${HunterNaming.formatBotName(botNumber)} Backup ($idx/$countToCreate) • $stage",
                                ),
                            )
                        }
                    }
                }
                when (outcome) {
                    is GuestCreateOutcome.Success -> {
                        val bot = outcome.account
                        created++
                        deviceMap[bot.uid] = device
                        _state.update { cur ->
                            cur.copy(
                                bots = cur.bots + bot,
                                genProgress = cur.genProgress.copy(
                                    done = idx,
                                    stageText = "Created ${bot.nickname} (${bot.uid})",
                                ),
                            )
                        }
                        storage?.saveDevices(deviceMap.toMap())
                        persistBotsSnapshot()
                        addLog("Created guest bot ${bot.nickname} (UID ${bot.uid}, Lv.${bot.level})", LogLevel.SUCCESS)
                    }
                    is GuestCreateOutcome.Failed -> {
                        _state.update { cur ->
                            cur.copy(
                                genProgress = cur.genProgress.copy(
                                    done = idx,
                                    stageText = "Bot #$idx failed [${outcome.stage}]: ${outcome.reason}",
                                ),
                            )
                        }
                        addLog(
                            "Guest bot #$idx failed [${outcome.stage}] (${cfg.region}): ${outcome.reason}",
                            LogLevel.ERROR,
                        )
                    }
                }
                if (idx < countToCreate) delay(450L)
            }
        } finally {
            _state.update {
                it.copy(genProgress = BatchGenProgress(active = false))
            }
        }
        return created
    }

    fun refreshGuildInfo() {
        engineScope.launch {
            val cfg = _state.value.config
            val cid = cfg.clanUid.trim()
            if (cid.isBlank()) {
                addLog("Enter a Guild UID first to fetch live guild details", LogLevel.WARNING)
                return@launch
            }
            var tokenBot = _state.value.bots.firstOrNull { it.jwtToken.isNotBlank() && !it.isPaused }
            if (tokenBot == null) {
                val candidate = _state.value.bots.firstOrNull { !it.isPaused }
                if (candidate != null) {
                    addLog("Authenticating ${candidate.nickname.ifBlank { candidate.uid }} for Guild lookup...", LogLevel.INFO)
                    val dev = deviceMap.getOrPut(candidate.uid) { apiClient.createDeviceProfile(cfg.region) }
                    when (val outcome = apiClient.loginExistingAccount(candidate, cfg.region, cfg.gamePackage, dev)) {
                        is LoginOutcome.Success -> {
                            tokenBot = outcome.account
                            updateBotInState(outcome.account)
                        }
                        is LoginOutcome.Banned -> addLog(outcome.reason, LogLevel.ERROR)
                        is LoginOutcome.Failed -> addLog(outcome.reason, LogLevel.WARNING)
                    }
                }
            }

            if (tokenBot == null) {
                addLog("No authenticated bot available yet — press START to spin up bots", LogLevel.WARNING)
                return@launch
            }
            val live = apiClient.fetchClanInfoLive(
                jwtToken = tokenBot.jwtToken,
                region = cfg.region,
                clanId = cid,
                previous = _state.value.clanInfo,
                preferredServerUrl = tokenBot.serverUrl,
            )
            if (live != null) {
                _state.update { it.copy(clanInfo = live) }
                storage?.saveClanInfo(live)
                addLog(
                    "Guild ${live.clanName} [${live.clanId}] • Lv.${live.level} • ${live.memberCount}/${live.capacity} • Glory ${live.totalGlory}",
                    LogLevel.GLORY,
                )
            } else {
                addLog("Could not fetch Guild $cid on server ${cfg.region}", LogLevel.WARNING)
            }
        }
    }

    fun startEngine() {
        if (_state.value.isRunning) return
        val cfg = _state.value.config
        if (cfg.clanUid.trim().isEmpty()) {
            addLog("Guild UID khali hai — Config mein apna Guild UID daalo!", LogLevel.WARNING)
        }

        stopRequested.set(false)
        targetReachedNotified.set(false)
        activeCoordinators.clear()
        val cid = cfg.clanUid.trim()
        _state.update {
            it.copy(
                isRunning = true,
                isStopping = false,
                sessionGlory = 0L,
                liveMatches = 0,
                startedAtMs = System.currentTimeMillis(),
                squadTelemetries = emptyList(),
                totalInvitedBots = 0,
                totalJoinedSquadBots = 0,
                totalSquadSlots = 0,
                guildJoinState = computeIdleGuildJoinState(cid, it.bots),
            )
        }

        masterJob?.cancel()
        masterJob = engineScope.launch {
            try {
                runEngineLoop()
            } catch (_: CancellationException) {
            } catch (e: Exception) {
                addLog("Engine error: ${e.message}", LogLevel.ERROR)
            } finally {
                activeCoordinators.clear()
                _state.update { cur ->
                    cur.copy(
                        isRunning = false,
                        isStopping = false,
                        liveMatches = 0,
                        startedAtMs = 0L,
                        squadTelemetries = emptyList(),
                        totalInvitedBots = 0,
                        totalJoinedSquadBots = 0,
                        totalSquadSlots = 0,
                        guildJoinState = computeIdleGuildJoinState(cur.config.clanUid.trim(), cur.bots),
                        bots = cur.bots.map { b ->
                            if (b.isPaused) b
                            else b.copy(
                                status = BotRuntimeStatus.IDLE,
                                activeMatches = 0,
                                statusDetail = "Stopped",
                            )
                        },
                    )
                }
                addLog("Glory Bot Engine stopped", LogLevel.INFO)
            }
        }
    }

    fun stopEngine() {
        if (!_state.value.isRunning && masterJob?.isActive != true) return
        stopRequested.set(true)
        _state.update { it.copy(isStopping = true) }
        addLog("Stopping all bot squads cleanly...", LogLevel.WARNING)
        masterJob?.cancel()
        genJob?.cancel()
    }

    private suspend fun runEngineLoop() = coroutineScope {
        val cfg = _state.value.config
        val targetCount = cfg.botCount.coerceIn(1, HunterNaming.MAX_BOT_LIMIT)
        var activePool = _state.value.bots.filter { !it.isPaused }

        if (activePool.size < targetCount) {
            val missing = targetCount - activePool.size
            addLog("Auto-creating $missing guest bots for ${targetCount}-bot roster...", LogLevel.INFO)
            generateMissingBots(missing, isAutoStart = true)
            activePool = _state.value.bots.filter { !it.isPaused }
        }

        if (stopRequested.get()) return@coroutineScope

        val runBots = activePool.take(targetCount)
        if (runBots.isEmpty()) {
            addLog("No active bots available to start. Check Console error details or import accounts.json.", LogLevel.ERROR)
            return@coroutineScope
        }

        val captainUid = cfg.captainUid.trim().takeIf { it.all(Char::isDigit) && it.length >= 6 } ?: ""
        val chunkSize = if (captainUid.isNotEmpty()) 3 else 4
        val squads = runBots.chunked(chunkSize)
        addLog(
            "Launching ${runBots.size} bots in ${squads.size} squad(s) • Server ${cfg.region} • ${cfg.gamePackage.shortName}",
            LogLevel.SQUAD,
        )

        // Guild live telemetry polling loop
        launch {
            delay(5_000L)
            while (isActive && !stopRequested.get()) {
                val curCfg = _state.value.config
                val cid = curCfg.clanUid.trim()
                val tokenBot = _state.value.bots.firstOrNull { it.jwtToken.isNotBlank() && !it.isPaused }
                if (cid.isNotBlank() && tokenBot != null) {
                    val live = apiClient.fetchClanInfoLive(
                        jwtToken = tokenBot.jwtToken,
                        region = curCfg.region,
                        clanId = cid,
                        previous = _state.value.clanInfo,
                        preferredServerUrl = tokenBot.serverUrl,
                    )
                    if (live != null) {
                        _state.update { it.copy(clanInfo = live) }
                        storage?.saveClanInfo(live)
                    }
                }
                delay(30_000L)
            }
        }

        activeCoordinators.clear()
        squads.forEachIndexed { idx, squadList ->
            val squadNum = idx + 1
            val leaderUid = captainUid.ifBlank { squadList.first().uid }
            val coordinator = SquadCoordinator(
                squadIndex = squadNum,
                leaderUid = leaderUid,
                isPlayWithCaptain = captainUid.isNotEmpty(),
                expectedBotCount = squadList.size,
                squadBots = squadList,
            )
            activeCoordinators[squadNum] = coordinator
            publishSquadTelemetry()
            squadList.forEachIndexed { memberIdx, bot ->
                launch {
                    delay(idx * 450L + memberIdx * 380L)
                    runBotWorker(
                        initialBot = bot,
                        squadBots = squadList,
                        coordinator = coordinator,
                        captainUid = captainUid,
                    )
                }
            }
        }
    }

    private suspend fun runBotWorker(
        initialBot: BotAccount,
        squadBots: List<BotAccount>,
        coordinator: SquadCoordinator,
        captainUid: String,
    ) {
        var currentUid = initialBot.uid
        var lastTokenAt = 0L

        while (!stopRequested.get()) {
            val latestBot = _state.value.bots.firstOrNull { it.uid == currentUid }
            if (latestBot == null) break

            if (latestBot.isPaused) {
                delay(1500L)
                continue
            }

            val cfg = _state.value.config
            val dev = deviceMap.getOrPut(currentUid) {
                apiClient.createDeviceProfile(cfg.region).also {
                    engineScope.launch { storage?.saveDevices(deviceMap.toMap()) }
                }
            }

            val needsLogin = latestBot.jwtToken.isBlank() ||
                (System.currentTimeMillis() - lastTokenAt) > 10_800_000L // 3h

            var activeBot = latestBot
            if (needsLogin) {
                updateBotStatus(currentUid, BotRuntimeStatus.CONNECTING, "Logging in (${cfg.region})...")
                when (val outcome = apiClient.loginExistingAccount(latestBot, cfg.region, cfg.gamePackage, dev)) {
                    is LoginOutcome.Success -> {
                        activeBot = outcome.account
                        lastTokenAt = System.currentTimeMillis()
                        updateBotInState(activeBot.copy(status = BotRuntimeStatus.AUTHENTICATED, statusDetail = "Auth OK"))
                        addLog("[S${coordinator.squadIndex}] ${activeBot.nickname} logged in (Lv.${activeBot.level})", LogLevel.SUCCESS)
                    }
                    is LoginOutcome.Banned -> {
                        addLog("[S${coordinator.squadIndex}] UID $currentUid banned — generating replacement guest...", LogLevel.ERROR)
                        updateBotStatus(currentUid, BotRuntimeStatus.ERROR, "Account banned")
                        val replacementSeq = allocateNextBotNumber()
                        val replacementOutcome = apiClient.createGuestAccount(
                            region = cfg.region,
                            botNumber = replacementSeq,
                            gamePackage = cfg.gamePackage,
                            device = dev,
                            routeOffset = coordinator.squadIndex,
                        ) {}
                        if (replacementOutcome is GuestCreateOutcome.Success) {
                            val replacement = replacementOutcome.account
                            deviceMap[replacement.uid] = dev
                            _state.update { cur ->
                                cur.copy(bots = cur.bots.filterNot { it.uid == currentUid } + replacement)
                            }
                            currentUid = replacement.uid
                            activeBot = replacement
                            lastTokenAt = System.currentTimeMillis()
                            persistBotsSnapshot()
                            addLog("[S${coordinator.squadIndex}] Replaced with ${replacement.nickname} (${replacement.uid})", LogLevel.SUCCESS)
                        } else {
                            val err = (replacementOutcome as? GuestCreateOutcome.Failed)
                                ?.let { "${it.stage}: ${it.reason}" } ?: "unknown"
                            addLog("[S${coordinator.squadIndex}] Replacement failed ($err)", LogLevel.ERROR)
                            delay(10_000L)
                            continue
                        }
                    }
                    is LoginOutcome.Failed -> {
                        updateBotStatus(currentUid, BotRuntimeStatus.ERROR, outcome.reason.take(40))
                        addLog("[S${coordinator.squadIndex}] Login retry for $currentUid: ${outcome.reason}", LogLevel.WARNING)
                        delay(5_000L)
                        continue
                    }
                }
            }

            // Auto-Join Target Guild
            val cid = cfg.clanUid.trim()
            if (cfg.autoJoinClan && cid.isNotBlank()) {
                val pairKey = "${activeBot.uid}:$cid"
                if (joinedClanPairs.contains(pairKey)) {
                    if (!activeBot.clanJoined || activeBot.clanId != cid) {
                        activeBot = activeBot.copy(clanJoined = true, clanId = cid)
                        updateBotInState(activeBot)
                    }
                    _state.update { it.copy(guildJoinState = GuildJoinState.JOINED) }
                } else {
                    updateBotStatus(activeBot.uid, BotRuntimeStatus.JOINING_CLAN, "Joining Guild $cid...")
                    _state.update { cur ->
                        if (cur.guildJoinState != GuildJoinState.JOINED) {
                            cur.copy(guildJoinState = GuildJoinState.JOINING)
                        } else {
                            cur
                        }
                    }
                    val (joinedOk, msg) = apiClient.joinClan(
                        jwtToken = activeBot.jwtToken,
                        clanId = cid,
                        region = cfg.region,
                        preferredServerUrl = activeBot.serverUrl,
                    )
                    if (joinedOk) {
                        joinedClanPairs.add(pairKey)
                        engineScope.launch { storage?.saveJoinedClans(joinedClanPairs.toSet()) }
                        activeBot = activeBot.copy(clanJoined = true, clanId = cid)
                        updateBotInState(activeBot)
                        _state.update { it.copy(guildJoinState = GuildJoinState.JOINED) }
                        val note = if (msg == "ALREADY_IN") "already in Guild" else "joined Guild"
                        addLog("[S${coordinator.squadIndex}] ${activeBot.nickname} $note $cid", LogLevel.GLORY)
                    } else {
                        _state.update { cur ->
                            val anyJoined = cur.bots.any { it.clanJoined && it.clanId == cid }
                            cur.copy(guildJoinState = if (anyJoined) GuildJoinState.JOINED else GuildJoinState.FAILED)
                        }
                        addLog("[S${coordinator.squadIndex}] ${activeBot.nickname} guild join skipped ($msg)", LogLevel.WARNING)
                    }
                }
            }

            // Connect functional lobby TCP + play match cycle
            runLobbyAndMatchCycle(
                bot = activeBot,
                squadBots = squadBots,
                coordinator = coordinator,
                captainUid = captainUid,
            )

            if (!stopRequested.get()) {
                delay(2_200L)
            }
        }
    }

    private suspend fun runLobbyAndMatchCycle(
        bot: BotAccount,
        squadBots: List<BotAccount>,
        coordinator: SquadCoordinator,
        captainUid: String,
    ) = coroutineScope {
        val accId = bot.accountId.toLongOrNull() ?: bot.uid.toLongOrNull() ?: return@coroutineScope
        val aesAk = ProtoAndCrypto.hexToBytes(bot.aesAkHex).takeIf { it.size == 16 } ?: FreeFireConstants.AES_KEY
        val ivI = ProtoAndCrypto.hexToBytes(bot.ivIHex).takeIf { it.size == 16 } ?: FreeFireConstants.AES_IV
        val srvTime = if (bot.serverTime > 0L) bot.serverTime else System.currentTimeMillis() / 1000L
        val reg = _state.value.config.region
        val isLeader = bot.uid == coordinator.leaderUid && !coordinator.isPlayWithCaptain

        val funcHostPort = bot.functionalAddrs.ifBlank { "202.81.106.94:39699" }
        val fHost = funcHostPort.substringBefore(":")
        val fPort = funcHostPort.substringAfter(":", "39699").toIntOrNull() ?: 39699

        var socket: Socket? = null
        var chatJob: Job? = null
        var pingJob: Job? = null
        var keepAliveJob: Job? = null
        var leaderLogicJob: Job? = null

        var foundMatch: MatchFoundData? = null
        var teamJoined = false

        try {
            val resolvedIp = apiClient.resolveHost(fHost)
            val s = Socket()
            s.tcpNoDelay = true
            s.soTimeout = 15_000
            s.connect(InetSocketAddress(resolvedIp, fPort), 10_000)
            socket = s

            val out = s.getOutputStream()
            val input = s.getInputStream()
            coordinator.botWriters[bot.uid] = out

            val startupPkt = SquadPackets.buildTcpStartupPacket(
                accountId = accId,
                token = bot.jwtToken,
                serverTime = srvTime,
                key = aesAk,
                iv = ivI,
                region = reg,
                type = "OnLine",
            )
            coordinator.sendPacket(bot.uid, startupPkt)
            updateBotStatus(bot.uid, BotRuntimeStatus.ONLINE, "Squad ${coordinator.squadIndex} lobby")

            // Optional Informational Chat Socket
            val infoAddr = bot.informationalAddrs.trim()
            if (infoAddr.isNotBlank() && infoAddr != funcHostPort) {
                chatJob = launch {
                    runChatKeepaliveSocket(infoAddr, accId, bot.jwtToken, srvTime, aesAk, ivI, reg)
                }
            }

            // Periodic HTTP Ping
            pingJob = launch {
                val pingBase = FreeFireConstants.regionBaseUrl(reg).trimEnd('/')
                val pingUrl = "$pingBase/Ping"
                while (isActive && !stopRequested.get()) {
                    apiClient.sendHttpPing(pingUrl, accId, bot.jwtToken, bot.releaseVersion)
                    delay(20_000L)
                }
            }

            // TCP Lobby KeepAlive
            keepAliveJob = launch {
                val ka = SquadPackets.keepAliveBytes(reg)
                while (isActive && !stopRequested.get()) {
                    delay(14_000L)
                    if (!coordinator.sendPacket(bot.uid, ka)) break
                }
            }

            // Squad Leader / Solo Matchmaking Orchestration
            if (isLeader) {
                leaderLogicJob = launch {
                    delay(700L)
                    val createPkt = SquadPackets.createTeamPacket(aesAk, ivI, reg, bot.clientVersion)
                    coordinator.sendPacket(bot.uid, createPkt)
                    coordinator.lastTeamCreatedAt = System.currentTimeMillis()
                    coordinator.confirmedUids.add(bot.uid)
                    if (bot.accountId.isNotBlank()) coordinator.confirmedUids.add(bot.accountId)
                    coordinator.stage = SquadStage.INVITING
                    coordinator.detail = "Leader ready • Inviting squad bots"
                    publishSquadTelemetry()
                    updateBotStatus(bot.uid, BotRuntimeStatus.IN_TEAM, "Leader created squad")
                    delay(500L)

                    val peerBots = squadBots.filter { it.uid != bot.uid }
                    if (peerBots.isEmpty()) {
                        coordinator.stage = SquadStage.SQUAD_FULL
                        coordinator.detail = "Solo bot ready • Starting..."
                        publishSquadTelemetry()
                        coordinator.sendPacket(bot.uid, SquadPackets.readyForGamePacket(accId, aesAk, ivI, reg))
                        delay(350L)
                        coordinator.sendPacket(bot.uid, SquadPackets.startMatchTeamPacket(accId, aesAk, ivI, reg))
                        coordinator.matchSearchStarted = true
                        coordinator.lastStartSentAt = System.currentTimeMillis()
                        coordinator.stage = SquadStage.MATCHING
                        coordinator.detail = "Searching BR Match..."
                        publishSquadTelemetry()
                        updateBotStatus(bot.uid, BotRuntimeStatus.SEARCHING, "BR Matchmaking...")
                        addLog("[S${coordinator.squadIndex}] Solo bot searching BR match...", LogLevel.MATCH)
                    } else {
                        // Invite all squad bots and immediately auto-start once squad is full (or after join window)
                        val deadline = System.currentTimeMillis() + 22_000L
                        while (isActive && !stopRequested.get() && !coordinator.matchSearchStarted) {
                            for (peer in peerBots) {
                                val pLatest = _state.value.bots.firstOrNull { it.uid == peer.uid } ?: peer
                                val peerAccId = pLatest.accountId.toLongOrNull() ?: pLatest.uid.toLongOrNull() ?: continue
                                if (pLatest.uid !in coordinator.confirmedUids && pLatest.accountId !in coordinator.confirmedUids) {
                                    coordinator.sendPacket(
                                        bot.uid,
                                        SquadPackets.invitePlayerPacket(peerAccId, aesAk, ivI, reg),
                                    )
                                    coordinator.invitedOnce.add(pLatest.uid)
                                }
                            }
                            val joinedTotal = coordinator.joinedCount()
                            val isFull = joinedTotal >= squadBots.size
                            coordinator.stage = if (isFull) SquadStage.SQUAD_FULL else SquadStage.INVITING
                            coordinator.detail = if (isFull) {
                                "Squad FULL ($joinedTotal/${squadBots.size}) • Auto-starting!"
                            } else {
                                "Invited ${coordinator.invitedOnce.size} • Joined $joinedTotal/${squadBots.size}"
                            }
                            publishSquadTelemetry()

                            if (isFull || System.currentTimeMillis() > deadline) {
                                coordinator.stage = SquadStage.SQUAD_FULL
                                coordinator.detail = "Starting BR ($joinedTotal/${squadBots.size} ready)"
                                publishSquadTelemetry()
                                coordinator.sendPacket(bot.uid, SquadPackets.readyForGamePacket(accId, aesAk, ivI, reg))
                                delay(350L)
                                coordinator.sendPacket(bot.uid, SquadPackets.startMatchTeamPacket(accId, aesAk, ivI, reg))
                                coordinator.matchSearchStarted = true
                                coordinator.lastStartSentAt = System.currentTimeMillis()
                                coordinator.stage = SquadStage.MATCHING
                                coordinator.detail = "BR Matchmaking ($joinedTotal/${squadBots.size})"
                                publishSquadTelemetry()
                                updateBotStatus(bot.uid, BotRuntimeStatus.SEARCHING, "BR Matchmaking ($joinedTotal P)...")
                                addLog(
                                    "[S${coordinator.squadIndex}] Squad full ($joinedTotal/${squadBots.size}) • Match AUTO-STARTED!",
                                    LogLevel.SQUAD,
                                )
                                break
                            }
                            delay(900L)
                        }
                    }
                }
            }

            // TCP Frame Read & Reassembly Loop
            val recvAcc = ByteArrayOutputStream()
            val tmp = ByteArray(16_384)
            val peerIdsSet = squadBots.flatMap { listOf(it.uid, it.accountId) }.filter { it.isNotBlank() }.toSet()
            val startedAt = System.currentTimeMillis()

            while (isActive && !stopRequested.get()) {
                val curBot = _state.value.bots.firstOrNull { it.uid == bot.uid }
                if (curBot?.isPaused == true) break
                if (System.currentTimeMillis() - startedAt > 180_000L && foundMatch == null) {
                    // Refresh lobby session if matchmaking took >3m without match
                    break
                }

                val readCount = try {
                    input.read(tmp)
                } catch (_: SocketTimeoutException) {
                    if (isLeader && coordinator.matchSearchStarted &&
                        System.currentTimeMillis() - coordinator.lastStartSentAt > 22_000L
                    ) {
                        coordinator.sendPacket(bot.uid, SquadPackets.startMatchTeamPacket(accId, aesAk, ivI, reg))
                        coordinator.lastStartSentAt = System.currentTimeMillis()
                    }
                    continue
                }
                if (readCount <= 0) break
                recvAcc.write(tmp, 0, readCount)

                // Reassemble complete packets
                var buf = recvAcc.toByteArray()
                var consumed = 0
                while (buf.size - consumed >= 5) {
                    val remaining = buf.size - consumed
                    if (buf[consumed + 1] == 0.toByte()) {
                        val flen = ((buf[consumed + 2].toInt() and 0xFF) shl 16) or
                            ((buf[consumed + 3].toInt() and 0xFF) shl 8) or
                            (buf[consumed + 4].toInt() and 0xFF)
                        if (flen in 1..262_144) {
                            if (remaining < 5 + flen) break // wait for full packet
                            val frame = buf.copyOfRange(consumed, consumed + 5 + flen)
                            consumed += 5 + flen
                            val match = handleLobbyTcpFrame(
                                frame = frame,
                                bot = bot,
                                accId = accId,
                                aesAk = aesAk,
                                ivI = ivI,
                                reg = reg,
                                isLeader = isLeader,
                                captainUid = captainUid,
                                peerIds = peerIdsSet,
                                coordinator = coordinator,
                                teamJoinedCheck = { teamJoined },
                                onTeamJoined = { teamJoined = true },
                            )
                            if (match != null) {
                                foundMatch = match
                                break
                            }
                            continue
                        }
                    }
                    val frame = buf.copyOfRange(consumed, buf.size)
                    consumed = buf.size
                    val match = handleLobbyTcpFrame(
                        frame = frame,
                        bot = bot,
                        accId = accId,
                        aesAk = aesAk,
                        ivI = ivI,
                        reg = reg,
                        isLeader = isLeader,
                        captainUid = captainUid,
                        peerIds = peerIdsSet,
                        coordinator = coordinator,
                        teamJoinedCheck = { teamJoined },
                        onTeamJoined = { teamJoined = true },
                    )
                    if (match != null) {
                        foundMatch = match
                        break
                    }
                }
                if (consumed > 0) {
                    val leftover = if (consumed < buf.size) buf.copyOfRange(consumed, buf.size) else ByteArray(0)
                    recvAcc.reset()
                    if (leftover.isNotEmpty()) recvAcc.write(leftover)
                }
                if (foundMatch != null) break
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (!stopRequested.get()) {
                addLog("[S${coordinator.squadIndex}] ${bot.nickname} TCP reconnect (${e.message ?: "closed"})", LogLevel.WARNING)
            }
        } finally {
            coordinator.botWriters.remove(bot.uid)
            chatJob?.cancel()
            pingJob?.cancel()
            keepAliveJob?.cancel()
            leaderLogicJob?.cancel()
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }

        // Launch live UDP BR Match if found!
        val matchData = foundMatch
        if (matchData != null && !stopRequested.get()) {
            val mIdx = matchSeq.getAndIncrement()
            coordinator.resetForNextMatch()
            _state.update { cur ->
                cur.copy(
                    liveMatches = cur.liveMatches + 1,
                    bots = cur.bots.map {
                        if (it.uid == bot.uid) {
                            it.copy(
                                status = BotRuntimeStatus.IN_MATCH,
                                statusDetail = "Match #$mIdx (${matchData.serverIpPort})",
                                activeMatches = it.activeMatches + 1,
                            )
                        } else {
                            it
                        }
                    },
                )
            }

            UdpMatchRunner.playMatch(
                scope = this,
                apiClient = apiClient,
                match = matchData,
                region = reg,
                clientVersion = bot.clientVersion,
                accessToken = bot.accessToken,
                matchIndex = mIdx,
                isPausedCheck = {
                    stopRequested.get() || (_state.value.bots.firstOrNull { it.uid == bot.uid }?.isPaused == true)
                },
                onLog = { msg, lvl -> addLog("[${bot.nickname}] $msg", lvl) },
                onMatchCompleted = {
                    val nowStr = timeFmt.get()?.format(Date()) ?: "Done"
                    var savedGlory = 0L
                    var savedMatches = 0
                    var sessionAfter = 0L
                    var goalTarget = 1000L
                    _state.update { cur ->
                        val nextTotalGlory = cur.totalGlory + 2L
                        val nextSessionGlory = cur.sessionGlory + 2L
                        val nextTotalMatches = cur.totalMatchesCompleted + 1
                        savedGlory = nextTotalGlory
                        savedMatches = nextTotalMatches
                        sessionAfter = nextSessionGlory
                        goalTarget = cur.config.targetGlory
                        cur.copy(
                            totalGlory = nextTotalGlory,
                            sessionGlory = nextSessionGlory,
                            totalMatchesCompleted = nextTotalMatches,
                            bots = cur.bots.map {
                                if (it.uid == bot.uid) {
                                    it.copy(
                                        matchesPlayed = it.matchesPlayed + 1,
                                        gainedExp = it.gainedExp + 30L,
                                        lastMatchTime = nowStr,
                                    )
                                } else {
                                    it
                                }
                            },
                        )
                    }
                    if (sessionAfter >= goalTarget && targetReachedNotified.compareAndSet(false, true)) {
                        addLog("TARGET REACHED! Session Glory +$sessionAfter reached Guild Target $goalTarget!", LogLevel.GLORY)
                    }
                    storage?.saveStats(savedGlory, savedMatches)
                    persistBotsSnapshot()
                },
                onMatchFinishedCleanup = {
                    _state.update { cur ->
                        cur.copy(
                            liveMatches = (cur.liveMatches - 1).coerceAtLeast(0),
                            bots = cur.bots.map {
                                if (it.uid == bot.uid) {
                                    it.copy(
                                        activeMatches = (it.activeMatches - 1).coerceAtLeast(0),
                                        status = if (stopRequested.get()) BotRuntimeStatus.IDLE else BotRuntimeStatus.ONLINE,
                                        statusDetail = "Re-queuing...",
                                    )
                                } else {
                                    it
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    private suspend fun handleLobbyTcpFrame(
        frame: ByteArray,
        bot: BotAccount,
        accId: Long,
        aesAk: ByteArray,
        ivI: ByteArray,
        reg: String,
        isLeader: Boolean,
        captainUid: String,
        peerIds: Set<String>,
        coordinator: SquadCoordinator,
        teamJoinedCheck: () -> Boolean,
        onTeamJoined: () -> Unit,
    ): MatchFoundData? {
        if (frame.isEmpty()) return null
        val b0 = frame[0].toInt() and 0xFF

        // 0x06 Social / Friend Request -> Auto-Accept Captain or Squadmates
        if (b0 == 0x06 && frame.size > 20) {
            val reqUid = SquadPackets.parseSocialFriendUid(frame, bot.accountId)
            if (reqUid != null) {
                if (captainUid.isBlank() || reqUid.toString() == captainUid) {
                    val ok = apiClient.confirmFriendRequest(
                        jwtToken = bot.jwtToken,
                        serverUrl = bot.serverUrl,
                        releaseVersion = bot.releaseVersion,
                        targetUid = reqUid,
                        ownAccountId = accId,
                    )
                    if (ok) {
                        addLog("[${bot.nickname}] Accepted friend request from $reqUid", LogLevel.SQUAD)
                    }
                }
            }
            return null
        }

        // 0x05 Team Roster / Invite
        if (b0 == 0x05 && frame.size > 10) {
            val parsed = SquadPackets.parseTeamInviteAndRoster(
                rawBytes = frame,
                ownUid = bot.uid,
                ownAccountId = bot.accountId,
                knownPeers = peerIds,
                leaderUid = coordinator.leaderUid,
            )
            if (parsed.confirmedUids.isNotEmpty()) {
                coordinator.confirmedUids.addAll(parsed.confirmedUids)
                publishSquadTelemetry()
            }
            if (!isLeader && !teamJoinedCheck() && !parsed.groupId.isNullOrBlank()) {
                val inviterNum = parsed.inviterUid?.toLongOrNull()
                    ?: coordinator.leaderUid.toLongOrNull()
                if (inviterNum != null && inviterNum > 100_000L) {
                    val acceptPkt = SquadPackets.acceptTeamInvitePacket(
                        targetUid = inviterNum,
                        groupId = parsed.groupId,
                        key = aesAk,
                        iv = ivI,
                        region = reg,
                        gameVersion = bot.clientVersion,
                    )
                    if (coordinator.sendPacket(bot.uid, acceptPkt)) {
                        onTeamJoined()
                        coordinator.confirmedUids.add(bot.uid)
                        if (bot.accountId.isNotBlank()) coordinator.confirmedUids.add(bot.accountId)
                        coordinator.invitedOnce.add(bot.uid)
                        publishSquadTelemetry()
                        delay(350L)
                        coordinator.sendPacket(bot.uid, SquadPackets.readyForGamePacket(accId, aesAk, ivI, reg))
                        updateBotStatus(bot.uid, BotRuntimeStatus.IN_TEAM, "Joined squad & Ready")
                        addLog("[S${coordinator.squadIndex}] ${bot.nickname} joined team & Ready!", LogLevel.SQUAD)
                    }
                }
            }
            return null
        }

        // 0x03 Match Found!
        if (b0 == 0x03 && frame.size >= 150) {
            val match = SquadPackets.parseMatchFound(frame, bot.accountId)
            if (match != null) {
                coordinator.stage = SquadStage.IN_MATCH
                coordinator.detail = "In Match -> ${match.serverIpPort}"
                publishSquadTelemetry()
                addLog(
                    "[S${coordinator.squadIndex}] ${bot.nickname} MATCH FOUND -> ${match.serverIpPort}",
                    LogLevel.MATCH,
                )
                return match
            }
        }
        return null
    }

    private suspend fun runChatKeepaliveSocket(
        addr: String,
        accId: Long,
        jwt: String,
        srvTime: Long,
        aesAk: ByteArray,
        ivI: ByteArray,
        reg: String,
    ) {
        val host = addr.substringBefore(":")
        val port = addr.substringAfter(":", "39801").toIntOrNull() ?: 39801
        var sock: Socket? = null
        try {
            val ip = apiClient.resolveHost(host)
            sock = Socket().apply {
                tcpNoDelay = true
                soTimeout = 15_000
                connect(InetSocketAddress(ip, port), 8_000)
            }
            val out = sock.getOutputStream()
            out.write(SquadPackets.buildTcpStartupPacket(accId, jwt, srvTime, aesAk, ivI, reg, type = "Chat"))
            out.flush()
            val ka = SquadPackets.keepAliveBytes(reg)
            while (!stopRequested.get() && !sock.isClosed) {
                delay(18_000L)
                out.write(ka)
                out.flush()
            }
        } catch (_: Exception) {
        } finally {
            try {
                sock?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun updateBotInState(bot: BotAccount) {
        _state.update { cur ->
            val exists = cur.bots.any { it.uid == bot.uid }
            val next = if (exists) {
                cur.bots.map { if (it.uid == bot.uid) bot else it }
            } else {
                cur.bots + bot
            }
            cur.copy(bots = next)
        }
        persistBotsSnapshot()
    }

    private fun updateBotStatus(uid: String, status: BotRuntimeStatus, detail: String) {
        _state.update { cur ->
            cur.copy(
                bots = cur.bots.map {
                    if (it.uid == uid) it.copy(status = status, statusDetail = detail) else it
                },
            )
        }
    }

    private fun persistBotsSnapshot() {
        val snap = _state.value.bots
        engineScope.launch {
            persistMutex.withLock {
                storage?.saveAccounts(snap)
            }
        }
    }

    private fun addLog(message: String, level: LogLevel) {
        val ts = timeFmt.get()?.format(Date()) ?: "00:00:00"
        val entry = BotLogEntry(
            id = logSeq.getAndIncrement(),
            time = ts,
            message = message,
            level = level,
        )
        _state.update { cur ->
            val updated = (cur.logs + entry).let { list ->
                if (list.size > 300) list.takeLast(300) else list
            }
            cur.copy(logs = updated)
        }
    }
}
