package com.spacetactics.core

import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.isBoss
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitCatalogTest {

    @Test
    fun `isBoss couvre exactement les trois boss de faction`() {
        val expectedBosses = setOf(
            EnemyArchetype.COLOSSUS,
            EnemyArchetype.HUMAN_COMMANDER,
            EnemyArchetype.CINDER_COMMANDER
        )
        assertEquals(expectedBosses, EnemyArchetype.values().filter { it.isBoss }.toSet())
        assertTrue(EnemyArchetype.CINDER_COMMANDER.isBoss)
        assertTrue(EnemyArchetype.COLOSSUS.isBoss)
        assertTrue(EnemyArchetype.HUMAN_COMMANDER.isBoss)
        assertFalse(EnemyArchetype.LEGION_HEAVY.isBoss)
        assertFalse(EnemyArchetype.SPECTER.isBoss)
    }

    @Test
    fun `seigneur des cendres est un boss autonome de la legion`() {
        val boss = UnitCatalog.enemyUnit(
            EnemyArchetype.CINDER_COMMANDER,
            id = 7,
            difficulty = Difficulty.VETERAN
        )
        assertEquals("Seigneur des Cendres", boss.name)
        assertEquals(26, boss.hp)
        assertEquals(26, boss.maxHp)
        assertEquals(2, boss.armor)
        assertEquals(68, boss.aim)
        assertEquals(3, boss.mobility)
        assertEquals("Mortier de braise", boss.weapon.name)
        assertEquals(6, boss.weapon.minDamage)
        assertEquals(9, boss.weapon.maxDamage)
        assertEquals(9, boss.weapon.range)
        assertEquals(0, boss.weapon.aimBonus)
        assertEquals(10, boss.weapon.critChance)
        assertEquals(AbilityType.FRAG_GRENADE, boss.ability)
        assertEquals(1, boss.abilityCharges)
        assertTrue(boss.elite)
        assertFalse(boss.hidden)

        // Un boss ne peut pas être décliné en variante élite.
        val requestedElite = UnitCatalog.enemyUnit(
            EnemyArchetype.CINDER_COMMANDER,
            id = 8,
            difficulty = Difficulty.VETERAN,
            elite = true
        )
        assertEquals(boss.hp, requestedElite.hp)
        assertEquals(boss.name, requestedElite.name)
        assertEquals(boss.armor, requestedElite.armor)
        assertEquals(boss.aim, requestedElite.aim)
    }
}