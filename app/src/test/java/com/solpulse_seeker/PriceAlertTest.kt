package com.solpulse_seeker

import com.solpulse_seeker.data.AlertDirection
import com.solpulse_seeker.data.PriceAlert
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceAlertTest {

    private fun alert(direction: AlertDirection, threshold: Double) = PriceAlert(
        id = 1L,
        coinId = "solana",
        symbol = "SOL",
        direction = direction,
        thresholdUsd = threshold,
    )

    @Test
    fun above_triggersAtAndAboveThreshold() {
        val a = alert(AlertDirection.ABOVE, 180.0)
        assertFalse(a.isTriggered(179.99))
        assertTrue(a.isTriggered(180.0))
        assertTrue(a.isTriggered(201.5))
    }

    @Test
    fun below_triggersAtAndBelowThreshold() {
        val a = alert(AlertDirection.BELOW, 150.0)
        assertFalse(a.isTriggered(150.01))
        assertTrue(a.isTriggered(150.0))
        assertTrue(a.isTriggered(120.0))
    }
}
