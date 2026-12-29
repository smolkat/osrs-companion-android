package com.smolkat.osrscompanion.worlds.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class WorldCoreTest {

    private data class MockWorld(
        val id: Int,
        val flags: Int,
        val host: String,
        val activity: String,
        val loc: Int,
        val players: Int
    )

    private fun buildSlr(worlds: List<MockWorld>): ByteArray {
        val body = ByteArrayOutputStream()
        body.write((worlds.size ushr 8) and 0xFF)
        body.write(worlds.size and 0xFF)
        for (w in worlds) {
            body.write((w.id ushr 8) and 0xFF)
            body.write(w.id and 0xFF)
            body.write((w.flags ushr 24) and 0xFF)
            body.write((w.flags ushr 16) and 0xFF)
            body.write((w.flags ushr 8) and 0xFF)
            body.write(w.flags and 0xFF)
            body.write(w.host.toByteArray(StandardCharsets.UTF_8))
            body.write(0)
            body.write(w.activity.toByteArray(StandardCharsets.UTF_8))
            body.write(0)
            body.write(w.loc and 0xFF)
            val p = w.players.toShort().toInt()
            body.write((p ushr 8) and 0xFF)
            body.write(p and 0xFF)
        }
        val payload = body.toByteArray()
        val out = ByteArrayOutputStream(payload.size + 4)
        val len = payload.size
        out.write((len ushr 24) and 0xFF)
        out.write((len ushr 16) and 0xFF)
        out.write((len ushr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(payload)
        return out.toByteArray()
    }

    private fun sampleRows(): List<WorldRow> {
        val w301 = WorldEntry(301, 0, "oldschool1.runescape.com", "Trade - Free", 0, 820)
        val w330 = WorldEntry(330, 0x1, "oldschool30.runescape.com", "House Party, Gilded Altar", 0, 1450)
        val w360 = WorldEntry(360, 0x1, "oldschool60.runescape.com", "-", 10, 210)
        val w413 = WorldEntry(413, 0x80, "oldschool113.runescape.com", "500 skill total", 7, 30)
        val w525 = WorldEntry(525, 0x81, "oldschool225.runescape.com", "2200 skill total", 1, 180)
        val w548 = WorldEntry(548, 0x405, "oldschool248.runescape.com", "PvP World - High Risk", 7, 45)
        val w636 = WorldEntry(636, 0x801, "oldschool336.runescape.com", "Hardcore World - Wintertodt", 0, 109)
        return listOf(
            WorldRow(w301, PingStats(PingStatus.OK, 240, listOf(240)), isFavorite = false, note = ""),
            WorldRow(w330, PingStats(PingStatus.OK, 180, listOf(180, 190, 175)), isFavorite = true, note = "Gilded altar home"),
            WorldRow(w360, PingStats(PingStatus.OK, 48, listOf(50, 48)), isFavorite = false, note = "Best bossing"),
            WorldRow(w413, PingStats(PingStatus.UNKNOWN), isFavorite = false, note = ""),
            WorldRow(w525, PingStats(PingStatus.TIMEOUT), isFavorite = false, note = ""),
            WorldRow(w548, PingStats(PingStatus.OK, 120, listOf(120)), isFavorite = false, note = ""),
            WorldRow(w636, PingStats(PingStatus.OK, 165, listOf(165)), isFavorite = false, note = "")
        )
    }

    @Test
    fun parsesSlrBinaryIncludingNewRegionsAndFlags() {
        val bytes = buildSlr(
            listOf(
                MockWorld(468, 0x80, "oldschool168.runescape.com", "500 skill total", 0, 29),
                MockWorld(660, 0x1, "oldschool360.runescape.com", "-", 10, 142),
                MockWorld(698, 0x801, "oldschool398.runescape.com", "Hardcore World", 9, 88),
                MockWorld(692, 0x405, "oldschool392.runescape.com", "PvP World - High Risk", 8, -1),
                MockWorld(667, 0x1, "oldschool367.runescape.com", "-", 12, 17),
                MockWorld(999, 0x1, "oldschool999.runescape.com", "-", 99, 5)
            )
        )
        val worlds = SlrParser.parse(bytes)
        assertEquals(6, worlds.size)

        val w468 = worlds[0]
        assertEquals(468, w468.id)
        assertFalse(w468.isMembers)
        assertTrue(w468.isSkillTotal)
        assertEquals(500, w468.requiredSkillTotal)
        assertEquals(WorldRegion.US, w468.region)

        val w660 = worlds[1]
        assertEquals(WorldRegion.SG, w660.region)
        assertTrue(w660.isStandard)
        assertFalse(w660.hasNamedActivity)

        val w698 = worlds[2]
        assertEquals(WorldRegion.JP, w698.region)
        assertTrue(w698.isHardcore)
        assertFalse(w698.isStandard)

        val w692 = worlds[3]
        assertEquals(WorldRegion.BR, w692.region)
        assertTrue(w692.isPvp)
        assertTrue(w692.isHighRisk)
        assertFalse(w692.isOnline)
        assertEquals(0, w692.safePlayers)

        assertEquals(WorldRegion.ZA, worlds[4].region)
        assertEquals(WorldRegion.UNKNOWN, worlds[5].region)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedPayload() {
        SlrParser.parse(byteArrayOf(0, 0, 1))
    }

    @Test
    fun filtersByMembershipCategoryRegionPingAndNotes() {
        val rows = sampleRows()

        val sgMembers = WorldFilter.apply(
            rows,
            WorldFilterState(
                membership = MembershipFilter.MEMBERS,
                regions = setOf(WorldRegion.SG),
                pingFilter = PingFilter.UNDER_100
            ),
            userTotalLevel = 0,
            pinFavorites = false
        )
        assertEquals(listOf(360), sgMembers.map { it.world.id })

        val noteSearch = WorldFilter.apply(
            rows,
            WorldFilterState(query = "altar"),
            userTotalLevel = 0,
            pinFavorites = false
        )
        assertEquals(listOf(330), noteSearch.map { it.world.id })

        val pvpOnly = WorldFilter.apply(
            rows,
            WorldFilterState(category = WorldCategoryFilter.PVP),
            userTotalLevel = 0,
            pinFavorites = false
        )
        assertEquals(listOf(548), pvpOnly.map { it.world.id })

        val eligibleOnly = WorldFilter.apply(
            rows,
            WorldFilterState(category = WorldCategoryFilter.SKILL_TOTAL, hideIneligibleSkillTotal = true),
            userTotalLevel = 1500,
            pinFavorites = false
        )
        assertEquals(listOf(413), eligibleOnly.map { it.world.id })
    }

    @Test
    fun sortsWithUnpingedAlwaysLastAndPinnedFavoritesFirst() {
        val rows = sampleRows()

        val byPingAsc = WorldSorter.sort(rows, SortColumn.PING, SortDirection.ASC, pinFavorites = false)
        assertEquals(listOf(360, 548, 636, 330, 301, 413, 525), byPingAsc.map { it.world.id })

        val byPingDesc = WorldSorter.sort(rows, SortColumn.PING, SortDirection.DESC, pinFavorites = false)
        assertEquals(listOf(301, 330, 636, 548, 360, 413, 525), byPingDesc.map { it.world.id })

        val pinned = WorldSorter.sort(rows, SortColumn.PING, SortDirection.ASC, pinFavorites = true)
        assertEquals(330, pinned.first().world.id)
        assertEquals(360, pinned[1].world.id)
    }

    @Test
    fun computesPingStatsJitterAndRegionSummary() {
        var stats = PingStats()
        stats = stats.recordSuccess(50, 43594, 1000L)
        stats = stats.recordSuccess(60, 43594, 2000L)
        stats = stats.recordSuccess(40, 43594, 3000L)
        assertEquals(40, stats.minMs)
        assertEquals(60, stats.maxMs)
        assertEquals(50, stats.avgMs)
        assertEquals(15, stats.jitterMs)

        val summaries = WorldFilter.summarizeRegions(sampleRows())
        assertEquals(WorldRegion.SG, summaries.first().region)
        assertEquals(48, summaries.first().bestPingMs)

        val bestP2P = WorldFilter.pickBestWorld(sampleRows(), members = true, userTotalLevel = 1500)
        assertNotNull(bestP2P)
        assertEquals(360, bestP2P?.world?.id)

        val noPing = WorldFormat.pingQuality(PingStats())
        assertEquals(PingQuality.NONE, noPing)
        assertNull(PingStats().jitterMs)
    }
}
