package com.spacetactics.core.battle

import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.GameMap
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Unit

/**
 * État complet d'une bataille tactique.
 *
 * [units] contient les opérateurs (team = PLAYER) puis les hostiles (team = ENEMY).
 * [objectives] contient des copies propres à la bataille (relais, terminaux).
 *
 * Les entités [units] et [objectives] sont mutables et possédées par cet état : le moteur
 * les mute en place derrière ses méthodes, donc toute référence conservée par un appelant
 * voit l'état courant (aucune mise à jour par copie/remplacement).
 */
data class BattleState(
    val mission: GeneratedMission,
    val map: GameMap,
    val units: MutableList<Unit>,
    val objectives: MutableList<Objective> = mutableListOf(),
    val extractionZone: List<Pos> = emptyList(),
    val objectiveType: ObjectiveType = mission.request.objective,
    val surviveRounds: Int = mission.surviveRounds,
    var round: Int = 1,
    var phase: Phase = Phase.PLAYER,
    val doctrine: SquadBonuses = SquadBonuses(),
    val seed: Long = mission.request.seed,
    val log: MutableList<String> = mutableListOf(),
    var resultReason: String = ""
)
