#!/usr/bin/env python3
"""Tests de mutation ciblés sur le moteur de règles Space Tactics.

Chaque mutant introduit une régression volontaire dans le module :core
(règles de tir, couverture, grenades, progression, économie de base).
La suite de tests JUnit du module doit tuer chaque mutant. Le script échoue
si un mutant survit ou si une cible n'est plus trouvée (code source modifié).

Sortie : build/reports/mutation/mutation-report.json et mutation-report.md
"""

from __future__ import annotations

import json
import os
import subprocess
import sys
import time
from dataclasses import dataclass, asdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REPORT_DIR = ROOT / "build" / "reports" / "mutation"


@dataclass(frozen=True)
class Mutant:
    id: str
    file: str
    old: str
    new: str
    description: str
    category: str


MUTANTS: list[Mutant] = [
    Mutant(
        "BAT-01",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "if (target.hunkered) total -= HUNKER_PENALTY",
        "if (target.hunkered) total -= 10",
        "La posture accroupie ne réduit la précision que de 10 au lieu de 20.",
        "couverture",
    ),
    Mutant(
        "BAT-02",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "if (attacker.steadyAim) total += STEADY_AIM_BONUS",
        "if (attacker.steadyAim) total += 10",
        "Visée stable n'apporte que +10 au lieu de +25.",
        "capacites",
    ),
    Mutant(
        "BAT-03",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "if (target.hidden && distance > HIDDEN_SHOOT_RANGE) return 0",
        "if (target.hidden && distance > HIDDEN_SHOOT_RANGE + 1) return 0",
        "Une cible cachée reste ciblable jusqu'à 3 cases au lieu de 2.",
        "camouflage",
    ),
    Mutant(
        "BAT-04",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "private const val FRAG_DAMAGE = 4",
        "private const val FRAG_DAMAGE = 3",
        "Grenade frag inflige 3 dégâts au lieu de 4.",
        "capacites",
    ),
    Mutant(
        "BAT-05",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "private const val EXPLOSION_RADIUS = 2",
        "private const val EXPLOSION_RADIUS = 1",
        "Rayon des explosions de barils réduit de 2 à 1 case.",
        "environnement",
    ),
    Mutant(
        "BAT-06",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "return clampInt(total, 5, 95)",
        "return clampInt(total, 1, 95)",
        "Plancher de chance de toucher abaissé de 5 % à 1 %.",
        "couverture",
    ),
    Mutant(
        "BAT-07",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "val overwatchPenalty = OVERWATCH_PENALTY - if (watcher.team == Team.PLAYER) state.doctrine.overwatchBonus else 0",
        "val overwatchPenalty = OVERWATCH_PENALTY",
        "Le bonus de doctrine n'est plus appliqué au tir de réaction du joueur.",
        "doctrine",
    ),
    Mutant(
        "BAT-08",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "val absorbed = min(target.shieldLeft, dealt)",
        "val absorbed = dealt",
        "Le bouclier de premier coup redevient une immunité totale.",
        "bouclier",
    ),
    Mutant(
        "BAT-09",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "damageTile(Pos(targetPos.x + dx, targetPos.y + dy), damage, 0)",
        "damageTile(Pos(targetPos.x + dx, targetPos.y + dy), FRAG_DAMAGE, 0)",
        "Les dégâts de doctrine de grenade ne sont plus transmis au décor et aux relais.",
        "capacites",
    ),
    Mutant(
        "BAT-10",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "fun grenadeRadius(team: Team): Int = 1 + if (team == Team.PLAYER) state.doctrine.grenadeRadiusBonus else 0",
        "fun grenadeRadius(team: Team): Int = 1 + state.doctrine.grenadeRadiusBonus",
        "Le rayon de grenade du joueur bénéficie aussi aux hostiles.",
        "doctrine",
    ),
    Mutant(
        "BAT-11",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "fun grenadeDamage(team: Team): Int = FRAG_DAMAGE + if (team == Team.PLAYER) state.doctrine.grenadeDamageBonus else 0",
        "fun grenadeDamage(team: Team): Int = FRAG_DAMAGE + state.doctrine.grenadeDamageBonus",
        "Les dégâts de grenade du joueur bénéficient aussi aux hostiles.",
        "doctrine",
    ),
    Mutant(
        "BAT-12",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "if (unit.team != Team.PLAYER) {\n            return ActionResult.ko(\"Seuls les opérateurs peuvent interagir avec un objectif.\")\n        }",
        "if (unit.team == Team.PLAYER) {\n            return ActionResult.ko(\"Seuls les opérateurs peuvent interagir avec un objectif.\")\n        }",
        "L'interaction d'objectif est autorisée aux hostiles et refusée au joueur.",
        "objectifs",
    ),
    Mutant(
        "CAT-01",
        "core/src/main/kotlin/com/spacetactics/core/model/UnitCatalog.kt",
        "const val XP_PER_KILL = 25",
        "const val XP_PER_KILL = 20",
        "XP par élimination réduite de 25 à 20.",
        "progression",
    ),
    Mutant(
        "CAT-02",
        "core/src/main/kotlin/com/spacetactics/core/model/UnitCatalog.kt",
        "const val RECRUIT_COST_CREDITS = 110",
        "const val RECRUIT_COST_CREDITS = 100",
        "Coût de recrutement en crédits faussé (100 au lieu de 110).",
        "economie",
    ),
    Mutant(
        "CAT-03",
        "core/src/main/kotlin/com/spacetactics/core/model/UnitCatalog.kt",
        "shieldLeft = bonuses.firstHitShield.coerceAtLeast(0)",
        "shieldLeft = if (bonuses.firstHitShield > 0) 1 else 0",
        "Le bouclier adaptatif redevient un drapeau de 1 point au lieu de sa valeur.",
        "bouclier",
    ),
    Mutant(
        "CAM-01",
        "core/src/main/kotlin/com/spacetactics/core/campaign/CampaignEngine.kt",
        "fun maxRoster(): Int = 4 + (state.modules.barracks.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL) - 1) * 2",
        "fun maxRoster(): Int = 4 + (state.modules.barracks.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL) - 1) * 1",
        "La caserne n'augmente la capacité que d'un slot par niveau.",
        "base",
    ),
    Mutant(
        "CAM-02",
        "core/src/main/kotlin/com/spacetactics/core/campaign/CampaignEngine.kt",
        "Resources(credits = 140, alloys = 50, xenon = 15)",
        "Resources(credits = 100, alloys = 50, xenon = 15)",
        "Amélioration du QG sous-facturée de 40 crédits.",
        "economie",
    ),
    Mutant(
        "GEN-01",
        "core/src/main/kotlin/com/spacetactics/core/generation/MissionGenerator.kt",
        "private const val MAX_ENEMIES = 14",
        "private const val MAX_ENEMIES = 5",
        "Plafond d'ennemis générés ramené de 14 à 5.",
        "generation",
    ),
    Mutant(
        "FAC-01",
        "core/src/main/kotlin/com/spacetactics/core/campaign/CampaignEngine.kt",
        "if (def.faction != state.faction) continue",
        "if (def.faction != state.faction && def.id.isEmpty()) continue",
        "La doctrine applique aussi les technologies des factions étrangères.",
        "factions",
    ),
    Mutant(
        "FAC-02",
        "core/src/main/kotlin/com/spacetactics/core/campaign/CampaignEngine.kt",
        "cls in UnitCatalog.classesFor(state.faction) &&",
        "cls in UnitClass.values() &&",
        "Le recrutement accepte les classes de toutes les factions.",
        "factions",
    ),
    Mutant(
        "AI-01",
        "core/src/main/kotlin/com/spacetactics/core/ai/EnemyAi.kt",
        "val radius = 1",
        "val radius = 1 + state.doctrine.grenadeRadiusBonus",
        "La grenade des boss ennemis profite du bonus de rayon de la doctrine.",
        "doctrine",
    ),
    Mutant(
        "AI-02",
        "core/src/main/kotlin/com/spacetactics/core/ai/EnemyAi.kt",
        "val damage = FRAG_DAMAGE",
        "val damage = FRAG_DAMAGE + state.doctrine.grenadeDamageBonus",
        "La grenade des boss ennemis profite du bonus de dégâts de la doctrine.",
        "doctrine",
    ),
    Mutant(
        "AI-03",
        "core/src/main/kotlin/com/spacetactics/core/ai/EnemyAi.kt",
        "if (relayDistance <= radius) continue",
        "if (false) continue",
        "L'IA peut de nouveau viser directement un relais actif avec sa grenade.",
        "objectifs",
    ),
    Mutant(
        "AI-04",
        "core/src/main/kotlin/com/spacetactics/core/ai/EnemyAi.kt",
        "if (explosiveInZone) continue",
        "if (false) continue",
        "L'IA peut de nouveau déclencher un baril avec sa grenade en SABOTAGE (chaîne sur un relais).",
        "environnement",
    ),
    Mutant(
        "BAT-13",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "80 - rangePenalty(distance, attacker.weapon.optimalRange) + if (attacker.steadyAim) STEADY_AIM_BONUS else 0",
        "80 - rangePenalty(distance, attacker.weapon.optimalRange) + if (attacker.steadyAim) 10 else 0",
        "Visée stable n'apporte que +10 au tir sur relais.",
        "capacites",
    ),
    Mutant(
        "BAT-14",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "if (ally.hp >= ally.maxHp) {",
        "if (false) {",
        "Nano-réparation accepte de nouveau une cible déjà au maximum de ses PV.",
        "capacites",
    ),
    Mutant(
        "BAT-15",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "it.alive && it.id != user.id && it.pos.chebyshevTo(targetPos) <= radius",
        "it.alive && it.id != user.id && it.team != user.team && it.pos.chebyshevTo(targetPos) <= radius",
        "La grenade ne blesse de nouveau que les hostiles, sans friendly fire.",
        "capacites",
    ),
    Mutant(
        "BAT-16",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "if (target.team != user.team) enemyKills += 1",
        "enemyKills += 1",
        "Un allié tué par grenade est crédité comme une élimination hostile.",
        "capacites",
    ),
    Mutant(
        "BAT-17",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "val events = pendingShots.toList()",
        "val events = pendingShots.takeLast(1)",
        "Seul le dernier tir est conservé dans la file d'animations.",
        "capacites",
    ),
    Mutant(
        "CAT-04",
        "core/src/main/kotlin/com/spacetactics/core/model/Models.kt",
        "this == EnemyArchetype.CINDER_COMMANDER",
        "false",
        "Le Seigneur des Cendres n'est plus reconnu comme boss.",
        "generation",
    ),
    Mutant(
        "GEN-02",
        "core/src/main/kotlin/com/spacetactics/core/generation/MissionGenerator.kt",
        "Faction.CINDER_LEGION -> EnemyArchetype.CINDER_COMMANDER",
        "Faction.CINDER_LEGION -> EnemyArchetype.COLOSSUS",
        "La Légion Cendrée réutilise le Colosse du Voile au lieu de son boss.",
        "generation",
    ),
    Mutant(
        "AI-05",
        "core/src/main/kotlin/com/spacetactics/core/ai/EnemyAi.kt",
        "if (alliesInZone > 0) continue",
        "if (false) continue",
        "L'IA lance sa grenade même si un allié est dans la zone.",
        "capacites",
    ),
    Mutant(
        "BAT-18",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "private const val DETECTION_RANGE = 8",
        "private const val DETECTION_RANGE = 6",
        "La détection des unités camouflées tombe à 6 cases au lieu de 8.",
        "camouflage",
    ),
    Mutant(
        "BAT-19",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "private const val MARK_BASE_BONUS = 20",
        "private const val MARK_BASE_BONUS = 10",
        "Le bonus de base du marquage est réduit de +20 à +10.",
        "capacites",
    ),
    Mutant(
        "BAT-20",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "fun repairAmount(): Int = REPAIR_BASE + state.doctrine.repairBonus",
        "fun repairAmount(): Int = REPAIR_BASE",
        "La nano-réparation ignore le bonus de soin de la doctrine.",
        "doctrine",
    ),
    Mutant(
        "BAT-21",
        "core/src/main/kotlin/com/spacetactics/core/battle/BattleEngine.kt",
        "fun markBonusFor(team: Team): Int = MARK_BASE_BONUS + if (team == Team.PLAYER) state.doctrine.markBonus else 0",
        "fun markBonusFor(team: Team): Int = MARK_BASE_BONUS + state.doctrine.markBonus",
        "Le bonus de marquage de doctrine s'applique aussi aux hostiles.",
        "doctrine",
    ),
    Mutant(
        "GEN-03",
        "core/src/main/kotlin/com/spacetactics/core/generation/MissionGenerator.kt",
        "ObjectiveType.SABOTAGE -> if (request.mapSize == MapSize.SMALL) 2 else 3",
        "ObjectiveType.SABOTAGE -> if (request.mapSize == MapSize.SMALL) 1 else 3",
        "L'aperçu de sabotage en petite carte ne compte qu'un relais au lieu de deux.",
        "generation",
    ),
    Mutant(
        "GEN-04",
        "core/src/main/kotlin/com/spacetactics/core/generation/MissionGenerator.kt",
        "Difficulty.RECRUIT -> 5",
        "Difficulty.RECRUIT -> 4",
        "L'aperçu de Survie en recrue annonce 4 tours au lieu de 5.",
        "generation",
    ),
]


def gradle_command() -> list[str]:
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    if not wrapper.exists():
        raise FileNotFoundError(f"Wrapper Gradle introuvable : {wrapper}")
    base = [str(wrapper), ":core:test", "--no-daemon", "--console=plain", "-q"]
    if os.name == "nt":
        return ["cmd", "/c", *base]
    return base


def run_core_tests() -> tuple[int, float, str]:
    start = time.monotonic()
    proc = subprocess.run(
        gradle_command(),
        cwd=ROOT,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    return proc.returncode, time.monotonic() - start, proc.stdout


def main() -> int:
    REPORT_DIR.mkdir(parents=True, exist_ok=True)

    print("== Space Tactics · tests de mutation (:core) ==", flush=True)
    baseline_code, baseline_duration, baseline_out = run_core_tests()
    if baseline_code != 0:
        print("La suite de référence échoue : impossible de lancer les mutations.", flush=True)
        print(baseline_out[-4000:], flush=True)
        return 2
    print(f"Référence verte en {baseline_duration:.1f}s · {len(MUTANTS)} mutants", flush=True)

    results: list[dict] = []
    for mutant in MUTANTS:
        path = ROOT / mutant.file
        if not path.exists():
            results.append({**asdict(mutant), "status": "INVALID", "duration": 0.0,
                            "detail": "fichier introuvable"})
            print(f"[INVALID] {mutant.id} · fichier introuvable : {mutant.file}", flush=True)
            continue
        original = path.read_bytes()
        old_bytes = mutant.old.encode("utf-8")
        new_bytes = mutant.new.encode("utf-8")
        occurrences = original.count(old_bytes)
        if occurrences != 1:
            results.append({**asdict(mutant), "status": "INVALID", "duration": 0.0,
                            "detail": f"{occurrences} occurrence(s) de la cible (attendu : 1)"})
            print(f"[INVALID] {mutant.id} · cible trouvée {occurrences} fois", flush=True)
            continue

        mutated = original.replace(old_bytes, new_bytes, 1)
        try:
            path.write_bytes(mutated)
            code, duration, output = run_core_tests()
            if code == 0:
                status, detail = "SURVIVED", "la suite :core reste verte"
                print(f"[SURVIVED] {mutant.id} · {mutant.description} ({duration:.1f}s)", flush=True)
            else:
                status, detail = "KILLED", "la suite :core échoue"
                print(f"[KILLED]   {mutant.id} · {mutant.description} ({duration:.1f}s)", flush=True)
        finally:
            # Restauration inconditionnelle, même en cas d'erreur ou d'interruption.
            path.write_bytes(original)
        results.append({**asdict(mutant), "status": status, "duration": round(duration, 2),
                        "detail": detail})

    # Vérification finale : les sources restaurées redeviennent vertes.
    final_code, final_duration, final_out = run_core_tests()
    restored_ok = final_code == 0
    if not restored_ok:
        print("ERREUR : la suite de référence échoue après restauration !", flush=True)
        print(final_out[-4000:], flush=True)

    killed = sum(1 for r in results if r["status"] == "KILLED")
    survived = sum(1 for r in results if r["status"] == "SURVIVED")
    invalid = sum(1 for r in results if r["status"] == "INVALID")
    total = len(results)
    score = (100.0 * killed / total) if total else 0.0

    report = {
        "tool": "space-tactics-mutation-test",
        "scope": ":core",
        "baseline": {"passed": baseline_code == 0, "duration_seconds": round(baseline_duration, 2)},
        "restored_suite": {"passed": restored_ok, "duration_seconds": round(final_duration, 2)},
        "summary": {
            "total": total,
            "killed": killed,
            "survived": survived,
            "invalid": invalid,
            "mutation_score_percent": round(score, 1),
        },
        "mutants": results,
    }
    (REPORT_DIR / "mutation-report.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8"
    )

    lines = [
        "# Rapport de tests de mutation — Space Tactics",
        "",
        f"- Périmètre : module `:core` (règles, génération, IA, campagne).",
        f"- Suite de référence : {'verte' if baseline_code == 0 else 'EN ÉCHEC'} ({baseline_duration:.1f} s).",
        f"- Suite restaurée : {'verte' if restored_ok else 'EN ÉCHEC'} ({final_duration:.1f} s).",
        f"- Score : **{killed}/{total} mutants tués** ({score:.1f} %), "
        f"{survived} survivant(s), {invalid} invalide(s).",
        "",
        "| ID | Catégorie | Fichier | Mutation | Statut | Durée |",
        "|---|---|---|---|---|---|",
    ]
    for r in results:
        emoji = {"KILLED": "tué", "SURVIVED": "SURVIVANT", "INVALID": "invalide"}[r["status"]]
        fname = Path(r["file"]).name
        desc = r["description"].replace("|", "\\|")
        lines.append(f"| {r['id']} | {r['category']} | `{fname}` | {desc} | {emoji} | {r['duration']} s |")
    lines += [
        "",
        "Un mutant est tué lorsque la suite JUnit `:core:test` échoue après introduction de la régression.",
        "Le script restaure systématiquement les sources et échoue si un mutant survit.",
        "",
    ]
    (REPORT_DIR / "mutation-report.md").write_text("\n".join(lines), encoding="utf-8")

    print(
        f"Résultat : {killed}/{total} tués ({score:.1f} %), {survived} survivant(s), "
        f"{invalid} invalide(s) · rapport : {REPORT_DIR}",
        flush=True,
    )
    if not restored_ok:
        return 3
    return 0 if (survived == 0 and invalid == 0) else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        print("Interrompu — les sources ont été restaurées par les blocs finally.", flush=True)
        sys.exit(130)
