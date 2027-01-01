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
        ),
        UnitClass.VOID_RAVAGER to ClassBase(
            14, 0, 67, 7,
            Weapon("Crocs vecteurs", 4, 7, 4, 12, 18), AbilityType.FRAG_GRENADE
        ),
        UnitClass.VOID_SPITTER to ClassBase(
            11, 0, 75, 5,
            Weapon("Cracheur d'acide", 4, 7, 10, 5, 20), AbilityType.STEADY_AIM
        ),
        UnitClass.VOID_WEAVER to ClassBase(
            11, 1, 67, 5,
            Weapon("Fil bioluminescent", 3, 5, 8, 4, 8), AbilityType.NANO_REPAIR
        ),
        UnitClass.VOID_STALKER to ClassBase(
            10, 0, 70, 8,
            Weapon("Dards du Voile", 3, 5, 9, 6, 15), AbilityType.MARK_TARGET
        ),
        UnitClass.CINDER_BREACHER to ClassBase(
            16, 2, 65, 4,
            Weapon("Marteau thermique", 4, 7, 5, 10, 12), AbilityType.FRAG_GRENADE
        ),
        UnitClass.CINDER_SHARPSHOOTER to ClassBase(
            12, 0, 75, 5,
            Weapon("Fusil de précision cendré", 4, 7, 12, 4, 25), AbilityType.STEADY_AIM
        ),
        UnitClass.CINDER_SAPPER to ClassBase(
            12, 1, 66, 5,
            Weapon("Découpeur plasma", 3, 5, 7, 2, 5), AbilityType.NANO_REPAIR
        ),
        UnitClass.CINDER_RAIDER to ClassBase(
            11, 0, 70, 6,
            Weapon("Carabine de pillage", 3, 6, 8, 5, 15), AbilityType.MARK_TARGET
        )
    )

    private val doubleChargeClasses = setOf(
        UnitClass.ASSAULT, UnitClass.TECHNICIAN,
        UnitClass.VOID_RAVAGER, UnitClass.VOID_WEAVER,
        UnitClass.CINDER_BREACHER, UnitClass.CINDER_SAPPER
    )

    fun classesFor(faction: Faction): List<UnitClass> = when (faction) {
        Faction.HUMAN_ARCHIVE -> listOf(
            UnitClass.ASSAULT, UnitClass.MARKSMAN, UnitClass.TECHNICIAN, UnitClass.SCOUT
        )
        Faction.VOID_SWARM -> listOf(
            UnitClass.VOID_RAVAGER, UnitClass.VOID_SPITTER, UnitClass.VOID_WEAVER, UnitClass.VOID_STALKER
        )
        Faction.CINDER_LEGION -> listOf(
            UnitClass.CINDER_BREACHER, UnitClass.CINDER_SHARPSHOOTER, UnitClass.CINDER_SAPPER, UnitClass.CINDER_RAIDER
        )
    }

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
        ),
        EnemyArchetype.CINDER_COMMANDER to EnemyBase(
            "Seigneur des Cendres", 26, 2, 68, 3,
            Weapon("Mortier de braise", 6, 9, 9, 0, 10), AbilityType.FRAG_GRENADE, 1
        ),
        EnemyArchetype.HUMAN_TROOPER to EnemyBase(
            "Soldat de l'Arche", 10, 1, 65, 5,
            Weapon("Fusil d'assaut A-4", 3, 6, 8, 0, 10)
        ),
        EnemyArchetype.HUMAN_HEAVY to EnemyBase(
            "Bouclier de l'Arche", 15, 2, 60, 3,
            Weapon("Lance-flammes lourd", 5, 7, 6, -5, 5)
        ),
        EnemyArchetype.HUMAN_SNIPER to EnemyBase(
            "Œil de l'Arche", 8, 0, 72, 4,
            Weapon("Railgun de précision", 5, 8, 13, 0, 25)
        ),
        EnemyArchetype.HUMAN_SPEC_OPS to EnemyBase(
            "Ombre de l'Arche", 7, 0, 68, 8,
            Weapon("Lames furtives", 4, 6, 1, 15, 20)
        ),
        EnemyArchetype.HUMAN_COMMANDER to EnemyBase(
            "Goliath de l'Arche", 25, 2, 68, 3,
            Weapon("Canon à impulsion", 6, 9, 9, 0, 10), AbilityType.FRAG_GRENADE, 1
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
        val charges = if (cls in doubleChargeClasses && level >= 4) 2 else 1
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
            shieldLeft = bonuses.firstHitShield.coerceAtLeast(0)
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
        val boss = archetype.isBoss
        val eliteActive = elite && !boss
        var hp = max(1, base.hp + difficulty.enemyHpBonus)
        if (eliteActive) hp = hp + max(2, hp / 4)
        val name = when {
            boss -> base.name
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
            elite = eliteActive || boss,
            hidden = hidden,
            acted = true
        )
    }
}
