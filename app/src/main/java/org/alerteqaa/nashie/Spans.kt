package org.alerteqaa.nashie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject

/** Ayahs in each surah, and the first ayah of each page as surah * 1000 + ayah (the QCF Madani layout, as on the site). */
val AYAH_COUNTS = intArrayOf(7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6)
val PAGE_START = intArrayOf(1001,2001,2006,2017,2025,2030,2038,2049,2058,2062,2070,2077,2084,2089,2094,2102,2106,2113,2120,2127,2135,2142,2146,2154,2164,2170,2177,2182,2187,2191,2197,2203,2211,2216,2220,2225,2231,2234,2238,2246,2249,2253,2257,2260,2265,2270,2275,2282,2283,3001,3010,3016,3023,3030,3038,3046,3053,3062,3071,3078,3084,3092,3101,3109,3116,3122,3133,3141,3149,3154,3158,3166,3174,3181,3187,3195,4001,4007,4012,4015,4020,4024,4027,4034,4038,4045,4052,4060,4066,4075,4080,4087,4092,4095,4102,4106,4114,4122,4128,4135,4141,4148,4155,4163,4171,4176,5003,5006,5010,5014,5018,5024,5032,5037,5042,5046,5051,5058,5065,5071,5077,5083,5090,5096,5104,5109,5114,6001,6009,6019,6028,6036,6045,6053,6060,6069,6074,6082,6091,6095,6102,6111,6119,6125,6132,6138,6143,6147,6152,6158,7001,7012,7023,7031,7038,7044,7052,7058,7068,7074,7082,7088,7096,7105,7121,7131,7138,7144,7150,7156,7160,7164,7171,7179,7188,7196,8001,8009,8017,8026,8034,8041,8046,8053,8062,8070,9001,9007,9014,9021,9027,9032,9037,9041,9048,9055,9062,9069,9073,9080,9087,9094,9100,9107,9112,9118,9123,10001,10007,10015,10021,10026,10034,10043,10054,10062,10071,10079,10089,10098,10107,11006,11013,11020,11029,11038,11046,11054,11063,11072,11082,11089,11098,11109,11118,12005,12015,12023,12031,12038,12044,12053,12064,12070,12079,12087,12096,12104,13001,13006,13014,13019,13029,13035,13043,14006,14011,14019,14025,14034,14043,15001,15016,15032,15052,15071,15091,16007,16015,16027,16035,16043,16055,16065,16073,16080,16088,16094,16103,16111,16119,17001,17008,17018,17028,17039,17050,17059,17067,17076,17087,17097,17105,18005,18016,18021,18028,18035,18046,18054,18062,18075,18084,18098,19001,19012,19026,19039,19052,19065,19077,19096,20013,20038,20052,20065,20077,20088,20099,20114,20126,21001,21011,21025,21036,21045,21058,21073,21082,21091,21102,22001,22006,22016,22024,22031,22039,22047,22056,22065,22073,23001,23018,23028,23043,23060,23075,23090,23105,24001,24011,24021,24028,24032,24037,24044,24054,24059,24062,25003,25012,25021,25033,25044,25056,25068,26001,26020,26040,26061,26084,26112,26137,26160,26184,26207,27001,27014,27023,27036,27045,27056,27064,27077,27089,28006,28014,28022,28029,28036,28044,28051,28060,28071,28078,28085,29007,29015,29024,29031,29039,29046,29053,29064,30006,30016,30025,30033,30042,30051,31001,31012,31020,31029,32001,32012,32021,33001,33007,33016,33023,33031,33036,33044,33051,33055,33063,34001,34008,34015,34023,34032,34040,34049,35004,35012,35019,35031,35039,35045,36013,36028,36041,36055,36071,37001,37025,37052,37077,37103,37127,37154,38001,38017,38027,38043,38062,38084,39006,39011,39022,39032,39041,39048,39057,39068,39075,40008,40017,40026,40034,40041,40050,40059,40067,40078,41001,41012,41021,41030,41039,41047,42001,42011,42016,42023,42032,42045,42052,43011,43023,43034,43048,43061,43074,44001,44019,44040,45001,45014,45023,45033,46006,46015,46021,46029,47001,47012,47020,47030,48001,48010,48016,48024,48029,49005,49012,50001,50016,50036,51007,51031,51052,52015,52032,53001,53027,53045,54007,54028,54050,55017,55041,55068,56017,56051,56077,57004,57012,57019,57025,58001,58007,58012,58022,59004,59010,59017,60001,60006,60012,61006,62001,62009,63005,64001,64010,65001,65006,66001,66008,67001,67013,67027,68016,68043,69009,69035,70011,70040,71011,72001,72014,73001,73020,74018,74048,75020,76006,76026,77020,78001,78031,79016,80001,81001,82001,83007,83035,85001,86001,87016,89001,89024,91001,92015,95001,97001,98008,100010,103001,106001,109001,112001)
fun pageOf(code: Int) = PAGE_START.indexOfLast { it <= code }.coerceAtLeast(0) + 1

/** «الحاقة ١٣–٣٠», «سورة الناس»: as the server names them. */
fun spanName(surah: Int, from: Int, to: Int): String = SURAHS[surah - 1].let { if (from == 1 && to == AYAH_COUNTS[surah - 1]) "سورة $it" else if (from == to) "$it ${from.ar()}" else "$it ${from.ar()}–${to.ar()}" }
/** The ayahs asked for, kept inside the surah and in order; null when a number is missing. */
fun ayahsIn(surah: Int, from: Int?, to: Int?): IntRange? { val last = AYAH_COUNTS[surah - 1]; if (from == null || to == null || from !in 1..last || to !in 1..last || from > to) return null; return from..to }

/** A surah, from which ayah to which, and what it is recited for. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SpanSheet(action: JsonObject, close: () -> Unit, done: (kind: String, surah: Int, ayahs: IntRange) -> Unit) {
    val p = LocalPalette.current
    val kinds = action.a("kinds")
    var kind by remember { mutableStateOf(kinds.firstOrNull()?.s("value") ?: "hifz") }
    var surah by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.paper) {
        Column(Modifier.fillMaxHeight(0.86f).imePadding().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(action.s("title") ?: "", color = p.head, style = MaterialTheme.typography.titleLarge)
            if (surah == 0) {
                Field(query, { query = it }, if (LocalShell.current?.b("girl") == true) "ابحثي عن السورة" else "ابحث عن السورة")
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 30.dp)) {
                    items(SURAHS.indices.filter { plainArabic(SURAHS[it]).contains(plainArabic(query.trim())) }.reversed(), key = { it }) { index ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).pressable { surah = index + 1; from = "1"; to = AYAH_COUNTS[index].toString() }.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(SURAHS[index], Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleMedium); Text("${AYAH_COUNTS[index].ar()} آية", color = p.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).pressable { surah = 0 }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Text("سورة ${SURAHS[surah - 1]}", Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleLarge); Text("غيّرها", color = p.accent, style = MaterialTheme.typography.labelLarge) }
                if (kinds.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { kinds.forEach { k -> Chip(k.s("label") ?: "", kind == k.s("value")) { kind = k.s("value") ?: kind } } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(from, { from = it }, "من آية", KeyboardType.Number, modifier = Modifier.weight(1f)); Field(to, { to = it }, "إلى آية", KeyboardType.Number, modifier = Modifier.weight(1f)) }
                val ayahs = ayahsIn(surah, numberIn(from), numberIn(to))
                Text(if (ayahs == null) "آيات السورة من ١ إلى ${AYAH_COUNTS[surah - 1].ar()}" else spanName(surah, ayahs.first, ayahs.last), color = if (ayahs == null) p.accent else p.greenInk, style = MaterialTheme.typography.titleSmall)
                BrandButton(if (action.s("then") == "recite") "افتح المصحف" else action.s("submitLabel") ?: "احفظ", Modifier.fillMaxWidth(), enabled = ayahs != null) { done(kind, surah, ayahs!!) }
            }
        }
    }
}
/** Hamzas and the closing ha aside, so that a search finds the word however it is written. */
fun plainArabic(text: String) = text.replace(Regex("[أإآ]"), "ا").replace("ة", "ه").replace("ى", "ي")
