package com.spacetactics.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridGeometryTest {

    @Test
    fun `cellIndexAt mappe les appuis interieurs avec floor`() {
        assertEquals(Pair(0, 0), cellIndexAt(10f, 20f, 0f, 0f, 40f))
        assertEquals(Pair(1, 2), cellIndexAt(45f, 85f, 0f, 0f, 40f))
        assertEquals(Pair(1, 1), cellIndexAt(40f, 40f, 0f, 0f, 40f))
    }

    @Test
    fun `cellIndexAt renvoie des indices negatifs hors du bord haut ou gauche`() {
        assertEquals(Pair(-1, 0), cellIndexAt(-1f, 20f, 0f, 0f, 40f))
        assertEquals(Pair(0, -1), cellIndexAt(20f, -1f, 0f, 0f, 40f))
        assertEquals(Pair(-1, -1), cellIndexAt(-1f, -1f, 0f, 0f, 40f))
    }

    @Test
    fun `cellIndexAt refuse une taille de cellule non positive`() {
        assertNull(cellIndexAt(10f, 10f, 0f, 0f, 0f))
        assertNull(cellIndexAt(10f, 10f, 0f, 0f, -40f))
    }
}