package app.errand

import app.errand.data.Aisle
import app.errand.data.Item
import app.errand.data.Leg
import app.errand.data.Line
import app.errand.data.Run
import app.errand.domain.Orders
import app.errand.domain.Walk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The run as a game: the route kept, the shop's pace record; and a waybill sent from another phone (#8). */
class WalkTest {
    private val shop = 7L
    private fun take(id: Long, key: String, at: Long, run: Long = 1) =
        Item(id = id, name = key, key = key, state = Line.TAKEN.name, runId = run, takenShop = shop, takenAt = at)
    private val aisles = listOf(Aisle(shop, "a", 0.1f, 3), Aisle(shop, "b", 0.3f, 3), Aisle(shop, "c", 0.6f, 3), Aisle(shop, "d", 0.9f, 3))

    @Test fun alongTheRoute() {
        val p = listOf(take(1, "a", 1000), take(2, "b", 2000), take(3, "c", 3000), take(4, "d", 4000))
        assertEquals(4, Walk.streak(p, aisles, true))
        assertTrue(Walk.onRoute(p, aisles, true))
    }

    @Test fun doublingBackBreaksTheStreak() {
        val p = listOf(take(1, "a", 1000), take(2, "c", 2000), take(3, "b", 3000), take(4, "d", 4000))
        assertEquals(2, Walk.streak(p, aisles, true))
        assertEquals(false, Walk.onRoute(p, aisles, true))
    }

    @Test fun aFasterPaceBeatsTheRecord() {
        val old = (1L..4L).map { take(it, "k$it", it * 120_000, run = 1) }
        val now = (5L..8L).map { take(it, "k$it", it * 60_000, run = 2) }
        val runs = listOf(Run(id = 1, number = 1, leg = Leg.DONE.name, endedAt = 1), Run(id = 2, number = 2))
        assertEquals(120_000L, Walk.best(shop, old + now, runs))
        val (_, record) = Walk.score(runs[1], now, old + now, runs, aisles, true)
        assertEquals(1, record)
    }

    @Test fun aSentWaybillReadsBack() {
        val text = Orders.text(42, listOf(Item(name = "Яйца", key = "яйц", qty = "10 шт", rushBy = 5), Item(name = "Молоко", key = "молок", qty = "2 л", clientId = 3)),
            mapOf(3L to "Саша"), true, "Накладная №%1\$d")
        val o = Orders.parse(text, true)
        assertEquals(listOf("Яйца", "Молоко"), o.map { it.name })
        assertEquals(listOf("10 шт", "2 л"), o.map { it.qty })
        assertEquals(listOf(true, false), o.map { it.rush })
    }
}
