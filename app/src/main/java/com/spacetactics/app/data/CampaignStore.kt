package com.spacetactics.app.data

import android.content.Context
import com.spacetactics.core.campaign.CampaignState
import com.spacetactics.core.campaign.ModuleLevels
import com.spacetactics.core.campaign.Resources
import com.spacetactics.core.campaign.RosterUnit
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.UnitClass
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

/** Sérialisation JSON versionnée et défensive de la campagne. */
object CampaignCodec {
    const val VERSION = 1

    fun encode(state: CampaignState): String {
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("runSeed", state.runSeed.toString())
        root.put("difficulty", state.difficulty.name)
        root.put("missionIndex", state.missionIndex)
        root.put("credits", state.resources.credits)
        root.put("alloys", state.resources.alloys)
        root.put("xenon", state.resources.xenon)
        root.put("science", state.resources.science)
        root.put("command", state.modules.command)
        root.put("barracks", state.modules.barracks)
        root.put("workshop", state.modules.workshop)
        root.put("laboratory", state.modules.laboratory)
        root.put("researched", JSONArray(state.researched.sorted()))
        root.put("nextRosterId", state.nextRosterId.toString())
        root.put("completed", state.completed)
        root.put("failedAttempts", state.failedAttempts)
        root.put("lastReport", state.lastReport)
        val roster = JSONArray()
        for (unit in state.roster) {
            roster.put(JSONObject().apply {
                put("id", unit.id.toString())
                put("name", unit.name)
                put("cls", unit.cls.name)
                put("level", unit.level)
                put("xp", unit.xp)
                put("kills", unit.kills)
            })
        }
        root.put("roster", roster)
        return root.toString()
    }

    fun decode(raw: String?): CampaignState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            if (root.optInt("version", -1) != VERSION) return null
            val difficulty = Difficulty.valueOf(root.getString("difficulty"))
            val modules = ModuleLevels(
                command = root.getInt("command").coerceIn(1, 3),
                barracks = root.getInt("barracks").coerceIn(1, 3),
                workshop = root.getInt("workshop").coerceIn(1, 3),
                laboratory = root.getInt("laboratory").coerceIn(1, 3)
            )
            val resources = Resources(
                credits = max(0, root.getInt("credits")),
                alloys = max(0, root.getInt("alloys")),
                xenon = max(0, root.getInt("xenon")),
                science = max(0, root.getInt("science"))
            )
            val researched = mutableSetOf<String>()
            val techArray = root.optJSONArray("researched") ?: JSONArray()
            for (i in 0 until techArray.length()) researched += techArray.getString(i)
            val rosterArray = root.getJSONArray("roster")
            val roster = ArrayList<RosterUnit>()
            for (i in 0 until rosterArray.length()) {
                val item = rosterArray.getJSONObject(i)
                roster += RosterUnit(
                    id = item.getString("id").toLong(),
                    name = item.getString("name"),
                    cls = UnitClass.valueOf(item.getString("cls")),
                    level = max(1, item.optInt("level", 1)),
                    xp = max(0, item.optInt("xp", 0)),
                    kills = max(0, item.optInt("kills", 0))
                )
            }
            if (roster.isEmpty()) return null
            CampaignState(
                runSeed = root.getString("runSeed").toLong(),
                difficulty = difficulty,
                missionIndex = root.getInt("missionIndex").coerceIn(0, 8),
                resources = resources,
                modules = modules,
                researched = researched,
                roster = roster,
                nextRosterId = maxOf(roster.maxOf { it.id } + 1L, root.getString("nextRosterId").toLong()),
                completed = root.optBoolean("completed", false),
                failedAttempts = max(0, root.optInt("failedAttempts", 0)),
                lastReport = root.optString("lastReport", "")
            )
        }.getOrNull()
    }
}

class CampaignStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): CampaignState? = CampaignCodec.decode(prefs.getString(KEY_SAVE, null))

    fun save(state: CampaignState) {
        prefs.edit().putString(KEY_SAVE, CampaignCodec.encode(state)).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_SAVE).apply()
    }

    companion object {
        const val PREFS = "space_tactics_save_v1"
        const val KEY_SAVE = "campaign"
    }
}
