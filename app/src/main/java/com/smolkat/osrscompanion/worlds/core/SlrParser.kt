package com.smolkat.osrscompanion.worlds.core

import java.nio.charset.StandardCharsets

/**
 * Parses Jagex's official binary Old School RuneScape world list (`slr.ws`).
 *
 * Binary layout (big-endian):
 * - int32: payload length in bytes (excluding these 4 header bytes)
 * - uint16: number of worlds
 * - Repeat `count` times:
 *   - uint16: world id
 *   - int32: bitmask flags
 *   - cstring: host (e.g. `oldschool1.runescape.com\0`)
 *   - cstring: activity/name (e.g. `Trade - Members\0` or `-\0`)
 *   - uint8: location code
 *   - int16: player count (-1 if offline/unavailable)
 */
object SlrParser {

    fun parse(bytes: ByteArray): List<WorldEntry> {
        if (bytes.size < 6) {
            throw IllegalArgumentException("SLR payload too short (${bytes.size} bytes)")
        }

        val declaredLength = readInt(bytes, 0)
        if (declaredLength < 2) {
            throw IllegalArgumentException("Invalid SLR payload length: $declaredLength")
        }
        val endLimit = minOf(bytes.size, declaredLength + 4)
        if (endLimit < 6) {
            throw IllegalArgumentException("Truncated SLR payload")
        }

        val count = readUnsignedShort(bytes, 4)
        if (count > 2000) {
            throw IllegalArgumentException("Unreasonable world count: $count")
        }

        val out = ArrayList<WorldEntry>(count)
        var offset = 6

        for (i in 0 until count) {
            if (offset + 6 > endLimit) break
            val id = readUnsignedShort(bytes, offset)
            offset += 2
            val flags = readInt(bytes, offset)
            offset += 4

            val hostEnd = findNull(bytes, offset, endLimit)
            if (hostEnd < 0) break
            val host = String(bytes, offset, hostEnd - offset, StandardCharsets.UTF_8).trim()
            offset = hostEnd + 1

            val actEnd = findNull(bytes, offset, endLimit)
            if (actEnd < 0) break
            val activity = String(bytes, offset, actEnd - offset, StandardCharsets.UTF_8).trim()
            offset = actEnd + 1

            if (offset + 3 > endLimit) break
            val location = bytes[offset].toInt() and 0xFF
            offset += 1
            val players = readShort(bytes, offset)
            offset += 2

            if (id in 1..9999 && host.isNotEmpty()) {
                out.add(
                    WorldEntry(
                        id = id,
                        flags = flags,
                        host = host,
                        activity = if (activity.isEmpty()) "-" else activity,
                        locationCode = location,
                        players = players
                    )
                )
            }
        }

        if (out.isEmpty()) {
            throw IllegalArgumentException("No valid worlds parsed from SLR payload")
        }

        return out
    }

    private fun findNull(data: ByteArray, start: Int, limit: Int): Int {
        for (i in start until limit) {
            if (data[i].toInt() == 0) return i
        }
        return -1
    }

    private fun readUnsignedShort(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or
            (data[offset + 1].toInt() and 0xFF)

    private fun readShort(data: ByteArray, offset: Int): Int =
        readUnsignedShort(data, offset).toShort().toInt()

    private fun readInt(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
}
