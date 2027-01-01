package com.spacetactics.app.ui.map

import com.spacetactics.app.ui.Palette

internal fun appendText(buffer: CharArray, offset: Int, text: String): Int {
    var p = offset
    for (i in 0 until text.length) buffer[p++] = text[i]
    return p
}

internal fun appendInt(buffer: CharArray, offset: Int, value: Int): Int {
    var p = offset
    if (value < 0) {
        buffer[p++] = '-'
        return appendInt(buffer, p, -value)
    }
    if (value >= 10) p = appendInt(buffer, p, value / 10)
    buffer[p++] = (48 + value % 10).toChar()
    return p
}

/** Palette immuable d'un biome, partagÃ©e par les renderers. */
internal data class BiomePalette(
    val floorA: Int, val floorB: Int, val grid: Int, val void: Int,
    val wallSide: Int, val wallTop: Int, val cover: Int, val coverTop: Int,
    val accent: Int
)
