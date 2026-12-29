package io.github.iammhador.jomirkagoj.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate

const val SOON_DAYS = 30
fun daysLeft(due: LocalDate, today: LocalDate): Int = (due.toEpochDay() - today.toEpochDay()).toInt()

object Kind { const val LAND = "land"; const val HOUSE = "house"; const val FLAT = "flat"; const val DOKAN = "dokan"; val ALL = listOf(LAND, HOUSE, FLAT, DOKAN) }
object How {
    val GOT = listOf("bought", "inherited", "gift", "exchange", "govt", "unknown")
    val HOLD = listOf("owned", "rented", "possession", "public", "unknown")
    fun of(kind: String) = if (kind == Kind.DOKAN) HOLD else GOT
}
/** Where the property is. Only what changes the rules is asked. */
object Area { const val DHAKA = "dhaka"; const val SYLHET = "sylhet"; const val HILL = "hill"; const val OTHER = "other"; const val UNSURE = "unsure"; val ALL = listOf(DHAKA, SYLHET, HILL, OTHER, UNSURE) }

object State { const val HAVE = "have"; const val NONE = "none"; const val NA = "na"; const val UNSURE = "unsure"; val ALL = listOf(HAVE, NONE, NA, UNSURE) }

/** Bangla or Western digits, in and out. Month names are our own, so every phone shows the same text. */
class Say(val lang: String) {
    val bn get() = lang != "en"
    fun digits(s: String) = if (bn) s.map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("") else s
    fun number(n: Int) = digits(n.toString())
    fun date(d: LocalDate) = digits("${d.dayOfMonth} ${(if (bn) MONTHS_BN else MONTHS_EN)[d.monthValue - 1]} ${d.year}")
    fun plain(n: BigDecimal) = digits(n.stripTrailingZeros().toPlainString())
    companion object {
        val MONTHS_BN = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")
        val MONTHS_EN = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        fun western(s: String) = s.map { if (it in '০'..'৯') '0' + (it - '০') else it }.joinToString("")
    }
}

/**
 * Land amounts. The figure on the paper is always kept as written. Shotok is worked out only from
 * fixed units, or from a local size the family typed in. Local units are never guessed.
 */
object LandUnit {
    val ALL = listOf("shotok", "acre", "bigha", "katha", "kani", "ganda", "kedar", "ana", "other")
    /** Legal standard: Land Reform Act 2023 s2(9), 1 bigha = 33 shotok; 20 katha = 1 bigha. */
    private val STANDARD = mapOf("shotok" to BigDecimal.ONE, "acre" to BigDecimal(100), "bigha" to BigDecimal(33), "katha" to BigDecimal("1.65"))
    val LOCAL = listOf("bigha", "katha", "kani", "ganda", "kedar")
    class Result(val shotok: BigDecimal, val perUnit: BigDecimal, val local: Boolean)

    fun amount(text: String): BigDecimal? = Say.western(text).replace(",", "").trim().toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO && it < BigDecimal(1_000_000) }
    fun toShotok(text: String, unit: String, localSizes: Map<String, String>): Result? {
        val n = amount(text) ?: return null
        val local = if (unit in LOCAL) localSizes[unit]?.let(::amount) else null
        val per = local ?: STANDARD[unit] ?: return null
        return Result(n.multiply(per).setScale(3, RoundingMode.HALF_UP), per, local != null)
    }
}

object Deadlines {
    /** Bangladesh office days are Sunday to Thursday. Public holidays are not counted here, so the answer can only be early, never late. */
    fun after(from: LocalDate, amount: Int, unit: String): LocalDate = when (unit) {
        "months" -> from.plusMonths(amount.toLong())
        "workdays" -> { var d = from; var left = amount; while (left > 0) { d = d.plusDays(1); if (d.dayOfWeek != DayOfWeek.FRIDAY && d.dayOfWeek != DayOfWeek.SATURDAY) left-- }; d }
        else -> from.plusDays(amount.toLong())
    }
    fun nextYearly(month: Int, day: Int, today: LocalDate): LocalDate = LocalDate.of(today.year, month, day).let { if (it < today) it.plusYears(1) else it }
}
