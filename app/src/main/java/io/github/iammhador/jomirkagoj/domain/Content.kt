package io.github.iammhador.jomirkagoj.domain

import org.json.JSONArray
import org.json.JSONObject

data class Txt(val bn: String, val en: String) { fun say(lang: String) = if (lang == "en") en else bn }
data class Source(val name: String, val url: String)
data class Term(
    val id: String, val pic: String, val colour: String, val name: Txt, val see: Txt, val search: List<String>, val paper: Boolean, val fields: List<String>,
    val what: Txt, val notShow: Txt?, val where: Txt?, val fee: Txt?, val lost: Txt?, val note: Txt?,
    val sources: List<Source>, val checked: String, val grade: String, val reviewed: Boolean,
) {
    fun matches(q: String): Boolean { val s = same(q.trim()); return s.isEmpty() || (listOf(name.bn, name.en, see.bn, see.en) + search).any { same(it).contains(s, true) } }
    /** Bangla য় can be stored in two ways. Both must be found. */
    private fun same(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFC)
}
/**
 * [key] is saved with the family's paper, so it must never change its meaning: the last owner's khatian and an old
 * khatian of the area have the same term but different keys. Never rename a key after a release.
 */
data class Item(val term: String, val whenIs: String, val name: Txt?, val note: Txt?, val key: String = term)
data class PaperList(val kind: String, val how: String, val needed: List<Item>, val good: List<Item>, val note: Txt?, val weak: Boolean)
data class Deadline(
    val id: String, val term: String?, val name: Txt, val type: String, val month: Int, val day: Int, val amount: Int, val unit: String, val from: Txt?,
    val kinds: List<String>, val hows: List<String>, val lawyer: Boolean, val notHill: Boolean, val text: Txt, val sources: List<Source>, val checked: String, val grade: String,
) {
    fun fits(kind: String, how: String, area: String) = kind in kinds && ("*" in hows || how in hows) && !(notHill && area == Area.HILL)
}
/** What one property should have. [covered] is false in the three hill districts, where separate rules apply. */
data class Wanted(val needed: List<Item>, val good: List<Item>, val notes: List<Txt>, val weak: Boolean, val covered: Boolean) { val all get() = needed + good }

/** The rules are data files, so a lawyer or reader can check them without reading code. */
class Content(terms: String, lists: String, deadlines: String) {
    val terms: List<Term> = JSONObject(terms).getJSONArray("terms").objects { o ->
        Term(o.getString("id"), o.getString("pic"), o.getString("colour"), o.txt("name")!!, o.txt("see")!!, o.optJSONArray("search").strings(), o.getBoolean("paper"), o.optJSONArray("fields").strings(),
            o.txt("what")!!, o.txt("notShow"), o.txt("where"), o.txt("fee"), o.txt("lost"), o.txt("note"), o.sources(), o.getString("checked"), o.getString("grade"), o.getBoolean("reviewed"))
    }
    private val byId = this.terms.associateBy { it.id }
    operator fun get(id: String?): Term? = byId[id]
    val lists: List<PaperList> = JSONObject(lists).getJSONArray("lists").objects { o ->
        PaperList(o.getString("kind"), o.getString("how"), o.items("needed"), o.items("good"), o.txt("note"), o.optBoolean("weak"))
    }
    val deadlines: List<Deadline> = JSONObject(deadlines).getJSONArray("deadlines").objects { o ->
        Deadline(o.getString("id"), if (o.isNull("term")) null else o.getString("term"), o.txt("name")!!, o.getString("type"), o.optInt("month"), o.optInt("day"), o.optInt("amount"), o.optString("unit"), o.txt("from"),
            o.getJSONArray("kinds").strings(), o.getJSONArray("hows").strings(), o.optBoolean("lawyer"), o.optBoolean("notHill"), o.txt("text")!!, o.sources(), o.getString("checked"), o.getString("grade"))
    }

    fun wanted(kind: String, how: String, area: String): Wanted {
        fun one(k: String, h: String) = lists.firstOrNull { it.kind == k && it.how == h }
        val parts = when (kind) {
            Kind.HOUSE -> listOfNotNull(one(Kind.LAND, how) ?: one(Kind.LAND, "unknown"), one(kind, "*"), one(kind, how))
            Kind.FLAT -> listOfNotNull(one(kind, "*"), one(kind, how))
            else -> listOfNotNull(one(kind, how) ?: one(kind, "unknown"))
        }
        var needed = parts.flatMap { it.needed }; var good = parts.flatMap { it.good }
        // A rule of the RAJUK area is only a hint where the area is not known, and is left out elsewhere.
        if (area != Area.DHAKA) {
            val local = needed.filter { it.whenIs == "rajuk" }
            needed = needed - local.toSet(); good = good.filter { it.whenIs != "rajuk" || area == Area.UNSURE }
            if (area == Area.UNSURE) good = local + good
        }
        val covered = area != Area.HILL
        if (!covered) { good = needed + good; needed = emptyList() }
        val seen = mutableMapOf<String, Int>()
        val names = mutableSetOf<Pair<String, Txt?>>()
        fun keyed(l: List<Item>) = l.filter { names.add(it.term to it.name) }.map { i -> val n = (seen[i.key] ?: 0) + 1; seen[i.key] = n; if (n == 1) i else i.copy(key = "${i.key}~$n") }
        return Wanted(keyed(needed), keyed(good), parts.mapNotNull { it.note }, parts.any { it.weak }, covered)
    }
    /** Rules that belong on a paper's own page. A rule for any deed also belongs to a sale deed or gift deed. */
    fun rulesFor(term: String?, kind: String, how: String, area: String): List<Deadline> {
        val near = when (term) { null -> return emptyList(); in DEEDS -> setOf(term, "deed"); "namjarikhatian" -> setOf(term, "namjari"); "dakhila" -> setOf(term, "landtax"); else -> setOf(term) }
        return deadlines.filter { it.term in near && it.fits(kind, how, area) }
    }
    /** The term behind a saved key such as "khatian-last" or "khatian~2". */
    fun termOf(key: String): Term? = this[key.substringBefore('~').substringBefore('-')]
    fun itemName(i: Item, lang: String) = (i.name ?: byId[i.term]?.name)?.say(lang) ?: i.term

    private companion object {
        val DEEDS = setOf("saledeed", "giftdeed", "exchangedeed", "partition", "hebadeclaration", "giftdeclaration", "hebabilewaz")
        fun <R> JSONArray.objects(f: (JSONObject) -> R) = (0 until length()).map { f(getJSONObject(it)) }
        fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
        fun JSONObject.txt(k: String): Txt? = optJSONObject(k)?.let { Txt(it.getString("bn"), it.getString("en")) }
        fun JSONObject.sources() = (optJSONArray("sources") ?: JSONArray()).objects { Source(it.getString("name"), it.getString("url")) }
        fun JSONObject.items(k: String) = (optJSONArray(k) ?: JSONArray()).objects { Item(it.getString("term"), it.optString("when", "always"), it.txt("name"), it.txt("note"), it.optString("key").ifEmpty { it.getString("term") }) }
    }
}
