package com.spacetactics.core.model

import kotlin.math.max

object UnitCatalog {
    const val XP_PER_KILL = 25
    const val XP_PER_VICTORY = 40
    const val RECRUIT_COST_CREDITS = 110
    const val RECRUIT_COST_ALLOYS = 15

    private data class ClassBase(
        val hp: Int, val armor: Int, val aim: Int, val mobility: Int,
        val weapon: Weapon, val ability: AbilityType
    )

    private data class EnemyBase(
        val name: String, val hp: Int, val armor: Int, val aim: Int, val mobility: Int,
        val weapon: Weapon, val ability: AbilityType? = null, val abilityCharges: Int = 0
    )

    private val classBases = mapOf(
        UnitClass.ASSAULT to ClassBase(
            15, 1, 68, 6,
            Weapon("Fusil à pompe CB-7", 4, 6, 6, 12, 15), AbilityType.FRAG_GRENADE
        ),
        UnitClass.MARKSMAN to ClassBase(
            12, 0, 74, 5,
            Weapon("Railgun M-22", 4, 7, 11, 5, 20), AbilityType.STEADY_AIM
        ),
        UnitClass.TECHNICIAN to ClassBase(
            12, 1, 67, 5,
            Weapon("Carabine à impulsion", 3, 5, 8, 4, 8), AbilityType.NANO_REPAIR
        ),
        UnitClass.SCOUT to ClassBase(
            11, 0, 70, 7,
            Weapon("Revolver à rails", 3, 5, 9, 6, 15), AbilityType.MARK_TARGET
        )
    )

    private val enemyBases = mapOf(
        EnemyArchetype.LARVA to EnemyBase(
            "Larve du Voile", 5, 0, 60, 7,
            Weapon("Griffes chitineuses", 2, 4, 1, 10, 5)
        ),
        EnemyArchetype.VOID_TROOPER to EnemyBase(
            "Soldat du Voile", 9, 0, 64, 5,
            Weapon("Cristal vecteur", 3, 5, 8, 0, 8)
        ),
        EnemyArchetype.SENTINEL to EnemyBase(
            "Sentinelle", 13, 1, 62, 4,
            Weapon("Canon à plasma", 4, 6, 9, 0, 5)
        ),
        EnemyArchetype.SPECTER to EnemyBase(
            "Spectre", 7, 0, 68, 8,
            Weapon("Lames spectrales", 4, 6, 1, 15, 20)
        ),
        EnemyArchetype.LEGION_MERC to EnemyBase(
            "Mercenaire cendré", 10, 1, 65, 5,
            Weapon("Fusil d'assaut L-9", 3, 6, 8, 0, 10)
        ),
        EnemyArchetype.LEGION_HEAVY to EnemyBase(
            "Briseur cendré", 15, 2, 60, 3,
            Weapon("Mitrailleuse lourde", 5, 7, 7, -5, 5)
        ),
        EnemyArchetype.LEGION_SNIPER to EnemyBase(
            "Œil cendré", 8, 0, 72, 4,
            Weapon("Railgun longue-portée", 5, 8, 13, 0, 25)
        ),
        EnemyArchetype.COLOSSUS to EnemyBase(
            "Colosse du Voile", 26, 2, 68, 3,
            Weapon("Faisceau de ruine", 6, 9, 9, 0, 10), AbilityType.FRAG_GRENADE, 1
        )
    )

    fun archetypeLabel(archetype: EnemyArchetype): String = enemyBases.getValue(archetype).name

    fun archetypeWeapon(archetype: EnemyArchetype): Weapon = enemyBases.getValue(archetype).weapon

    fun baseMobility(archetype: EnemyArchetype): Int = enemyBases.getValue(archetype).mobility

    fun xpForLevel(level: Int): Int {
        if (level <= 1) return 0
        var total = 0
        for (next in 2..level) total += 60 + (next - 2) * 40
        return total
    }

    fun levelForXp(xp: Int): Int {
        var level = 1
        while (level < 20 && xp >= xpForLevel(level + 1)) level++
        return level
    }

    fun romain(tier: Int): String = when (tier.coerceIn(1, 3)) {
        1 -> "I"; 2 -> "II"; else -> "III"
    }

    fun playerUnit(
        cls: UnitClass,
        id: Int,
        name: String,
        level: Int = 1,
        bonuses: SquadBonuses = SquadBonuses(),
        weaponTier: Int = 1,
        rosterId: Long? = null
    ): Unit {
        val base = classBases.getValue(cls)
        val tier = weaponTier.coerceIn(1, 3)
        val weapon = base.weapon.copy(
            name = "${base.weapon.name} Mk ${romain(tier)}",
            minDamage = base.weapon.minDamage + bonuses.rangedDamage,
            maxDamage = base.weapon.maxDamage + bonuses.rangedDamage
        )
        val hp = base.hp + (level - 1) * 2 + bonuses.maxHp
        val charges = if ((cls == UnitClass.ASSAULT || cls == UnitClass.TECHNICIAN) && level >= 4) 2 else 1
        return Unit(
            id = id,
            name = name,
            team = Team.PLAYER,
            cls = cls,
            x = 0, y = 0,
            maxHp = hp,
            hp = hp,
            armor = base.armor + bonuses.armor,
            aim = base.aim + (level - 1) * 3 + bonuses.aim,
            mobility = base.mobility + bonuses.mobility,
            weapon = weapon,
            ability = base.ability,
            abilityCharges = charges,
            abilityMaxCharges = charges,
            level = level,
            rosterId = rosterId,
            weaponTier = tier,
            shieldLeft = if (bonuses.firstHitShield > 0) 1 else 0
        )
    }

    fun enemyUnit(
        archetype: EnemyArchetype,
        id: Int,
        difficulty: Difficulty = Difficulty.VETERAN,
        elite: Boolean = false,
        hidden: Boolean = false
    ): Unit {
        val base = enemyBases.getValue(archetype)
        val eliteActive = elite && archetype != EnemyArchetype.COLOSSUS
        var hp = max(1, base.hp + difficulty.enemyHpBonus)
        if (eliteActive) hp = hp + max(2, hp / 4)
        val name = when {
            archetype == EnemyArchetype.COLOSSUS -> base.name
            eliteActive -> "Alpha ${base.name}"
            else -> base.name
        }
        return Unit(
            id = id,
            name = name,
            team = Team.ENEMY,
            archetype = archetype,
            x = 0, y = 0,
            maxHp = hp,
            hp = hp,
            armor = base.armor + if (eliteActive) 1 else 0,
            aim = base.aim + difficulty.enemyAimBonus + if (eliteActive) 6 else 0,
            mobility = base.mobility,
            weapon = base.weapon,
            ability = base.ability,
            abilityCharges = base.abilityCharges,
            abilityMaxCharges = base.abilityCharges,
            ap = 0,
            elite = eliteActive || archetype == EnemyArchetype.COLOSSUS,
            hidden = hidden,
            acted = true
        )
    }
}
