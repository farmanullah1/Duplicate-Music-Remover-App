package com.example

import com.example.domain.model.SavingsMilestone
import com.example.domain.model.SavingsMilestones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsMilestoneTest {

    @Test
    fun `evaluate starts cleanly below first spark milestone`() {
        val fiftyMb = 50L * 1024L * 1024L
        val res = SavingsMilestones.evaluate(fiftyMb)
        assertTrue(res.unlocked.isEmpty())
        assertNull(res.current)
        assertEquals(SavingsMilestone.FIRST_SPARK, res.next)
        assertEquals(0.5f, res.progressFraction, 0.01f)
        assertEquals(fiftyMb, res.remainingToNextBytes)
    }

    @Test
    fun `evaluate tracks intermediate and maximum milestones accurately`() {
        val fiveGb = 5L * 1024L * 1024L * 1024L
        val midRes = SavingsMilestones.evaluate(fiveGb)
        assertEquals(SavingsMilestone.STORAGE_PRO, midRes.current)
        assertEquals(SavingsMilestone.VAULT_MASTER, midRes.next)
        assertEquals(4, midRes.unlocked.size)
        assertEquals(0f, midRes.progressFraction, 0.001f)

        val sixtyGb = 60L * 1024L * 1024L * 1024L
        val maxRes = SavingsMilestones.evaluate(sixtyGb)
        assertEquals(SavingsMilestone.ZEN_MASTER, maxRes.current)
        assertNull(maxRes.next)
        assertEquals(SavingsMilestone.entries.size, maxRes.unlocked.size)
        assertEquals(1f, maxRes.progressFraction, 0.001f)
        assertEquals(0L, maxRes.remainingToNextBytes)
    }

    @Test
    fun `newlyUnlocked filters out already celebrated milestone ids`() {
        val twoGb = 2L * 1024L * 1024L * 1024L
        val already = setOf(SavingsMilestone.FIRST_SPARK.id, SavingsMilestone.CLUTTER_BUSTER.id)
        val newly = SavingsMilestones.newlyUnlocked(twoGb, already)
        assertEquals(listOf(SavingsMilestone.SPACE_SAVER), newly)
    }
}
