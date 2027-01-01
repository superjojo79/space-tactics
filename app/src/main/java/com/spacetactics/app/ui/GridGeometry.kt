package com.spacetactics.app.ui

import kotlin.math.floor

/**
 * Convertit un point écran en indices de cellule, sans dépendance Android.
 * Les indices peuvent être négatifs : l'appelant vérifie ensuite les bornes de la carte.
 */
internal fun cellIndexAt(
    px: Float,
    py: Float,
    originX: Float,
    originY: Float,
    cell: Float
): Pair<Int, Int>? {
    if (cell <= 0f) return null
    val x = floor((px - originX) / cell).toInt()
    val y = floor((py - originY) / cell).toInt()
    return Pair(x, y)
}