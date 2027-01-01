package com.spacetactics.app.data

import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.ResearchCatalog
import com.spacetactics.core.campaign.Resources
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.UnitClass
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampaignCodecTest {

    private fun sampleState() = CampaignEngine().newCampaign(9876543210123L, Difficulty.NIGHTMARE)

    @Test
    fun `aller-retour JSON conserve integralement l etat de campagne`() {
        val original = sampleState().copy(
            missionIndex = 3,
            resources = Resources(212, 58, 9, 17),
            researched = setOf("ballistics", "optics"),
            failedAttempts = 2,
            lastReport = "Rapport « spécial » : ligne 1\nligne 2 — accents éàù"
        )
        val decoded = CampaignCodec.decode(CampaignCodec.encode(original))
        assertNotNull(decoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `decode rejette une entree absente vide ou tronquee`() {
        assertNull(CampaignCodec.decode(null))
        assertNull(CampaignCodec.decode(""))
        assertNull(CampaignCodec.decode("   "))
        assertNull(CampaignCodec.decode("{not-json"))
        assertNull(CampaignCodec.decode("{\"version\":1}"))
        assertNull(CampaignCodec.decode("[]"))
    }

    @Test
    fun `decode rejette une version inconnue ou future`() {
        val root = JSONObject(CampaignCodec.encode(sampleState()))
        root.put("version", 3)
        assertNull(CampaignCodec.decode(root.toString()))
        root.put("version", 0)
        assertNull(CampaignCodec.decode(root.toString()))
        root.put("version", -1)
        assertNull(CampaignCodec.decode(root.toString()))
    }

    @Test
    fun `une sauvegarde v1 sans faction migre vers la campagne humaine`() {
        val original = sampleState().copy(researched = setOf("ballistics", "optics"), missionIndex = 4)
        val legacy = JSONObject(CampaignCodec.encode(original))
        legacy.remove("faction")
        legacy.put("version", 1)
        val decoded = CampaignCodec.decode(legacy.toString())
        assertNotNull(decoded)
        assertEquals(Faction.HUMAN_ARCHIVE, decoded!!.faction)
        assertEquals(original, decoded)
    }

    @Test
    fun `un roster etranger a la faction est rejete`() {
        val human = JSONObject(CampaignCodec.encode(sampleState()))
        human.getJSONArray("roster").getJSONObject(0).put("cls", UnitClass.VOID_RAVAGER.name)
        assertNull(CampaignCodec.decode(human.toString()))

        val xeno = JSONObject(CampaignCodec.encode(CampaignEngine().newCampaign(11L, Difficulty.VETERAN, Faction.VOID_SWARM)))
        xeno.getJSONArray("roster").getJSONObject(1).put("cls", UnitClass.ASSAULT.name)
        assertNull(CampaignCodec.decode(xeno.toString()))
    }

    @Test
    fun `chaque faction fait un aller-retour complet avec ses classes et ses technologies`() {
        for (faction in Faction.values()) {
            val start = CampaignEngine().newCampaign(404L, Difficulty.NIGHTMARE, faction)
            val techs = ResearchCatalog.forFaction(faction).take(3).map { it.id }.toSet()
            val original = start.copy(
                missionIndex = 5,
                researched = techs,
                resources = Resources(310, 140, 75, 42),
                failedAttempts = 1,
                lastReport = "Rapport $faction"
            )
            val json = JSONObject(CampaignCodec.encode(original))
            assertEquals(2, json.getInt("version"))
            assertEquals(faction.name, json.getString("faction"))
            val decoded = CampaignCodec.decode(json.toString())
            assertNotNull("Décodage $faction", decoded)
            assertEquals(original, decoded)
            assertEquals(faction, decoded!!.faction)
            assertTrue(decoded.researched.all { ResearchCatalog.byId(it)?.faction == faction })
        }
    }

    @Test
    fun `une faction inconnue ou absente est rejetee`() {
        val root = JSONObject(CampaignCodec.encode(sampleState()))
        root.put("faction", "PIRATES")
        assertNull(CampaignCodec.decode(root.toString()))
        root.remove("faction")
        assertNull(CampaignCodec.decode(root.toString()))
    }

    @Test
    fun `les recherches etrangeres ou inconnues sont ignorees au chargement`() {
        val original = CampaignEngine().newCampaign(9L, Difficulty.VETERAN, Faction.CINDER_LEGION)
        val valid = ResearchCatalog.forFaction(Faction.CINDER_LEGION).take(2).map { it.id }
        val root = JSONObject(CampaignCodec.encode(original))
        root.put("researched", JSONArray(listOf("ballistics", "void_chitin", "inconnue") + valid))
        val decoded = CampaignCodec.decode(root.toString())
        assertNotNull(decoded)
        assertEquals(valid.toSet(), decoded!!.researched)
    }

    @Test
    fun `decode rejette un roster vide ou un enum inconnu`() {
        val root = JSONObject(CampaignCodec.encode(sampleState()))
        root.put("roster", org.json.JSONArray())
        assertNull(CampaignCodec.decode(root.toString()))

        val root2 = JSONObject(CampaignCodec.encode(sampleState()))
        root2.put("difficulty", "EXTRATERRESTRE")
        assertNull(CampaignCodec.decode(root2.toString()))

        val root3 = JSONObject(CampaignCodec.encode(sampleState()))
        root3.getJSONArray("roster").getJSONObject(0).put("cls", "WIZARD")
        assertNull(CampaignCodec.decode(root3.toString()))
    }

    @Test
    fun `decode borne les valeurs numeriques alterees`() {
        val root = JSONObject(CampaignCodec.encode(sampleState()))
        root.put("credits", -999)
        root.put("alloys", -4)
        root.put("xenon", -1)
        root.put("science", -50)
        root.put("command", 99)
        root.put("barracks", 0)
        root.put("workshop", -3)
        root.put("laboratory", 42)
        root.put("missionIndex", 777)
        root.put("failedAttempts", -5)
        root.getJSONArray("roster").getJSONObject(0).put("level", 0).put("xp", -12).put("kills", -2)
        root.put("nextRosterId", "1")

        val decoded = CampaignCodec.decode(root.toString())
        assertNotNull(decoded)
        decoded!!
        assertEquals(0, decoded.resources.credits)
        assertEquals(0, decoded.resources.alloys)
        assertEquals(0, decoded.resources.xenon)
        assertEquals(0, decoded.resources.science)
        assertEquals(3, decoded.modules.command)
        assertEquals(1, decoded.modules.barracks)
        assertEquals(1, decoded.modules.workshop)
        assertEquals(3, decoded.modules.laboratory)
        assertEquals(8, decoded.missionIndex)
        assertEquals(0, decoded.failedAttempts)
        val first = decoded.roster.first()
        assertTrue(first.level >= 1)
        assertTrue(first.xp >= 0)
        assertTrue(first.kills >= 0)
        assertTrue(decoded.nextRosterId > decoded.roster.maxOf { it.id })
    }

    @Test
    fun `l identifiant de roster suivant ne collisionne jamais apres corruption`() {
        val original = sampleState()
        val root = JSONObject(CampaignCodec.encode(original))
        root.put("nextRosterId", "2")
        val decoded = CampaignCodec.decode(root.toString())
        assertNotNull(decoded)
        assertEquals(original.roster.maxOf { it.id } + 1L, decoded!!.nextRosterId)
    }

    @Test
    fun `les grandes graines signees survivent a la serialisation`() {
        val original = CampaignEngine().newCampaign(Long.MIN_VALUE + 17, Difficulty.RECRUIT)
        val decoded = CampaignCodec.decode(CampaignCodec.encode(original))
        assertEquals(original.runSeed, decoded?.runSeed)
    }

    @Test
    fun `un etat complete se distingue d un etat en cours`() {
        val original = sampleState().copy(completed = true, missionIndex = 8)
        val decoded = CampaignCodec.decode(CampaignCodec.encode(original))!!
        assertTrue(decoded.completed)
        assertFalse(decoded.completed && decoded.missionIndex < 8)
    }

    // ---------------------------------------- Sélection d'escouade persistée (#13)

    @Test
    fun `aller-retour JSON conserve la selection ordonnee de l escouade`() {
        val original = sampleState().copy(selectedSquad = listOf(4L, 1L, 3L))
        val json = JSONObject(CampaignCodec.encode(original))
        assertEquals(2, json.getInt("version"))
        assertEquals(
            listOf("4", "1", "3"),
            (0 until json.getJSONArray("selectedSquad").length()).map { json.getJSONArray("selectedSquad").getString(it) }
        )
        val decoded = CampaignCodec.decode(json.toString())
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertEquals(listOf(4L, 1L, 3L), decoded!!.selectedSquad)
    }

    @Test
    fun `une sauvegarde v2 sans champ selectedSquad decode une liste vide`() {
        val original = sampleState().copy(selectedSquad = listOf(2L, 4L))
        val legacy = JSONObject(CampaignCodec.encode(original))
        legacy.put("version", 2)
        legacy.remove("selectedSquad")
        val decoded = CampaignCodec.decode(legacy.toString())
        assertNotNull(decoded)
        assertEquals(emptyList<Long>(), decoded!!.selectedSquad)
        assertEquals(original.copy(selectedSquad = emptyList()), decoded)
    }

    @Test
    fun `une sauvegarde v1 migre avec une selection vide`() {
        val original = sampleState().copy(selectedSquad = listOf(1L, 2L), missionIndex = 3)
        val legacy = JSONObject(CampaignCodec.encode(original))
        legacy.remove("faction")
        legacy.remove("selectedSquad")
        legacy.put("version", 1)
        val decoded = CampaignCodec.decode(legacy.toString())
        assertNotNull(decoded)
        assertEquals(Faction.HUMAN_ARCHIVE, decoded!!.faction)
        assertEquals(emptyList<Long>(), decoded.selectedSquad)
        assertEquals(original.copy(faction = Faction.HUMAN_ARCHIVE, selectedSquad = emptyList()), decoded)
    }

    @Test
    fun `les identifiants de selection inconnus ou doublons sont ignores et bornes a quatre`() {
        val original = sampleState()
        val rosterIds = original.roster.map { it.id }
        assertTrue(rosterIds.size >= 4)
        val root = JSONObject(CampaignCodec.encode(original))
        // Doublons, ids hors roster, valeurs non numeriques, puis plus de 4 ids valides.
        val raw = listOf(
            rosterIds[2].toString(), "9999", "abc", rosterIds[2].toString(),
            rosterIds[0].toString(), "", rosterIds[1].toString(),
            rosterIds[3].toString(), rosterIds[0].toString(), "diplomatie"
        )
        root.put("selectedSquad", JSONArray(raw))
        val decoded = CampaignCodec.decode(root.toString())
        assertNotNull(decoded)
        assertEquals(
            listOf(rosterIds[2], rosterIds[0], rosterIds[1], rosterIds[3]),
            decoded!!.selectedSquad
        )
        assertEquals(4, decoded.selectedSquad.size)
    }

    @Test
    fun `un champ selectedSquad mal type ou entier est ignore sans casser le decodage`() {
        val original = sampleState()
        val withString = JSONObject(CampaignCodec.encode(original))
        withString.put("selectedSquad", "1,2")
        val decodedString = CampaignCodec.decode(withString.toString())
        assertNotNull(decodedString)
        assertEquals(emptyList<Long>(), decodedString!!.selectedSquad)

        val withNumbers = JSONObject(CampaignCodec.encode(original))
        withNumbers.put("selectedSquad", JSONArray(listOf(2, 1)))
        val decodedNumbers = CampaignCodec.decode(withNumbers.toString())
        assertNotNull(decodedNumbers)
        assertEquals(listOf(2L, 1L), decodedNumbers!!.selectedSquad)
    }
}
