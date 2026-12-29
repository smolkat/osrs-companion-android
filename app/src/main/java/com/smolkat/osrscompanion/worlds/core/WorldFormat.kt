package com.smolkat.osrscompanion.worlds.core

import java.text.NumberFormat
import java.util.Locale

enum class PingQuality {
    NONE,
    GOOD,
    FAIR,
    HIGH,
    POOR,
    TIMEOUT
}

object WorldFormat {

    fun formatNumber(value: Int): String =
        NumberFormat.getIntegerInstance(Locale.US).format(value)

    fun formatPlayersCompact(players: Int): String =
        if (players < 0) "—" else players.toString()

    fun formatPing(ping: PingStats): String = when (ping.status) {
        PingStatus.OK -> ping.lastMs?.let { "${it} ms" } ?: "—"
        PingStatus.PINGING -> "…"
        PingStatus.TIMEOUT -> "T/O"
        PingStatus.UNKNOWN -> "—"
    }

    fun formatPingShort(ping: PingStats): String = when (ping.status) {
        PingStatus.OK -> ping.lastMs?.toString() ?: "—"
        PingStatus.PINGING -> "…"
        PingStatus.TIMEOUT -> "T/O"
        PingStatus.UNKNOWN -> "—"
    }

    fun pingQuality(
        ping: PingStats,
        goodMaxMs: Int = 60,
        fairMaxMs: Int = 130,
        highMaxMs: Int = 220
    ): PingQuality = when (ping.status) {
        PingStatus.TIMEOUT -> PingQuality.TIMEOUT
        PingStatus.OK -> {
            val ms = ping.lastMs ?: return PingQuality.NONE
            when {
                ms < goodMaxMs -> PingQuality.GOOD
                ms < fairMaxMs -> PingQuality.FAIR
                ms < highMaxMs -> PingQuality.HIGH
                else -> PingQuality.POOR
            }
        }
        PingStatus.PINGING, PingStatus.UNKNOWN -> PingQuality.NONE
    }

    fun formatRelativeTime(timestampMs: Long, nowMs: Long): String {
        if (timestampMs <= 0L) return "Never"
        val diffSec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
        return when {
            diffSec < 5L -> "just now"
            diffSec < 60L -> "${diffSec}s ago"
            diffSec < 3600L -> "${diffSec / 60L}m ago"
            diffSec < 86400L -> "${diffSec / 3600L}h ago"
            else -> "${diffSec / 86400L}d ago"
        }
    }

    fun buildShareSummary(row: WorldRow): String = buildString {
        val w = row.world
        append("OSRS W").append(w.id)
        append(" · ").append(w.displayName)
        append(" (").append(w.region.displayName)
        append(", ").append(if (w.isMembers) "Members" else "Free")
        append(")\nPlayers: ").append(formatPlayersCompact(w.players))
        append(" | Ping: ").append(formatPing(row.ping))
        if (row.note.isNotBlank()) {
            append("\nNote: ").append(row.note)
        }
    }

    fun formatCategoryBadge(world: WorldEntry): String = when {
        world.isDeadman -> "DMM"
        world.isSeasonal -> "LEAGUE"
        world.isBeta -> "BETA"
        world.isSpeedrunning -> "SPEED"
        world.isHardcore -> "HC"
        world.isFreshStart -> "FRESH"
        world.isPvpArena -> "ARENA"
        world.isBounty -> "BH"
        world.isLms -> "LMS"
        world.isPvp && world.isHighRisk -> "PVP·HR"
        world.isPvp -> "PVP"
        world.isHighRisk -> "HIGH RISK"
        world.isSkillTotal -> world.requiredSkillTotal?.let { "$it+" } ?: "TOTAL"
        else -> ""
    }
}
