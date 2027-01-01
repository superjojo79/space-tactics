package com.spacetactics.core.campaign

import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Unit
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.UnitReport
import kotlin.math.roundToInt

/**
 * Moteur de campagne : gère l'état persistant (ressources, base, recherche, escouade)
 * et la progression sur les 8 missions réparties en 3 chapitres, pour la faction jouée.
 */
class CampaignEngine(initial: CampaignState? = null) {
    var state: CampaignState = initial ?: buildCampaign(1L, Difficulty.VETERAN, Faction.HUMAN_ARCHIVE)
        private set

    // ---------------------------------------------------------------- Campagne

    fun newCampaign(seed: Long, difficulty: Difficulty): CampaignState =
        newCampaign(seed, difficulty, Faction.HUMAN_ARCHIVE)

    fun newCampaign(seed: Long, difficulty: Difficulty, faction: Faction): CampaignState {
        state = buildCampaign(seed, difficulty, faction)
        return state
    }

    private fun buildCampaign(seed: Long, difficulty: Difficulty, faction: Faction): CampaignState {
        val startResources = startingResources(faction, difficulty)
        val roster = when (faction) {
            Faction.HUMAN_ARCHIVE -> listOf(
                RosterUnit(id = 1L, name = "Sgt. Kael Rook", cls = UnitClass.ASSAULT),
                RosterUnit(id = 2L, name = "Cap. Lyra Voss", cls = UnitClass.MARKSMAN),
                RosterUnit(id = 3L, name = "Dr. Imani Okafor", cls = UnitClass.TECHNICIAN),
                RosterUnit(id = 4L, name = "Ombre 7", cls = UnitClass.SCOUT)
            )
            Faction.VOID_SWARM -> listOf(
                RosterUnit(id = 1L, name = "Xyl'Vora", cls = UnitClass.VOID_RAVAGER),
                RosterUnit(id = 2L, name = "Sseth", cls = UnitClass.VOID_SPITTER),
                RosterUnit(id = 3L, name = "Naya", cls = UnitClass.VOID_WEAVER),
                RosterUnit(id = 4L, name = "Nyx", cls = UnitClass.VOID_STALKER)
            )
            Faction.CINDER_LEGION -> listOf(
                RosterUnit(id = 1L, name = "Cap. Drakos Venn", cls = UnitClass.CINDER_BREACHER),
                RosterUnit(id = 2L, name = "Sgt. Mara Solis", cls = UnitClass.CINDER_SHARPSHOOTER),
                RosterUnit(id = 3L, name = "Ing. Lazlo Krane", cls = UnitClass.CINDER_SAPPER),
                RosterUnit(id = 4L, name = "Vipère", cls = UnitClass.CINDER_RAIDER)
            )
        }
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
            lastReport = openingReport(faction, difficulty),
            faction = faction
        )
    }

    private fun openingReport(faction: Faction, difficulty: Difficulty): String = when (faction) {
        Faction.HUMAN_ARCHIVE ->
            "Nouvelle campagne lancée en difficulté ${difficulty.label}. " +
                "Huit missions vous séparent de l'aube noire : équipez, recherchez et ménagez votre escouade."
        Faction.VOID_SWARM ->
            "Nouvelle campagne de l'Essaim du Voile lancée en difficulté ${difficulty.label}. " +
                "Huit missions vous séparent de l'ère du silence : dévorez, mutez et étendez la Ruche."
        Faction.CINDER_LEGION ->
            "Nouveau contrat de la Légion Cendrée signé en difficulté ${difficulty.label}. " +
                "Huit missions vous séparent du dernier paiement : encaissez, équipez et brûlez ce qui résiste."
    }

    fun currentMission(): CampaignMissionDef? =
        if (state.completed) null else CampaignContent.missionsFor(state.faction).getOrNull(state.missionIndex)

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

    /**
     * Trie par défaut des opérateurs : niveau, XP, éliminations décroissants puis id croissant.
     * Sert aussi bien à la sélection automatique qu'à la complétion d'une sélection partielle.
     */
    private val defaultSquadOrder: Comparator<RosterUnit> =
        compareByDescending<RosterUnit> { it.level }
            .thenByDescending { it.xp }
            .thenByDescending { it.kills }
            .thenBy { it.id }

    /**
     * Sélection explicite nettoyée de [state] : identifiants présents dans le roster, sans
     * doublon, dans l'ordre de sélection et bornés à [MAX_SQUAD_SIZE]. Retourne une liste vide
     * si aucun identifiant valide ne subsiste (sélection automatique).
     */
    fun validSelectedSquad(state: CampaignState = this.state): List<Long> {
        val rosterIds = state.roster.map { it.id }.toSet()
        return state.selectedSquad
            .filter { it in rosterIds }
            .distinct()
            .take(MAX_SQUAD_SIZE)
    }

    /**
     * Bascule [rosterId] dans la sélection explicite de [state] et retourne le nouvel état,
     * ou null si l'identifiant est étranger au roster ou si le plafond de 4 est déjà atteint.
     * Fonction pure : [state] n'est jamais muté.
     */
    fun toggleSquadSelection(state: CampaignState, rosterId: Long): CampaignState? {
        if (state.roster.none { it.id == rosterId }) return null
        val current = validSelectedSquad(state)
        val next = when {
            rosterId in current -> current - rosterId
            current.size >= MAX_SQUAD_SIZE -> return null
            else -> current + rosterId
        }
        return state.copy(selectedSquad = next)
    }

    /**
     * Bascule la sélection de [rosterId] dans la campagne courante. Refuse un identifiant
     * inconnu ou un cinquième opérateur sans modifier l'état.
     */
    fun toggleSquadSelection(rosterId: Long): CampaignActionResult {
        val member = state.roster.firstOrNull { it.id == rosterId }
            ?: return CampaignActionResult(false, "Opérateur introuvable dans le roster.")
        val current = validSelectedSquad()
        if (rosterId in current) {
            state = state.copy(selectedSquad = current - rosterId)
            return CampaignActionResult(
                true,
                "${member.name} retiré de la sélection (${state.selectedSquad.size}/$MAX_SQUAD_SIZE)."
            )
        }
        if (current.size >= MAX_SQUAD_SIZE) {
            return CampaignActionResult(
                false,
                "Quatre opérateurs maximum : désélectionnez-en un avant d'en choisir un autre."
            )
        }
        state = state.copy(selectedSquad = current + rosterId)
        return CampaignActionResult(
            true,
            "${member.name} sélectionné pour la mission (${state.selectedSquad.size}/$MAX_SQUAD_SIZE)."
        )
    }

    /** Revient à la sélection automatique : les 4 meilleurs opérateurs selon le tri par défaut. */
    fun clearSquadSelection(): CampaignActionResult {
        if (state.selectedSquad.isEmpty()) {
            return CampaignActionResult(true, "Sélection automatique déjà active.")
        }
        state = state.copy(selectedSquad = emptyList())
        return CampaignActionResult(true, "Sélection automatique : les 4 meilleurs opérateurs sont déployés.")
    }

    /**
     * Construit l'escouade déployée : si une sélection explicite valide existe, les opérateurs
     * sélectionnés partent dans l'ordre de sélection, complétés par les meilleurs opérateurs
     * restants jusqu'à 4. Sinon (sélection vide ou entièrement invalide), les 4 meilleurs
     * opérateurs selon le tri par défaut sont déployés. L'identifiant de combat reste
     * attribué par ordre de déploiement (1..n) et [RosterUnit.id] est conservé dans rosterId.
     */
    fun buildSquad(): List<Unit> {
        val bonuses = doctrine()
        val tier = equipmentTier()
        val selected = validSelectedSquad()
        val defaultOrdered = state.roster.sortedWith(defaultSquadOrder)
        val ordered: List<RosterUnit> = if (selected.isEmpty()) {
            defaultOrdered.take(MAX_SQUAD_SIZE)
        } else {
            val byId = state.roster.associateBy { it.id }
            val picked = selected.mapNotNull { byId[it] }
            val pickedIds = picked.map { it.id }.toSet()
            picked + defaultOrdered
                .filter { it.id !in pickedIds }
                .take(MAX_SQUAD_SIZE - picked.size)
        }
        return ordered.mapIndexed { index, rosterUnit ->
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
        val workshopBonus = (state.modules.workshop.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL) - 1)
        val commandLevel = state.modules.command.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL)
        var bonuses = SquadBonuses(rangedDamage = workshopBonus, armor = workshopBonus)
        var researchRewardMultiplier = 1.0
        for (id in state.researched) {
            val def = ResearchCatalog.byId(id) ?: continue
            if (def.faction != state.faction) continue
            val b = def.bonuses
            bonuses = SquadBonuses(
                rangedDamage = bonuses.rangedDamage + b.rangedDamage,
                armor = bonuses.armor + b.armor,
                aim = bonuses.aim + b.aim,
                mobility = bonuses.mobility + b.mobility,
                maxHp = bonuses.maxHp + b.maxHp,
                grenadeRadiusBonus = bonuses.grenadeRadiusBonus + b.grenadeRadiusBonus,
                grenadeDamageBonus = bonuses.grenadeDamageBonus + b.grenadeDamageBonus,
                repairBonus = bonuses.repairBonus + b.repairBonus,
                markBonus = bonuses.markBonus + b.markBonus,
                overwatchBonus = bonuses.overwatchBonus + b.overwatchBonus,
                firstHitShield = bonuses.firstHitShield + b.firstHitShield,
                rewardMultiplier = bonuses.rewardMultiplier
            )
            researchRewardMultiplier *= b.rewardMultiplier
        }
        return bonuses.copy(
            rewardMultiplier = (1.0 + 0.10 * (commandLevel - 1)) * researchRewardMultiplier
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
        if (def.faction != state.faction) return false
        return def.prerequisites.all { it in state.researched }
    }

    fun canResearch(id: String): Boolean {
        val def = ResearchCatalog.byId(id) ?: return false
        if (def.faction != state.faction) return false
        if (id in state.researched) return false
        if (!isResearchAvailable(id)) return false
        return state.resources.canAfford(def.cost)
    }

    fun startResearch(id: String): CampaignActionResult {
        val def = ResearchCatalog.byId(id)
            ?: return CampaignActionResult(false, "Technologie inconnue : $id.")
        if (def.faction != state.faction) {
            return CampaignActionResult(
                false,
                "La technologie « ${def.name} » relève de ${def.faction.label}, pas de ${state.faction.label}."
            )
        }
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
        cls in UnitCatalog.classesFor(state.faction) &&
            state.roster.size < maxRoster() && state.resources.canAfford(recruitCost)

    fun recruit(cls: UnitClass): CampaignActionResult {
        if (cls !in UnitCatalog.classesFor(state.faction)) {
            return CampaignActionResult(
                false,
                "La classe ${cls.label} n'appartient pas à ${state.faction.label}."
            )
        }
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
        val missions = CampaignContent.missionsFor(state.faction)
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
                append("Campagne terminée : ${CampaignContent.endingReportSummary(state.faction)}.")
            } else {
                val next = missions.getOrNull(nextIndex)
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
        /** Nombre maximal d'opérateurs déployés (et donc d'entrées dans selectedSquad). */
        const val MAX_SQUAD_SIZE = 4

        fun startingResources(faction: Faction, difficulty: Difficulty): Resources = when (faction) {
            Faction.HUMAN_ARCHIVE -> when (difficulty) {
                Difficulty.RECRUIT -> Resources(credits = 220, alloys = 90, xenon = 25, science = 8)
                Difficulty.VETERAN -> Resources(credits = 180, alloys = 70, xenon = 20, science = 6)
                Difficulty.NIGHTMARE -> Resources(credits = 150, alloys = 60, xenon = 15, science = 4)
            }
            Faction.VOID_SWARM -> when (difficulty) {
                Difficulty.RECRUIT -> Resources(credits = 200, alloys = 70, xenon = 35, science = 10)
                Difficulty.VETERAN -> Resources(credits = 160, alloys = 55, xenon = 30, science = 8)
                Difficulty.NIGHTMARE -> Resources(credits = 130, alloys = 45, xenon = 25, science = 6)
            }
            Faction.CINDER_LEGION -> when (difficulty) {
                Difficulty.RECRUIT -> Resources(credits = 230, alloys = 100, xenon = 15, science = 5)
                Difficulty.VETERAN -> Resources(credits = 190, alloys = 80, xenon = 12, science = 4)
                Difficulty.NIGHTMARE -> Resources(credits = 160, alloys = 70, xenon = 10, science = 3)
            }
        }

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
            ),
            UnitClass.VOID_RAVAGER to listOf(
                "Karr'Vex", "Morg", "Zel'Thu", "Rhak", "Vexa",
                "Tor'Kul", "Kriv", "Sha'Rak", "Ulg", "Ner'Zhul"
            ),
            UnitClass.VOID_SPITTER to listOf(
                "Ssil", "Kra'To", "Vorum", "Ix", "Thass",
                "Gor'Vil", "Yssa", "Drak'No", "Sul", "Khepri"
            ),
            UnitClass.VOID_WEAVER to listOf(
                "Tiss'Laa", "Orun", "Mira'Se", "Vel", "Kaa'Rin",
                "Syra", "Thal", "Ilyx", "Noth", "Ael'Vora"
            ),
            UnitClass.VOID_STALKER to listOf(
                "Rhaz", "Vosk", "Iltha", "Sarn", "Zuul",
                "Kaela", "Osh", "Vryn", "Mörk", "Sith'Ra"
            ),
            UnitClass.CINDER_BREACHER to listOf(
                "Sgt. Boran Hale", "Cpl. Vesta Krol", "Sgt. Tarek Orlov", "Cpl. Greta Morn",
                "Sgt. Silas Draeg", "Cpl. Yara Voss", "Sgt. Ivo Baran", "Cpl. Nessa Rourke",
                "Sgt. Kellen Ward", "Cpl. Zoya Minsk"
            ),
            UnitClass.CINDER_SHARPSHOOTER to listOf(
                "Cap. Daria Locke", "Sgt. Emeric Voln", "Cap. Ronan Strix", "Sgt. Alba Reyes",
                "Cap. Ines Marrow", "Sgt. Pavel Brandt", "Cap. Nex Calder", "Sgt. Orla Finch",
                "Cap. Tobias Vane", "Sgt. Selka Rynn"
            ),
            UnitClass.CINDER_SAPPER to listOf(
                "Ing. Milo Kranz", "Dr. Edda Voss", "Ing. Rurik Sato", "Dr. Nia Calder",
                "Ing. Otto Brandt", "Dr. Leona Pike", "Ing. Grigor Hal", "Dr. Sienna Kade",
                "Ing. Bram Vex", "Dr. Yuki Orlov"
            ),
            UnitClass.CINDER_RAIDER to listOf(
                "Sangle 6", "Requin", "Lame 3", "Cendre", "Fosse",
                "Morsure", "Errance", "Silex", "Ronce", "Éclat 9"
            )
        )
    }
}
