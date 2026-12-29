package com.smolkat.osrscompanion.worlds.core

enum class WorldRegion(
    val code: String,
    val displayName: String,
    val shortName: String,
    val slrLocation: Int
) {
    US("US", "United States", "USA", 0),
    UK("UK", "United Kingdom", "UK", 1),
    DE("DE", "Germany", "Germany", 7),
    AU("AU", "Australia", "Australia", 3),
    BR("BR", "Brazil", "Brazil", 8),
    JP("JP", "Japan", "Japan", 9),
    SG("SG", "Singapore", "Singapore", 10),
    ZA("ZA", "South Africa", "S. Africa", 12),
    UNKNOWN("??", "Other Region", "Other", -1);

    companion object {
        val KNOWN_REGIONS: List<WorldRegion> = listOf(US, UK, DE, AU, BR, JP, SG, ZA)

        fun fromSlrLocation(location: Int): WorldRegion =
            entries.firstOrNull { it.slrLocation == location } ?: UNKNOWN

        fun fromCode(code: String): WorldRegion =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: UNKNOWN
    }
}

enum class WorldTypeFlag(
    val bitMask: Int,
    val label: String,
    val shortLabel: String
) {
    MEMBERS(0x00000001, "Members", "P2P"),
    PVP(0x00000004, "PvP", "PvP"),
    BOUNTY(0x00000020, "Bounty Hunter", "BH"),
    PVP_ARENA(0x00000040, "PvP Arena", "Arena"),
    SKILL_TOTAL(0x00000080, "Skill Total", "Total"),
    SPEEDRUNNING(0x00000100, "Speedrunning", "Speed"),
    HIGH_RISK(0x00000400, "High Risk", "Risk"),
    HARDCORE(0x00000800, "Hardcore", "HC"),
    LAST_MAN_STANDING(0x00004000, "LMS", "LMS"),
    BETA(0x00800000, "Beta", "Beta"),
    FRESH_START(0x08000000, "Fresh Start", "Fresh"),
    ACTIVITY(0x10000000, "Activity", "Act"),
    DEADMAN(0x20000000, "Deadman", "DMM"),
    SEASONAL(0x40000000, "Seasonal", "Leag");

    companion object {
        fun decode(flags: Int): Set<WorldTypeFlag> {
            val out = LinkedHashSet<WorldTypeFlag>()
            for (flag in entries) {
                if ((flags and flag.bitMask) != 0) {
                    out.add(flag)
                }
            }
            return out
        }
    }
}

data class WorldEntry(
    val id: Int,
    val flags: Int,
    val host: String,
    val activity: String,
    val locationCode: Int,
    val players: Int
) {
    val region: WorldRegion = WorldRegion.fromSlrLocation(locationCode)
    val types: Set<WorldTypeFlag> = WorldTypeFlag.decode(flags)
    val isMembers: Boolean = (flags and WorldTypeFlag.MEMBERS.bitMask) != 0
    val isPvp: Boolean = (flags and WorldTypeFlag.PVP.bitMask) != 0
    val isHighRisk: Boolean = (flags and WorldTypeFlag.HIGH_RISK.bitMask) != 0
    val isBounty: Boolean = (flags and WorldTypeFlag.BOUNTY.bitMask) != 0
    val isPvpArena: Boolean = (flags and WorldTypeFlag.PVP_ARENA.bitMask) != 0
    val isSkillTotal: Boolean = (flags and WorldTypeFlag.SKILL_TOTAL.bitMask) != 0
    val isSpeedrunning: Boolean = (flags and WorldTypeFlag.SPEEDRUNNING.bitMask) != 0
    val isHardcore: Boolean = (flags and WorldTypeFlag.HARDCORE.bitMask) != 0
    val isLms: Boolean = (flags and WorldTypeFlag.LAST_MAN_STANDING.bitMask) != 0
    val isFreshStart: Boolean = (flags and WorldTypeFlag.FRESH_START.bitMask) != 0
    val isDeadman: Boolean = (flags and WorldTypeFlag.DEADMAN.bitMask) != 0
    val isSeasonal: Boolean = (flags and WorldTypeFlag.SEASONAL.bitMask) != 0
    val isBeta: Boolean = (flags and WorldTypeFlag.BETA.bitMask) != 0
    val hasNamedActivity: Boolean = activity.isNotBlank() && activity != "-"
    val isOnline: Boolean = players >= 0
    val safePlayers: Int = if (players < 0) 0 else players
    val isFull: Boolean = players >= 2000

    /** True for normal main-game worlds (excluding PvP, DMM, Fresh Start, Speedrun, Hardcore, LMS, Arena, BH, Seasonal, Beta). */
    val isStandard: Boolean =
        !isPvp && !isDeadman && !isFreshStart && !isSpeedrunning &&
            !isHardcore && !isLms && !isPvpArena && !isBounty && !isSeasonal && !isBeta

    val requiredSkillTotal: Int? = if (isSkillTotal) {
        extractSkillTotal(activity)
    } else {
        null
    }

    val displayName: String = if (hasNamedActivity) activity else "Standard World"

    val searchableText: String = buildString {
        append(id)
        append(" w")
        append(id)
        append(' ')
        append(displayName.lowercase())
        append(' ')
        append(region.code.lowercase())
        append(' ')
        append(region.displayName.lowercase())
        append(' ')
        append(if (isMembers) "members p2p" else "free f2p")
        for (t in types) {
            append(' ')
            append(t.label.lowercase())
            append(' ')
            append(t.shortLabel.lowercase())
        }
    }

    companion object {
        private val SKILL_TOTAL_REGEX = Regex("""(\d{3,4})\s*skill\s*total""", RegexOption.IGNORE_CASE)

        fun extractSkillTotal(activity: String): Int? =
            SKILL_TOTAL_REGEX.find(activity)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }
}

enum class PingStatus {
    UNKNOWN,
    PINGING,
    OK,
    TIMEOUT
}

data class PingStats(
    val status: PingStatus = PingStatus.UNKNOWN,
    val lastMs: Int? = null,
    val samples: List<Int> = emptyList(),
    val updatedAtMs: Long = 0L,
    val portUsed: Int? = null
) {
    val minMs: Int? get() = samples.minOrNull()
    val maxMs: Int? get() = samples.maxOrNull()
    val avgMs: Int? get() = if (samples.isEmpty()) null else (samples.sum().toDouble() / samples.size).toInt()
    val jitterMs: Int?
        get() {
            if (samples.size < 2) return null
            var diffSum = 0
            for (i in 1 until samples.size) {
                diffSum += kotlin.math.abs(samples[i] - samples[i - 1])
            }
            return (diffSum.toDouble() / (samples.size - 1)).toInt()
        }

    fun recordSuccess(ms: Int, port: Int, nowMs: Long, maxHistory: Int = 12): PingStats {
        val clamped = ms.coerceAtLeast(1)
        val next = (samples + clamped).takeLast(maxHistory)
        return PingStats(
            status = PingStatus.OK,
            lastMs = clamped,
            samples = next,
            updatedAtMs = nowMs,
            portUsed = port
        )
    }

    fun recordTimeout(nowMs: Long): PingStats = copy(
        status = PingStatus.TIMEOUT,
        lastMs = null,
        updatedAtMs = nowMs
    )
}

data class WorldRow(
    val world: WorldEntry,
    val ping: PingStats,
    val isFavorite: Boolean,
    val note: String
)

enum class SortColumn(val headerLabel: String) {
    WORLD("W#"),
    ACTIVITY("WORLD / NAME"),
    REGION("REG"),
    PLAYERS("PLAYERS"),
    PING("PING");

    fun defaultDirection(): SortDirection = when (this) {
        WORLD, ACTIVITY, REGION, PING -> SortDirection.ASC
        PLAYERS -> SortDirection.DESC
    }
}

enum class SortDirection {
    ASC, DESC;

    fun flipped(): SortDirection = if (this == ASC) DESC else ASC
}

enum class MembershipFilter(val label: String) {
    ALL("All"),
    MEMBERS("Members"),
    FREE("Free")
}

enum class WorldCategoryFilter(val label: String) {
    ALL("All"),
    STANDARD("Standard"),
    SKILL_TOTAL("Skill Total"),
    PVP("PvP"),
    HIGH_RISK("High Risk"),
    HARDCORE("Hardcore"),
    MINIGAME("Activity"),
    BOUNTY("Bounty"),
    LMS("LMS"),
    DEADMAN("Deadman"),
    SPEEDRUN("Speedrun"),
    FRESH("Fresh Start")
}

enum class PopulationFilter(val label: String) {
    ANY("Any Pop"),
    LOW("Low (<300)"),
    MEDIUM("300–999"),
    BUSY("Busy (1k+)"),
    NOT_FULL("<1950"),
    ONLINE_ONLY("Online")
}

enum class PingFilter(val label: String, val maxMs: Int?) {
    ANY("Any Ping", null),
    UNDER_50("<50 ms", 50),
    UNDER_100("<100 ms", 100),
    UNDER_150("<150 ms", 150),
    UNDER_250("<250 ms", 250),
    PINGED_ONLY("Pinged", Int.MAX_VALUE)
}

data class WorldFilterState(
    val query: String = "",
    val membership: MembershipFilter = MembershipFilter.ALL,
    val category: WorldCategoryFilter = WorldCategoryFilter.ALL,
    val regions: Set<WorldRegion> = emptySet(),
    val population: PopulationFilter = PopulationFilter.ANY,
    val pingFilter: PingFilter = PingFilter.ANY,
    val favoritesOnly: Boolean = false,
    val namedOnly: Boolean = false,
    val maxSkillTotal: Int? = null,
    val hideIneligibleSkillTotal: Boolean = false,
    val sortColumn: SortColumn = SortColumn.WORLD,
    val sortDirection: SortDirection = SortDirection.ASC
) {
    fun activeBadgeCount(): Int {
        var c = 0
        if (membership != MembershipFilter.ALL) c++
        if (category != WorldCategoryFilter.ALL) c++
        if (regions.isNotEmpty()) c++
        if (population != PopulationFilter.ANY) c++
        if (pingFilter != PingFilter.ANY) c++
        if (favoritesOnly) c++
        if (namedOnly) c++
        if (maxSkillTotal != null) c++
        if (hideIneligibleSkillTotal) c++
        return c
    }

    fun resetFiltersOnly(): WorldFilterState = WorldFilterState(
        sortColumn = sortColumn,
        sortDirection = sortDirection
    )
}

data class FilterPreset(
    val id: String,
    val name: String,
    val description: String,
    val filter: WorldFilterState,
    val builtIn: Boolean = false
)

data class RegionSummary(
    val region: WorldRegion,
    val worldCount: Int,
    val membersCount: Int,
    val freeCount: Int,
    val totalPlayers: Int,
    val avgPlayers: Int,
    val pingedCount: Int,
    val bestPingMs: Int?,
    val avgPingMs: Int?,
    val bestWorldId: Int?,
    val quietestMembersWorldId: Int?,
    val quietestMembersPlayers: Int?
)
