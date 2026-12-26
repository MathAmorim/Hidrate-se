package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationUiFormatterTest {

    @Test
    fun formatSubTextCombinesPercentageAndStreak() {
        assertEquals("49% • 🔥 2d", NotificationUiFormatter.formatSubText(49, 2))
        assertEquals("0% • 🔥 0d", NotificationUiFormatter.formatSubText(-10, -3))
    }

    @Test
    fun reminderUsesContextualTitleWhenCloseToGoal() {
        val normal = NotificationUiFormatter.formatReminderContent(
            currentMl = 1000,
            goalMl = 2450,
            streakDays = 2,
            motivationPhrase = "Seu corpo agradece!"
        )
        assertEquals("Hora de se hidratar! 💧", normal.title)
        assertTrue(normal.expandedText.contains("1000ml / 2450ml (40%)"))
        assertTrue(normal.expandedText.contains("Faltam 1450ml"))
        assertEquals("40% • 🔥 2d", normal.subText)

        val close = NotificationUiFormatter.formatReminderContent(
            currentMl = 2150,
            goalMl = 2450,
            streakDays = 4,
            motivationPhrase = "Quase lá!"
        )
        assertEquals("Faltam só 300ml para a meta! 🎯", close.title)
        assertEquals("87% • 🔥 4d", close.subText)
    }

    @Test
    fun permanentContentHandlesPartialGoalMetAndZeroGoal() {
        val partial = NotificationUiFormatter.formatPermanentContent(
            currentMl = 1200,
            goalMl = 2400,
            streakDays = 3,
            nextAlarmTime = "18:30",
            motivationPhrase = "Meta atingida!"
        )
        assertFalse(partial.isGoalMet)
        assertEquals(50, partial.progressBarValue)
        assertEquals("1200ml / 2400ml", partial.progressText)
        assertEquals("50%", partial.percentageText)
        assertEquals("Faltam 1200ml para a meta", partial.statusLine)
        assertEquals("🔔 18:30", partial.nextAlarmText)

        val exceeded = NotificationUiFormatter.formatPermanentContent(
            currentMl = 3000,
            goalMl = 2000,
            streakDays = 5,
            nextAlarmTime = "",
            motivationPhrase = "Parabéns!"
        )
        assertTrue(exceeded.isGoalMet)
        assertEquals(100, exceeded.progressBarValue)
        assertEquals("150%", exceeded.percentageText)
        assertEquals("Parabéns!", exceeded.statusLine)
        assertEquals("🔔 ---", exceeded.nextAlarmText)

        val zeroGoal = NotificationUiFormatter.formatPermanentContent(
            currentMl = 0,
            goalMl = 0,
            streakDays = 0,
            nextAlarmTime = "---",
            motivationPhrase = "Vamos lá!"
        )
        assertFalse(zeroGoal.isGoalMet)
        assertEquals(0, zeroGoal.percentage)
        assertEquals(0, zeroGoal.progressBarValue)
    }

    @Test
    fun goalReachedContentIncludesTotalAndStreak() {
        val content = NotificationUiFormatter.formatGoalReachedContent(
            currentMl = 2500,
            goalMl = 2400,
            streakDays = 7,
            motivationPhrase = "Incrível!"
        )
        assertEquals("Meta Batida! 🎉", content.title)
        assertEquals("104% • 🔥 7d", content.subText)
        assertTrue(content.expandedText.contains("2500ml / 2400ml"))
        assertTrue(content.expandedText.contains("Sequência de 7d 🔥"))
    }
}
