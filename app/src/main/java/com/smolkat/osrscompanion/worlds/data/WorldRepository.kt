package com.smolkat.osrscompanion.worlds.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.smolkat.osrscompanion.worlds.core.FilterPreset
import com.smolkat.osrscompanion.worlds.core.PingStats
import com.smolkat.osrscompanion.worlds.core.PingStatus
import com.smolkat.osrscompanion.worlds.core.SlrParser
import com.smolkat.osrscompanion.worlds.core.WorldEntry
import com.smolkat.osrscompanion.worlds.core.WorldFilter
import com.smolkat.osrscompanion.worlds.core.WorldFilterState
import com.smolkat.osrscompanion.worlds.core.WorldRow
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class WorldRepository(context: Context) {

    interface Listener {
        fun onStateChanged()
    }

    private val store = WorldStore(context.applicationContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val fetchExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile
    private var pingExecutor: ExecutorService = Executors.newFixedThreadPool(12)
    private val dnsCache = ConcurrentHashMap<String, InetAddress>()
    private val pingGeneration = AtomicInteger(0)
    private val pingDoneCount = AtomicInteger(0)
    private val pingTotalCount = AtomicInteger(0)
    private val listeners = LinkedHashSet<Listener>()

    private var notifyScheduled = false
    private var persistPingsScheduled = false

    @Volatile
    var settings: AppSettings = store.loadSettings()
        private set

    @Volatile
    var filterState: WorldFilterState = store.loadFilterState()
        private set

    @Volatile
    var favorites: Set<Int> = store.loadFavorites()
        private set

    @Volatile
    var notes: Map<Int, String> = store.loadNotes()
        private set

    @Volatile
    var customPresets: List<FilterPreset> = store.loadCustomPresets()
        private set

    @Volatile
    var worlds: List<WorldEntry> = emptyList()
        private set

    @Volatile
    var lastFetchedAtMs: Long = 0L
        private set

    @Volatile
    var isRefreshing: Boolean = false
        private set

    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    var isUsingCacheOnly: Boolean = false
        private set

    @Volatile
    var isPinging: Boolean = false
        private set

    val pingCompleted: Int get() = pingDoneCount.get()
    val pingTargetTotal: Int get() = pingTotalCount.get()

    private val pingsMap = ConcurrentHashMap<Int, PingStats>()

    init {
        val (cachedWorlds, cachedAt) = store.loadCachedWorlds()
        worlds = cachedWorlds
        lastFetchedAtMs = cachedAt
        isUsingCacheOnly = cachedWorlds.isNotEmpty()
        pingsMap.putAll(store.loadCachedPings())
        rebuildPingExecutor(settings.pingConcurrency)
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun snapshotRows(): List<WorldRow> {
        val currentWorlds = worlds
        val currentFavs = favorites
        val currentNotes = notes
        val out = ArrayList<WorldRow>(currentWorlds.size)
        for (w in currentWorlds) {
            out.add(
                WorldRow(
                    world = w,
                    ping = pingsMap[w.id] ?: PingStats(),
                    isFavorite = w.id in currentFavs,
                    note = currentNotes[w.id].orEmpty()
                )
            )
        }
        return out
    }

    fun filteredRows(): List<WorldRow> =
        WorldFilter.apply(
            rows = snapshotRows(),
            state = filterState,
            userTotalLevel = settings.userTotalLevel,
            pinFavorites = settings.pinFavoritesTop
        )

    fun rowForWorld(worldId: Int): WorldRow? {
        val w = worlds.firstOrNull { it.id == worldId } ?: return null
        return WorldRow(
            world = w,
            ping = pingsMap[w.id] ?: PingStats(),
            isFavorite = w.id in favorites,
            note = notes[w.id].orEmpty()
        )
    }

    fun allPresets(): List<FilterPreset> =
        WorldFilter.builtInPresets() + customPresets

    fun totalPlayersOnline(): Int = worlds.sumOf { it.safePlayers }

    fun pingedWorldCount(): Int = pingsMap.values.count { it.status == PingStatus.OK && it.lastMs != null }

    fun refreshWorlds(triggerAutoPing: Boolean = false) {
        if (isRefreshing) return
        isRefreshing = true
        lastError = null
        notifyImmediate()

        fetchExecutor.execute {
            try {
                val bytes = downloadSlrBytes()
                val parsed = SlrParser.parse(bytes).sortedBy { it.id }
                val now = System.currentTimeMillis()
                store.saveCachedWorlds(parsed, now)

                mainHandler.post {
                    worlds = parsed
                    lastFetchedAtMs = now
                    isUsingCacheOnly = false
                    isRefreshing = false
                    lastError = null
                    notifyImmediate()

                    if (triggerAutoPing || settings.autoPingOnRefresh) {
                        val visible = filteredRows().map { it.world }
                        pingWorlds(visible)
                    }
                }
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Unable to fetch world list"
                mainHandler.post {
                    isRefreshing = false
                    lastError = msg
                    if (worlds.isNotEmpty()) isUsingCacheOnly = true
                    notifyImmediate()
                }
            }
        }
    }

    private fun downloadSlrBytes(): ByteArray {
        var lastException: Exception? = null
        for (urlStr in SLR_ENDPOINTS) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(urlStr)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 10000
                    instanceFollowRedirects = true
                    useCaches = false
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/octet-stream,*/*")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code from Jagex world list")
                }
                val out = ByteArrayOutputStream(32768)
                conn.inputStream.use { input ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.size >= 6) return bytes
            } catch (e: Exception) {
                lastException = e
            } finally {
                conn?.disconnect()
            }
        }
        throw lastException ?: IllegalStateException("Failed to download world list")
    }

    fun pingWorlds(targetWorlds: List<WorldEntry>) {
        if (targetWorlds.isEmpty()) return
        val gen = pingGeneration.incrementAndGet()
        val ordered = targetWorlds.sortedWith(
            compareBy<WorldEntry>({ it.id !in favorites }, { it.id })
        )
        pingDoneCount.set(0)
        pingTotalCount.set(ordered.size)
        isPinging = true

        for (w in ordered) {
            val prev = pingsMap[w.id] ?: PingStats()
            pingsMap[w.id] = prev.copy(status = PingStatus.PINGING)
        }
        notifyImmediate()

        val cfg = settings
        val exec = pingExecutor
        for (w in ordered) {
            exec.execute {
                if (pingGeneration.get() != gen) return@execute
                val result = measureTcpPing(w.host, cfg.pingPortMode, cfg.pingTimeoutMs)
                if (pingGeneration.get() != gen) return@execute

                val now = System.currentTimeMillis()
                val prev = pingsMap[w.id] ?: PingStats()
                pingsMap[w.id] = if (result != null) {
                    prev.recordSuccess(result.first, result.second, now)
                } else {
                    prev.recordTimeout(now)
                }
                val done = pingDoneCount.incrementAndGet()
                if (done >= ordered.size) {
                    mainHandler.post {
                        if (pingGeneration.get() == gen) {
                            isPinging = false
                            schedulePersistPings()
                            notifyImmediate()
                        }
                    }
                } else {
                    scheduleThrottledNotify()
                }
            }
        }
    }

    fun pingRegionRepresentatives() {
        val reps = worlds
            .groupBy { it.region }
            .values
            .mapNotNull { group -> group.firstOrNull { it.isOnline && it.isStandard } ?: group.firstOrNull() }
        pingWorlds(reps)
    }

    fun pingFavoritesOnly() {
        val favWorlds = worlds.filter { it.id in favorites }
        if (favWorlds.isNotEmpty()) pingWorlds(favWorlds)
    }

    fun pingSingleWorld(world: WorldEntry, samples: Int = 1, onDone: (() -> Unit)? = null) {
        val count = samples.coerceIn(1, 5)
        val cfg = settings
        val prev = pingsMap[world.id] ?: PingStats()
        pingsMap[world.id] = prev.copy(status = PingStatus.PINGING)
        notifyImmediate()

        pingExecutor.execute {
            for (i in 0 until count) {
                val res = measureTcpPing(world.host, cfg.pingPortMode, cfg.pingTimeoutMs)
                val now = System.currentTimeMillis()
                val cur = pingsMap[world.id] ?: PingStats()
                pingsMap[world.id] = if (res != null) {
                    cur.recordSuccess(res.first, res.second, now)
                } else {
                    cur.recordTimeout(now)
                }
                if (i < count - 1) {
                    scheduleThrottledNotify()
                    try {
                        Thread.sleep(160L)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
            schedulePersistPings()
            mainHandler.post {
                notifyImmediate()
                onDone?.invoke()
            }
        }
    }

    fun cancelPinging() {
        pingGeneration.incrementAndGet()
        isPinging = false
        for ((id, stats) in pingsMap) {
            if (stats.status == PingStatus.PINGING) {
                pingsMap[id] = stats.copy(
                    status = if (stats.lastMs != null) PingStatus.OK else PingStatus.UNKNOWN
                )
            }
        }
        notifyImmediate()
    }

    private fun measureTcpPing(host: String, portMode: PingPortMode, timeoutMs: Int): Pair<Int, Int>? {
        val addr = dnsCache[host] ?: runCatching {
            InetAddress.getByName(host).also { dnsCache[host] = it }
        }.getOrNull() ?: return null

        val ports = when (portMode) {
            PingPortMode.AUTO -> intArrayOf(43594, 443)
            PingPortMode.GAME_43594 -> intArrayOf(43594)
            PingPortMode.HTTPS_443 -> intArrayOf(443)
        }

        for (port in ports) {
            var socket: Socket? = null
            try {
                socket = Socket()
                val startNs = System.nanoTime()
                socket.connect(InetSocketAddress(addr, port), timeoutMs)
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
                return elapsedMs to port
            } catch (_: Exception) {
                // Try next port if configured in AUTO mode
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    fun updateFilter(transform: (WorldFilterState) -> WorldFilterState) {
        filterState = transform(filterState)
        store.saveFilterState(filterState)
        notifyImmediate()
    }

    fun applyPreset(preset: FilterPreset) {
        filterState = preset.filter
        store.saveFilterState(filterState)
        notifyImmediate()
    }

    fun saveCurrentAsPreset(name: String, description: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val preset = FilterPreset(
            id = "custom_${System.currentTimeMillis()}",
            name = cleanName,
            description = description.trim().ifEmpty { "Saved world list filter" },
            filter = filterState.copy(query = ""),
            builtIn = false
        )
        customPresets = customPresets + preset
        store.saveCustomPresets(customPresets)
        notifyImmediate()
    }

    fun deleteCustomPreset(id: String) {
        customPresets = customPresets.filterNot { it.id == id }
        store.saveCustomPresets(customPresets)
        notifyImmediate()
    }

    fun toggleFavorite(worldId: Int): Boolean {
        val next = LinkedHashSet(favorites)
        val added = if (worldId in next) {
            next.remove(worldId)
            false
        } else {
            next.add(worldId)
            true
        }
        favorites = next
        store.saveFavorites(next)
        notifyImmediate()
        return added
    }

    fun saveNote(worldId: Int, text: String) {
        val next = LinkedHashMap(notes)
        val clean = text.trim()
        if (clean.isEmpty()) {
            next.remove(worldId)
        } else {
            next[worldId] = clean
        }
        notes = next
        store.saveNotes(next)
        notifyImmediate()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val prevConcurrency = settings.pingConcurrency
        settings = transform(settings)
        store.saveSettings(settings)
        if (settings.pingConcurrency != prevConcurrency) {
            cancelPinging()
            rebuildPingExecutor(settings.pingConcurrency)
        }
        notifyImmediate()
    }

    fun clearCacheAndPings() {
        cancelPinging()
        dnsCache.clear()
        pingsMap.clear()
        worlds = emptyList()
        lastFetchedAtMs = 0L
        isUsingCacheOnly = false
        store.clearCache()
        notifyImmediate()
    }

    fun resetAllData() {
        cancelPinging()
        dnsCache.clear()
        pingsMap.clear()
        store.clearAll()
        settings = AppSettings()
        filterState = WorldFilterState()
        favorites = emptySet()
        notes = emptyMap()
        customPresets = emptyList()
        worlds = emptyList()
        lastFetchedAtMs = 0L
        isUsingCacheOnly = false
        rebuildPingExecutor(settings.pingConcurrency)
        notifyImmediate()
    }

    fun shutdown() {
        cancelPinging()
        fetchExecutor.shutdownNow()
        pingExecutor.shutdownNow()
    }

    private fun rebuildPingExecutor(threads: Int) {
        val old = pingExecutor
        pingExecutor = Executors.newFixedThreadPool(threads.coerceIn(4, 24))
        old.shutdown()
    }

    private fun scheduleThrottledNotify() {
        if (notifyScheduled) return
        notifyScheduled = true
        mainHandler.postDelayed({
            notifyScheduled = false
            notifyImmediate()
        }, 120L)
    }

    private fun schedulePersistPings() {
        if (persistPingsScheduled) return
        persistPingsScheduled = true
        mainHandler.postDelayed({
            persistPingsScheduled = false
            val snapshot = HashMap(pingsMap)
            fetchExecutor.execute { store.saveCachedPings(snapshot) }
        }, 500L)
    }

    private fun notifyImmediate() {
        val copy = ArrayList(listeners)
        for (l in copy) {
            l.onStateChanged()
        }
    }

    companion object {
        private val SLR_ENDPOINTS = listOf(
            "https://oldschool.runescape.com/slr.ws?order=LPWM",
            "https://www.runescape.com/g=oldscape/slr.ws?order=LPWM"
        )
        private const val USER_AGENT = "OSRSWorlds-Android/1.0"
    }
}
