package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartStyleHelperTest {

    @Test
    fun colorsDifferentiateZeroBelowGoalAndGoalMet() {
        val colors = ChartStyleHelper.resolveBarColors(
            amounts = listOf(0, 1500, 2000, 2500),
            dailyGoalMl = 2000
        )

        assertEquals(
            listOf(
                ChartStyleHelper.COLOR_ZERO,
                ChartStyleHelper.COLOR_BELOW_GOAL,
                ChartStyleHelper.COLOR_GOAL_MET,
                ChartStyleHelper.COLOR_GOAL_MET
            ),
            colors
        )
    }

    @Test
    fun axisMaximumAlwaysLeavesHeadroomAboveGoalAndData() {
        val maxWhenBelowGoal = ChartStyleHelper.computeAxisMaximum(
            amounts = listOf(500, 800),
            dailyGoalMl = 2000
        )
        assertTrue(maxWhenBelowGoal > 2000f)

        val maxWhenAboveGoal = ChartStyleHelper.computeAxisMaximum(
            amounts = listOf(500, 3200),
            dailyGoalMl = 2000
        )
        assertTrue(maxWhenAboveGoal > 3200f)
    }
}
