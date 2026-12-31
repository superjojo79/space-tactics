package com.spacetactics.core.campaign

import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Unit
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.UnitReport
import kotlin.math.roundToInt

/**
 * Moteur de campagne : gère l'état persistant (ressources, base, recherche, escouade)
 * et la progression sur les 8 missions réparties en 3 chapitres.
 */
class CampaignEngine(initial: CampaignState? = null) {
    var state: CampaignState = initial ?: buildCampaign(1L, Difficulty.VETERAN)
        private set

    // ---------------------------------------------------------------- Campagne

    fun newCampaign(seed: Long, difficulty: Difficulty): CampaignState {
        state = buildCampaign(seed, difficulty)
        return state
    }

    private fun buildCampaign(seed: Long, difficulty: Difficulty): CampaignState {
        val startResources = when (difficulty) {
            Difficulty.RECRUIT -> Resources(credits = 220, alloys = 90, xenon = 25, science = 8)
            Difficulty.VETERAN -> Resources(credits = 180, alloys = 70, xenon = 20, science = 6)
            Difficulty.NIGHTMARE -> Resources(credits = 150, alloys = 60, xenon = 15, science = 4)
        }
        val roster = listOf(
            RosterUnit(id = 1L, name = "Sgt. Kael Rook", cls = UnitClass.ASSAULT),
            RosterUnit(id = 2L, name = "Cap. Lyra Voss", cls = UnitClass.MARKSMAN),
            RosterUnit(id = 3L, name = "Dr. Imani Okafor", cls = UnitClass.TECHNICIAN),
            RosterUnit(id = 4L, name = "Ombre 7", cls = UnitClass.SCOUT)
        )
        return CampaignState(
            runSeed = seed,
            difficulty = difficulty,
            missionIndex = 0,
            resources = startResources,
            modules = ModuleLevels(),
            researched = emptySet(),
            roster = roster,
            nextRosterId = 5L,
            completed = false,
            failedAttempts = 0,
            lastReport = "Nouvelle campagne lancée en difficulté ${difficulty.label}. " +
                "Huit missions vous séparent de l'aube noire : équipez, recherchez et ménagez votre escouade."
        )
    }

    fun currentMission(): CampaignMissionDef? =
        if (state.completed) null else CampaignContent.missions.getOrNull(state.missionIndex)

    fun missionRequest(): MissionRequest? {
        if (state.completed) return null
        val def = currentMission() ?: return null
        val seed = MissionGenerator.seedFor(state.runSeed, state.missionIndex, state.failedAttempts)
        val intelDiscount = if (state.failedAttempts > 0) 1 else 0
        val enemyCount = (def.baseEnemyCount + state.difficulty.enemyCountModifier - intelDiscount)
            .coerceAtLeast(2)
        return MissionRequest(
            seed = seed,
            biome = def.biome,
            objective = def.objective,
            difficulty = state.difficulty,
            mapSize = def.mapSize,
            squadSize = minOf(4, state.roster.size),
            enemyCount = enemyCount,
            faction = def.faction,
            campaignMission = state.missionIndex
        )
    }

    // ----------------------------------------------------------------- Escouade

    fun buildSquad(): List<Unit> {
        val bonuses = doctrine()
        val tier = equipmentTier()
        val best = state.roster
            .sortedWith(
                compareByDescending<RosterUnit> { it.level }
                    .thenByDescending { it.xp }
                    .thenByDescending { it.kills }
                    .thenBy { it.id }
            )
            .take(4)
        return best.mapIndexed { index, rosterUnit ->
            UnitCatalog.playerUnit(
                cls = rosterUnit.cls,
                id = index + 1,
                name = rosterUnit.name,
                level = rosterUnit.level,
                bonuses = bonuses,
                weaponTier = tier,
                rosterId = rosterUnit.id
            )
        }
    }

    fun doctrine(): SquadBonuses {
        val techs = state.researched
        val workshopBonus = (state.modules.workshop.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL) - 1)
        val commandLevel = state.modules.command.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL)
        val rewardMultiplier = (1.0 + 0.10 * (commandLevel - 1)) *
            (if (ResearchCatalog.LOGISTICS in techs) 1.15 else 1.0)
        return SquadBonuses(
            rangedDamage = workshopBonus + if (ResearchCatalog.BALLISTICS in techs) 1 else 0,
            armor = workshopBonus +
                (if (ResearchCatalog.ALLOYS in techs) 1 else 0) +
                (if (ResearchCatalog.REACTIVE in techs) 1 else 0),
            aim = if (ResearchCatalog.OPTICS in techs) 8 else 0,
            mobility = if (ResearchCatalog.KINETICS in techs) 1 else 0,
            maxHp = if (ResearchCatalog.REACTIVE in techs) 3 else 0,
            grenadeRadiusBonus = if (ResearchCatalog.PLASMA in techs) 1 else 0,
            grenadeDamageBonus = if (ResearchCatalog.PLASMA in techs) 1 else 0,
            repairBonus = if (ResearchCatalog.NANO in techs) 3 else 0,
            markBonus = if (ResearchCatalog.DISTRIBUTED in techs) 8 else 0,
            overwatchBonus = if (ResearchCatalog.DISTRIBUTED in techs) 15 else 0,
            firstHitShield = if (ResearchCatalog.ADAPTIVE in techs) 2 else 0,
            rewardMultiplier = rewardMultiplier
        )
    }

    fun equipmentTier(): Int = state.modules.workshop.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL)

    fun maxRoster(): Int = 4 + (state.modules.barracks.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL) - 1) * 2

    // --------------------------------------------------------------------- Base

    fun upgradeCost(module: BaseModule): Resources? {
        val next = state.modules.level(module) + 1
        if (next > CampaignContent.MAX_MODULE_LEVEL) return null
        return when (module) {
            BaseModule.COMMAND -> if (next == 2) {
                Resources(credits = 140, alloys = 50, xenon = 15)
            } else {
                Resources(credits = 260, alloys = 100, xenon = 50)
            }
            BaseModule.BARRACKS -> if (next == 2) {
                Resources(credits = 110, alloys = 40, xenon = 10)
            } else {
                Resources(credits = 220, alloys = 90, xenon = 40)
            }
            BaseModule.WORKSHOP -> if (next == 2) {
                Resources(credits = 130, alloys = 60, xenon = 20)
            } else {
                Resources(credits = 250, alloys = 120, xenon = 55)
            }
            BaseModule.LABORATORY -> if (next == 2) {
                Resources(credits = 120, alloys = 35, xenon = 15)
            } else {
                Resources(credits = 240, alloys = 80, xenon = 45)
            }
        }
    }

    fun canUpgrade(module: BaseModule): Boolean {
        val current = state.modules.level(module)
        if (current >= CampaignContent.MAX_MODULE_LEVEL) return false
        val cost = upgradeCost(module) ?: return false
        val targetLevel = current + 1
        if (module != BaseModule.COMMAND && state.modules.command < targetLevel) return false
        return state.resources.canAfford(cost)
    }

    fun upgradeModule(module: BaseModule): CampaignActionResult {
        val current = state.modules.level(module)
        if (current >= CampaignContent.MAX_MODULE_LEVEL) {
            return CampaignActionResult(false, "${module.label} est déjà au niveau maximum.")
        }
        val cost = upgradeCost(module)
            ?: return CampaignActionResult(false, "${module.label} est déjà au niveau maximum.")
        val targetLevel = current + 1
        if (module != BaseModule.COMMAND && state.modules.command < targetLevel) {
            return CampaignActionResult(
                false,
                "Le QG doit d'abord atteindre le niveau $targetLevel pour améliorer ${module.label}."
            )
        }
        if (!state.resources.canAfford(cost)) {
            return CampaignActionResult(
                false,
                "Ressources insuffisantes pour améliorer ${module.label} au niveau $targetLevel " +
                    "(requis : ${formatResources(cost)})."
            )
        }
        val message = "${module.label} amélioré au niveau $targetLevel. ${module.effectLabel}."
        state = state.copy(
            resources = state.resources - cost,
            modules = state.modules.withLevel(module, targetLevel),
            lastReport = message
        )
        return CampaignActionResult(true, message)
    }

    // --------------------------------------------------------------- Recherche

    fun isResearchAvailable(id: String): Boolean {
        val def = ResearchCatalog.byId(id) ?: return false
        return def.prerequisites.all { it in state.researched }
    }

    fun canResearch(id: String): Boolean {
        val def = ResearchCatalog.byId(id) ?: return false
        if (id in state.researched) return false
        if (!isResearchAvailable(id)) return false
        return state.resources.canAfford(def.cost)
    }

    fun startResearch(id: String): CampaignActionResult {
        val def = ResearchCatalog.byId(id)
            ?: return CampaignActionResult(false, "Technologie inconnue : $id.")
        if (id in state.researched) {
            return CampaignActionResult(false, "La technologie « ${def.name} » est déjà acquise.")
        }
        if (!isResearchAvailable(id)) {
            val missing = def.prerequisites.filter { it !in state.researched }
                .map { ResearchCatalog.byId(it)?.name ?: it }
            return CampaignActionResult(
                false,
                "Prérequis manquants pour « ${def.name} » : ${missing.joinToString(", ")}."
            )
        }
        if (!state.resources.canAfford(def.cost)) {
            return CampaignActionResult(
                false,
                "Ressources insuffisantes pour « ${def.name} » (requis : ${formatResources(def.cost)})."
            )
        }
        val message = "Recherche terminée : ${def.name}. ${def.effectSummary}."
        state = state.copy(
            resources = state.resources - def.cost,
            researched = state.researched + id,
            lastReport = message
        )
        return CampaignActionResult(true, message)
    }

    // ------------------------------------------------------------- Recrutement

    private val recruitCost: Resources
        get() = Resources(
            credits = UnitCatalog.RECRUIT_COST_CREDITS,
            alloys = UnitCatalog.RECRUIT_COST_ALLOYS
        )

    fun canRecruit(cls: UnitClass): Boolean =
        state.roster.size < maxRoster() && state.resources.canAfford(recruitCost)

    fun recruit(cls: UnitClass): CampaignActionResult {
        if (state.roster.size >= maxRoster()) {
            return CampaignActionResult(
                false,
                "La caserne est pleine (${state.roster.size}/${maxRoster()}). Améliorez la caserne pour recruter."
            )
        }
        val cost = recruitCost
        if (!state.resources.canAfford(cost)) {
            return CampaignActionResult(
                false,
                "Ressources insuffisantes pour recruter un ${cls.label} " +
                    "(requis : ${cost.credits} crédits, ${cost.alloys} alliages)."
            )
        }
        val id = state.nextRosterId
        val name = uniqueRecruitName(cls, id)
        val unit = RosterUnit(id = id, name = name, cls = cls, level = 1, xp = 0, kills = 0)
        val message = "Recrue engagée : ${unit.name} (${cls.label}), niveau 1."
        state = state.copy(
            resources = state.resources - cost,
            roster = state.roster + unit,
            nextRosterId = id + 1,
            lastReport = message
        )
        return CampaignActionResult(true, message)
    }

    private fun uniqueRecruitName(cls: UnitClass, id: Long): String {
        val pool = recruitNames.getValue(cls)
        val baseIndex = Math.floorMod((id - 5L).toInt() + cls.ordinal * 3, pool.size)
        val base = pool[baseIndex]
        if (state.roster.none { it.name == base }) return base
        var suffix = 2
        while (state.roster.any { it.name == "$base $suffix" }) suffix++
        return "$base $suffix"
    }

    // ------------------------------------------------------------- Récompenses

    fun missionRewardPreview(): Resources {
        val def = currentMission() ?: return Resources()
        val rewardMult = doctrine().rewardMultiplier * state.difficulty.rewardMultiplier
        val labLevel = state.modules.laboratory.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL)
        val scienceMult = 1.0 + 0.25 * (labLevel - 1)
        val base = def.reward
        return Resources(
            credits = (base.credits * rewardMult).roundToInt(),
            alloys = (base.alloys * rewardMult).roundToInt(),
            xenon = (base.xenon * rewardMult).roundToInt(),
            science = (base.science * rewardMult * scienceMult).roundToInt()
        )
    }

    // ------------------------------------------------------- Fin de mission

    fun completeMission(reports: List<UnitReport>): CampaignActionResult {
        if (state.completed) {
            return CampaignActionResult(false, "La campagne est déjà terminée.")
        }
        val def = currentMission()
            ?: return CampaignActionResult(false, "Aucune mission en cours.")
        val reward = missionRewardPreview()
        val reportsByRoster = reports
            .filter { it.rosterId != null }
            .associateBy { it.rosterId!! }

        val losses = mutableListOf<String>()
        val promotions = mutableListOf<String>()
        val updatedRoster = mutableListOf<RosterUnit>()
        for (unit in state.roster) {
            val report = reportsByRoster[unit.id]
            if (report == null) {
                // Unité non déployée : elle reste au repos au QG.
                updatedRoster += unit
                continue
            }
            if (!report.survived) {
                losses += "${unit.name} (${unit.cls.label})"
                continue
            }
            val newXp = unit.xp + report.kills * UnitCatalog.XP_PER_KILL + UnitCatalog.XP_PER_VICTORY
            val newKills = unit.kills + report.kills
            val newLevel = UnitCatalog.levelForXp(newXp)
            if (newLevel > unit.level) {
                promotions += "${unit.name} → niveau $newLevel"
            }
            updatedRoster += unit.copy(level = newLevel, xp = newXp, kills = newKills)
        }

        val nextIndex = state.missionIndex + 1
        val campaignCompleted = nextIndex >= CampaignContent.MISSION_COUNT
        val report = buildString {
            append("Mission « ${def.title} » accomplie. ")
            append("Récompenses : ${formatResources(reward)}. ")
            if (losses.isEmpty()) {
                append("Aucune perte. ")
            } else {
                append("Pertes : ${losses.joinToString(", ")}. ")
            }
            if (promotions.isNotEmpty()) {
                append("Promotions : ${promotions.joinToString(", ")}. ")
            }
            if (campaignCompleted) {
                append("Campagne terminée : l'aube noire est repoussée et le système est sauvé.")
            } else {
                val next = CampaignContent.missions.getOrNull(nextIndex)
                append("Prochaine mission : ${next?.title ?: "à venir"}.")
            }
        }.trim()

        state = state.copy(
            resources = state.resources + reward,
            roster = updatedRoster,
            missionIndex = nextIndex,
            failedAttempts = 0,
            completed = campaignCompleted,
            lastReport = report
        )
        return CampaignActionResult(true, report)
    }

    fun failMission(): CampaignActionResult {
        if (state.completed) {
            return CampaignActionResult(false, "La campagne est déjà terminée.")
        }
        val def = currentMission()
            ?: return CampaignActionResult(false, "Aucune mission en cours.")
        val attempts = state.failedAttempts + 1
        val message = "Mission « ${def.title} » échouée. L'escouade est extraite avec ses blessés et aucune perte " +
            "n'est définitive. Les renseignements collectés affaiblissent l'ennemi : un adversaire de moins " +
            "et un nouveau déploiement au prochain assaut (tentative $attempts)."
        state = state.copy(
            failedAttempts = attempts,
            lastReport = message
        )
        return CampaignActionResult(true, message)
    }

    // ------------------------------------------------------------------- Utils

    private fun formatResources(res: Resources): String {
        val parts = mutableListOf<String>()
        if (res.credits > 0) parts += "${res.credits} crédits"
        if (res.alloys > 0) parts += "${res.alloys} alliages"
        if (res.xenon > 0) parts += "${res.xenon} xénon"
        if (res.science > 0) parts += "${res.science} science"
        return if (parts.isEmpty()) "aucune" else parts.joinToString(", ")
    }

    companion object {
        private val recruitNames: Map<UnitClass, List<String>> = mapOf(
            UnitClass.ASSAULT to listOf(
                "Sgt. Dax Mercer", "Cpl. Rhea Kovac", "Sgt. Bastien Lorca", "Cpl. Nia Tanaka",
                "Sgt. Idris Vale", "Cpl. Mila Draven", "Sgt. Owen Kessler", "Cpl. Yuki Sato",
                "Sgt. Tomas Reyes", "Cpl. Alba Nowak"
            ),
            UnitClass.MARKSMAN to listOf(
                "Cap. Selene Arden", "Sgt. Jorah Kane", "Cap. Elio Marceau", "Sgt. Wren Castor",
                "Cap. Nadia Volkova", "Sgt. Malik Osei", "Cap. Tessa Lindqvist", "Sgt. Hugo Baran",
                "Cap. Ines Salvatierra", "Sgt. Rowan Pierce"
            ),
            UnitClass.TECHNICIAN to listOf(
                "Dr. Elara Minh", "Ing. Sacha Petrov", "Dr. Nabil Haddad", "Ing. Freya Lind",
                "Dr. Camille Roux", "Ing. Kenji Arai", "Dr. Zoya Karim", "Ing. Marcus Bell",
                "Dr. Leila Nasser", "Ing. Otis Grant"
            ),
            UnitClass.SCOUT to listOf(
                "Ombre 12", "Corvus", "Mante 4", "Silas Vane", "Nyctal",
                "Iris Sombre", "Faucon 9", "Rook", "Vesper", "Lynx 3"
            )
        )
    }
}
