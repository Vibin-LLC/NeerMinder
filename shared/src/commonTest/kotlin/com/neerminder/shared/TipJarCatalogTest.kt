package com.neerminder.shared

import com.neerminder.shared.model.TipJarCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TipJarCatalogTest {
    @Test
    fun allocationSlicesSumTo100Percent() {
        val total = TipJarCatalog.allocationSlices.sumOf { it.percent }
        assertEquals(100, total)
        assertEquals(60, TipJarCatalog.allocationSlices.first { it.id == "ai_tokens" }.percent)
        assertEquals(25, TipJarCatalog.allocationSlices.first { it.id == "business" }.percent)
        assertEquals(15, TipJarCatalog.allocationSlices.first { it.id == "platform_fees" }.percent)
    }

    @Test
    fun tipTiersHaveUniqueProductIdsAndOneSubscription() {
        val ids = TipJarCatalog.tiers.map { it.productId }.toSet()
        assertEquals(TipJarCatalog.tiers.size, ids.size)
        assertEquals(6, TipJarCatalog.tiers.size)
        assertEquals(1, TipJarCatalog.tiers.count { it.isSubscription })
        assertTrue(TipJarCatalog.tiers.all { it.fallbackPriceUsd > 0.0 })
    }
}
