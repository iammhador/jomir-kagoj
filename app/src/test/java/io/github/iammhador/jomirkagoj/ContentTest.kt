package io.github.iammhador.jomirkagoj

import io.github.iammhador.jomirkagoj.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class ContentTest {
    private fun f(n: String) = File("src/main/assets/content/$n.json").readText()
    private val c = Content(f("terms"), f("lists"), f("deadlines"))
    private val everyCase = Kind.ALL.flatMap { k -> How.of(k).flatMap { h -> Area.ALL.map { Triple(k, h, it) } } }

    @Test fun everyCaseHasAListAndEveryItemATerm() = everyCase.forEach { (k, h, a) ->
        val w = c.wanted(k, h, a); assertTrue("$k $h $a", w.all.isNotEmpty())
        w.all.forEach { assertNotNull("$k $h ${it.term}", c[it.term]) }
        assertEquals("keys are unique in $k $h $a", w.all.size, w.all.map { it.key }.toSet().size)
    }
    /** A saved key must never show as another paper after the family corrects an answer. */
    @Test fun aKeyNeverChangesItsMeaning() = Kind.ALL.forEach { k ->
        How.of(k).flatMap { h -> c.wanted(k, h, "dhaka").all }.groupBy { it.key }.forEach { (key, l) -> assertTrue("$k $key", l.mapNotNull { it.name?.en }.distinct().size <= 1) }
        How.of(k).flatMap { h -> c.wanted(k, h, "dhaka").all }.forEach { assertEquals(it.term, c.termOf(it.key)?.id) }
    }
    @Test fun hillDistrictsAreNeverJudged() = everyCase.filter { it.third == Area.HILL }.forEach { (k, h, a) -> val w = c.wanted(k, h, a); assertTrue(w.needed.isEmpty()); assertFalse(w.covered) }
    @Test fun rajukPapersOnlyInTheRajukArea() {
        assertTrue(c.wanted("house", "bought", "dhaka").needed.any { it.term == "occupancy" })
        assertTrue(c.wanted("house", "bought", "other").all.none { it.term == "occupancy" })
        val w = c.wanted("house", "bought", "unsure"); assertTrue(w.good.any { it.term == "occupancy" }); assertTrue(w.needed.none { it.term == "occupancy" })
    }
    @Test fun aRentedShopNeedsNoDeed() { val w = c.wanted("dokan", "rented", "other"); assertTrue(w.needed.none { it.term == "saledeed" }); assertTrue(w.needed.none { it.term == "advance" }) }
    /** Heirs may hold land together: a partition deed is never "missing". */
    @Test fun partitionIsNotNeededForHeirs() { val w = c.wanted("land", "inherited", "other"); assertTrue(w.needed.none { it.term == "partition" }); assertTrue(w.good.any { it.term == "partition" }) }
    @Test fun everyFactHasASource() { c.terms.forEach { assertTrue(it.id, it.sources.isNotEmpty()); LocalDate.parse(it.checked) }; c.deadlines.forEach { assertTrue(it.id, it.sources.all { s -> s.url.startsWith("http") } && it.sources.isNotEmpty()) } }
    @Test fun landTaxIsDueOnThe30thOfJune() { val d = c.deadlines.single { it.type == "yearly" }; assertEquals(6 to 30, d.month to d.day); assertEquals(LocalDate.of(2027, 6, 30), Deadlines.nextYearly(6, 30, LocalDate.of(2026, 12, 30))); assertEquals(LocalDate.of(2026, 6, 30), Deadlines.nextYearly(6, 30, LocalDate.of(2026, 6, 30))) }
    @Test fun deadlinesCount() {
        assertEquals(LocalDate.of(2027, 2, 28), Deadlines.after(LocalDate.of(2026, 11, 30), 3, "months"))
        assertEquals(LocalDate.of(2027, 1, 3), Deadlines.after(LocalDate.of(2026, 12, 31), 1, "workdays")) // Thursday to Sunday
    }
    @Test fun searchFindsBothKindsOfBanglaLetters() { val t = c["khatian"]!!; assertTrue(t.matches("খতিয়ান")); assertTrue(t.matches("খতি\u09DFান")); assertTrue(t.matches("KHATIAN")); assertFalse(t.matches("zzz")) }
    @Test fun rulesReachThePaperTheyAreAbout() { assertTrue(c.rulesFor("saledeed", "land", "bought", "other").any { it.id == "registerdeed" }); assertTrue(c.rulesFor("dakhila", "land", "bought", "other").any { it.id == "landtax" }); assertTrue(c.rulesFor("landtax", "land", "bought", "hill").isEmpty()) }
    @Test fun landUnitsAreNotGuessed() {
        assertEquals("33", LandUnit.toShotok("১", "bigha", emptyMap())!!.shotok.stripTrailingZeros().toPlainString())
        assertEquals("19.8", LandUnit.toShotok("12", "katha", emptyMap())!!.shotok.stripTrailingZeros().toPlainString())
        assertNull(LandUnit.toShotok("1", "kani", emptyMap())); assertNull(LandUnit.toShotok("1", "ana", emptyMap()))
        val r = LandUnit.toShotok("2", "kani", mapOf("kani" to "৪০"))!!; assertTrue(r.local); assertEquals("80", r.shotok.stripTrailingZeros().toPlainString())
        assertNull(LandUnit.toShotok("১২ শতক", "katha", emptyMap()))
    }

    private val fonts = java.io.File("src/main/res/font").listFiles()!!.filter { it.extension == "ttf" }.associate { it.name to java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, it).deriveFont(1000f) }

    @Test fun everyLetterIsInEveryFont() {
        val text = java.io.File("../tools/strings.txt").readText() + java.io.File("src/main/assets/content").listFiles()!!.joinToString("") { it.readText() } + "০১২৩৪৫৬৭৮৯৳।"
        val signs = text.toSet().filter { it.code > 32 && !it.isSurrogate() }
        assertTrue(fonts.size >= 4)
        for ((name, f) in fonts) assertEquals(name, emptyList<Char>(), signs.filterNot(f::canDisplay))
    }

    /** An earlier font drew ১ much smaller than the other numbers, so "১১ জানুয়ারি" looked broken. ০ and ৩ are low letters in Bangla. */
    @Test fun numbersAreEquallyTall() {
        val c = java.awt.font.FontRenderContext(null, true, true)
        for ((name, f) in fonts) { fun tall(d: Char) = f.createGlyphVector(c, d.toString()).visualBounds.height
            for (d in "১২৫৬৭৮৯") assertTrue("$name: $d", tall(d) >= 0.9 * tall('৪')); for (d in "০৩") assertTrue("$name: $d", tall(d) >= 0.7 * tall('৪')) }
    }
}
