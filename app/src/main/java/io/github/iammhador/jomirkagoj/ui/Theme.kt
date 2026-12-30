package io.github.iammhador.jomirkagoj.ui

import android.provider.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import io.github.iammhador.jomirkagoj.R
import io.github.iammhador.jomirkagoj.domain.Say

object Ink {
    val paper = Color(0xFFF3FAF1); val card = Color.White; val soft = Color(0xFFE3F3DE); val text = Color(0xFF17302A); val quiet = Color(0xFF4B625A)
    val green = Color(0xFF1E8A54); val dark = Color(0xFF0E5A3C); val sun = Color(0xFFFFC22E); val red = Color(0xFFB93517); val redText = Color(0xFFA02C10)
    val sky = Color(0xFFBFE8F7); val blue = Color(0xFF1F5FA8); val line = Color(0xFFC4D6C9)
    /** The edge of something to tap: 3 to 1 against white and paper. */
    val edge = Color(0xFF7F978B)
    /** Softer than the main button, but not as pale as a notice. */
    val button = Color(0xFFCFEBC8); val buttonEdge = Color(0xFF9CC79A)
    fun soft(name: String?) = when (name) { "red" -> Color(0xFFFFD9CC); "blue" -> Color(0xFFCFE4FB); "purple" -> Color(0xFFE4D6F3); "yellow" -> Color(0xFFFFE7A6); else -> Color(0xFFD3F0CC) }
    /** Deep enough for white text. */
    fun deep(name: String?) = when (name) { "red" -> Color(0xFFA9341A); "blue" -> blue; "purple" -> Color(0xFF6B3A9A); "yellow" -> Color(0xFF80540A); else -> dark }
    fun kind(k: String) = when (k) { "house" -> Color(0xFFFFE6D2); "dokan" -> Color(0xFFD5EEE8); "flat" -> Color(0xFFE4D6F3); else -> sky }
}

val Baloo = FontFamily(Font(R.font.baloo_bold, FontWeight.Bold), Font(R.font.baloo_extrabold, FontWeight.ExtraBold))
val Body = FontFamily(Font(R.font.noto_regular, FontWeight.Normal), Font(R.font.noto_semibold, FontWeight.SemiBold), Font(R.font.noto_bold, FontWeight.Bold))

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val colours = lightColorScheme(
        primary = Ink.dark, onPrimary = Color.White, primaryContainer = Ink.soft, onPrimaryContainer = Ink.text,
        secondary = Ink.text, onSecondary = Color.White, secondaryContainer = Ink.soft, onSecondaryContainer = Ink.text,
        background = Ink.paper, onBackground = Ink.text, surface = Ink.paper, onSurface = Ink.text, surfaceVariant = Ink.soft, onSurfaceVariant = Ink.quiet,
        surfaceContainer = Ink.card, surfaceContainerHigh = Ink.card, surfaceContainerHighest = Ink.soft, surfaceContainerLow = Ink.card, surfaceTint = Ink.card,
        outline = Color(0xFF6E857B), outlineVariant = Ink.line, error = Ink.red,
    )
    // Bangla vowel signs reach far above and below the letters, so lines are kept loose.
    fun t(family: FontFamily, w: FontWeight, size: Int, line: Int) = TextStyle(fontFamily = family, fontWeight = w, fontSize = size.sp, lineHeight = line.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    fun big(size: Int, line: Int, w: FontWeight = FontWeight.ExtraBold) = t(Baloo, w, size, line).copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)
    MaterialTheme(colours, typography = Typography(
        displayLarge = big(46, 58), displayMedium = big(40, 50), displaySmall = big(34, 44), headlineLarge = big(30, 40), headlineMedium = big(27, 36), headlineSmall = big(23, 31),
        titleLarge = big(21, 29), titleMedium = big(19, 26, FontWeight.Bold), titleSmall = big(17, 24, FontWeight.Bold),
        bodyLarge = t(Body, FontWeight.Normal, 18, 28), bodyMedium = t(Body, FontWeight.Normal, 16, 24), bodySmall = t(Body, FontWeight.Normal, 15, 22),
        labelLarge = t(Baloo, FontWeight.Bold, 17, 24), labelMedium = t(Body, FontWeight.SemiBold, 14, 20), labelSmall = t(Body, FontWeight.SemiBold, 13, 18),
    )) { CompositionLocalProvider(LocalContentColor provides Ink.text, content = content) }
}

/** Follows the phone's "remove animations" setting. */
@Composable
fun rememberMoving(): Boolean {
    val c = LocalContext.current
    return remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } > 0f
}

private var dark = 0
/** Light icons in the status bar while something dark is behind them. */
@Composable
fun DarkBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) {
        val w = (view.context as? android.app.Activity)?.window ?: return@DisposableEffect onDispose { }
        val bars = androidx.core.view.WindowCompat.getInsetsController(w, view)
        // Counted, because the next dark page appears before the last one is gone.
        dark++; bars.isAppearanceLightStatusBars = false
        onDispose { if (--dark == 0) bars.isAppearanceLightStatusBars = true }
    }
}

@Composable
fun rememberSay(): Say { val l = LocalConfiguration.current.locales[0].language; return remember(l) { Say(if (l == "en") "en" else "bn") } }

private val pics = mapOf(
    "deed" to R.drawable.pic_deed, "khatian" to R.drawable.pic_khatian, "namjari" to R.drawable.pic_namjari, "dakhila" to R.drawable.pic_dakhila, "map" to R.drawable.pic_map, "heir" to R.drawable.pic_heir,
    "share" to R.drawable.pic_share, "old" to R.drawable.pic_old, "gift" to R.drawable.pic_gift, "trade" to R.drawable.pic_trade, "rent" to R.drawable.pic_rent, "holding" to R.drawable.pic_holding,
    "plan" to R.drawable.pic_plan, "flat" to R.drawable.pic_flat, "bayna" to R.drawable.pic_bayna, "buy" to R.drawable.pic_buy, "exchange" to R.drawable.pic_exchange, "govt" to R.drawable.pic_govt,
    "advance" to R.drawable.pic_advance, "rentreceipt" to R.drawable.pic_rentreceipt, "power" to R.drawable.pic_power, "occupancy" to R.drawable.pic_occupancy, "handover" to R.drawable.pic_handover,
    "allot" to R.drawable.pic_allot, "dcr" to R.drawable.pic_dcr, "death" to R.drawable.pic_death, "bill" to R.drawable.pic_bill, "settlement" to R.drawable.pic_settlement, "possession" to R.drawable.pic_possession,
    "court" to R.drawable.pic_court, "receipts" to R.drawable.pic_receipts, "measure" to R.drawable.pic_measure, "survey" to R.drawable.pic_survey, "khas" to R.drawable.pic_khas, "fire" to R.drawable.pic_fire,
    "mouza" to R.drawable.pic_mouza, "idcard" to R.drawable.pic_idcard, "camera" to R.drawable.pic_camera, "family" to R.drawable.pic_family, "sign" to R.drawable.pic_sign,
    "house" to R.drawable.pic_house, "shop" to R.drawable.pic_shop, "land" to R.drawable.pic_land,
    "cskhatian" to R.drawable.pic_cskhatian, "sakhatian" to R.drawable.pic_sakhatian, "rskhatian" to R.drawable.pic_rskhatian, "bskhatian" to R.drawable.pic_bskhatian, "citykhatian" to R.drawable.pic_citykhatian,
    "saledeed" to R.drawable.pic_saledeed, "correctiondeed" to R.drawable.pic_correctiondeed, "certcopy" to R.drawable.pic_certcopy, "titlecopy" to R.drawable.pic_titlecopy, "heba" to R.drawable.pic_heba,
    "hebadeclaration" to R.drawable.pic_hebadeclaration, "giftdeclaration" to R.drawable.pic_giftdeclaration, "giftdeed" to R.drawable.pic_giftdeed, "hebabilewaz" to R.drawable.pic_hebabilewaz, "partition" to R.drawable.pic_partition,
    "undivided" to R.drawable.pic_undivided, "sharelist" to R.drawable.pic_sharelist, "diara" to R.drawable.pic_diara, "bds" to R.drawable.pic_bds, "draftkhatian" to R.drawable.pic_draftkhatian,
    "landtax" to R.drawable.pic_landtax, "waiverreceipt" to R.drawable.pic_waiverreceipt, "successioncert" to R.drawable.pic_successioncert, "preemption" to R.drawable.pic_preemption, "courtdecree" to R.drawable.pic_courtdecree,
    "shoppossession" to R.drawable.pic_shoppossession, "marketagreement" to R.drawable.pic_marketagreement, "transferconsent" to R.drawable.pic_transferconsent, "holdingtax" to R.drawable.pic_holdingtax, "holdingnamjari" to R.drawable.pic_holdingnamjari,
    "namjarikhatian" to R.drawable.pic_namjarikhatian, "jl" to R.drawable.pic_jl, "dag" to R.drawable.pic_dag, "kabuliyat" to R.drawable.pic_kabuliyat, "salami" to R.drawable.pic_salami,
    "advancereceipt" to R.drawable.pic_advancereceipt, "shortrentagreement" to R.drawable.pic_shortrentagreement, "associationreceipts" to R.drawable.pic_associationreceipts, "restore" to R.drawable.pic_restore, "noreminder" to R.drawable.pic_noreminder)
fun picture(id: String?) = pics[id] ?: R.drawable.pic_unknown
fun world(kind: String) = when (kind) { "house" -> R.drawable.world_house; "flat" -> R.drawable.world_flat; "dokan" -> R.drawable.world_shop; else -> R.drawable.world_land }
val kindNames = mapOf("land" to R.string.kind_land, "house" to R.string.kind_house, "flat" to R.string.kind_flat, "dokan" to R.string.kind_dokan)
val howNames = mapOf("bought" to R.string.how_bought, "inherited" to R.string.how_inherited, "gift" to R.string.how_gift, "exchange" to R.string.how_exchange, "govt" to R.string.how_govt, "unknown" to R.string.how_unknown,
    "owned" to R.string.how_owned, "rented" to R.string.how_rented, "possession" to R.string.how_possession, "public" to R.string.how_public)
val howPics = mapOf("bought" to "buy", "inherited" to "heir", "gift" to "gift", "exchange" to "exchange", "govt" to "govt", "owned" to "deed", "rented" to "rent", "possession" to "shoppossession", "public" to "allot")
/** The middle of the sentence "এই জমি আমি … পেয়েছি". */
val howWords = mapOf("bought" to R.string.say_bought, "inherited" to R.string.say_inherited, "gift" to R.string.say_gift, "exchange" to R.string.say_exchange, "govt" to R.string.say_govt, "unknown" to R.string.say_unknown,
    "owned" to R.string.say_owned, "rented" to R.string.say_rented, "possession" to R.string.say_possession, "public" to R.string.say_public)
val areaNames = mapOf("dhaka" to R.string.area_dhaka, "sylhet" to R.string.area_sylhet, "hill" to R.string.area_hill, "other" to R.string.area_other, "unsure" to R.string.area_unsure)
val stateNames = mapOf("have" to R.string.state_have, "none" to R.string.state_none, "na" to R.string.state_na, "unsure" to R.string.state_unsure)
val unitNames = mapOf("shotok" to R.string.unit_shotok, "acre" to R.string.unit_acre, "bigha" to R.string.unit_bigha, "katha" to R.string.unit_katha, "kani" to R.string.unit_kani, "ganda" to R.string.unit_ganda,
    "kedar" to R.string.unit_kedar, "ana" to R.string.unit_ana, "other" to R.string.unit_other)
val fieldNames = mapOf("deedNo" to R.string.f_deedNo, "year" to R.string.f_year, "office" to R.string.f_office, "mouza" to R.string.f_mouza, "jl" to R.string.f_jl, "dag" to R.string.f_dag,
    "khatianNo" to R.string.f_khatianNo, "amount" to R.string.f_amount, "holdingNo" to R.string.f_holdingNo, "licenceNo" to R.string.f_licenceNo)
