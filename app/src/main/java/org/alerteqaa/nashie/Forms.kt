package org.alerteqaa.nashie

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlinx.coroutines.launch

/* A form as the server describes it: short ones on one sheet, long ones a part at a time. */

/** The parts of a form, in their order; one unnamed part when it has none. */
fun formParts(fields: List<JsonObject>): List<Pair<String?, List<JsonObject>>> = fields.groupBy { it.s("step") }.toList()
/** Whether a field is asked for, given what was answered so far. */
fun asked(field: JsonObject, values: Map<String, Any?>): Boolean { val rule = field.o("when") ?: return true; val now = values[rule.s("key")]; val want = rule.get("value").asJsonPrimitive; return if (want.isBoolean) now == want.asBoolean else now == want.asString }
/** What still keeps a part from being finished; null when nothing does. */
fun lacking(fields: List<JsonObject>, values: Map<String, Any?>): String? = fields.firstOrNull { f ->
    val value = values[f.s("key")]
    asked(f, values) && (f.b("required") && when (value) { is String -> value.isBlank(); is Set<*> -> value.isEmpty(); is Boolean -> !value; else -> value == null }
        || value is String && value.isNotBlank() && when (f.s("kind")) { "phone" -> !Regex("07[789]\\d{7}").matches(latinDigits(value).trim()); "number" -> latinDigits(value).trim().toDoubleOrNull().let { n -> n == null || f.d("max")?.let { n > it } == true }; else -> false })
}?.s("label")
/** What was entered, as the server takes it: numbers as numbers, telephones in Latin digits. */
fun formValues(fields: List<JsonObject>, values: Map<String, Any?>): Map<String, Any?> = fields.associate { f ->
    val key = f.s("key")!!; val value = values[key]
    key to when {
        !asked(f, values) -> if (value is Boolean) false else if (value is Set<*>) emptySet<String>() else ""
        value is String && (f.s("kind") == "number" || f.b("number")) -> latinDigits(value).trim().toDoubleOrNull()?.let { if (it % 1 == 0.0) it.toInt() else it } ?: value
        value is String && f.s("kind") == "phone" -> latinDigits(value).trim()
        value is String -> value.trim()
        else -> value
    }
}
fun latinDigits(text: String) = text.map { c -> val at = "٠١٢٣٤٥٦٧٨٩".indexOf(c); if (at >= 0) '0' + at else c }.joinToString("")

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FormSheet(open: MutableState<JsonObject?>, onSubmit: suspend (JsonObject, Map<String, Any?>) -> String?) {
    val action = open.value ?: return
    val p = LocalPalette.current
    val fields = remember(action) { action.a("fields") }
    val parts = remember(action) { formParts(fields) }
    val values = remember(action) { mutableStateMapOf<String, Any?>().apply { fields.forEach { f -> put(f.s("key")!!, when (f.s("kind")) { "multi" -> f.strings("value").toSet(); "toggle" -> f.b("value"); else -> f.s("value") ?: "" }) } } }
    // The sheet stays, with everything written in it, until the server has accepted it.
    val scope = rememberCoroutineScope()
    var busy by remember(action) { mutableStateOf(false) }
    var refused by remember(action) { mutableStateOf<String?>(null) }
    var part by remember(action) { mutableIntStateOf(0) }
    var told by remember(action) { mutableStateOf(false) }
    var leaving by remember(action) { mutableStateOf(false) }
    val last = part == parts.lastIndex
    val missing = lacking(parts[part].second, values)
    val long = parts.size > 1
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !busy && (!long || part == 0) })
    // While it is on its way it is not closed: what became of it could not be said.
    ModalBottomSheet({ if (busy) Unit else if (long && part > 0) leaving = true else open.value = null }, sheetState = sheet, containerColor = p.paper) {
        BackHandler(long && part > 0) { part--; told = false }
        if (leaving) AlertDialog({ leaving = false }, title = { Text("ترك الطلب؟", style = MaterialTheme.typography.titleMedium) }, text = { Text("يضيع ما كتبته في هذه الخطوات.") }, confirmButton = { TextButton({ leaving = false; open.value = null }) { Text("اتركه") } }, dismissButton = { TextButton({ leaving = false }) { Text("أكمل") } })
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState(), enabled = true).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(action.s("title") ?: "", style = MaterialTheme.typography.headlineSmall, color = p.head)
            if (long) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { parts.indices.forEach { Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (it < part) p.green else if (it == part) p.accent else p.accentSoft)) } }
                Text("${(part + 1).ar()} من ${parts.size.ar()} · ${parts[part].first ?: ""}", style = MaterialTheme.typography.titleSmall, color = p.greenInk)
            }
            if (part == 0) action.s("sub")?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = p.muted) }
            AnimatedContent(part, label = "part", transitionSpec = { val side = if (targetState > initialState) -1 else 1; (slideInHorizontally(tween(240)) { side * it / 5 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(180)) { -side * it / 7 } + fadeOut(tween(120))) }) { shown ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { parts[shown].second.forEach { f -> AnimatedVisibility(asked(f, values)) { FormField(f, values) } } }
            }
            if (told && missing != null) Notice("أكمل: $missing")
            refused?.let { Notice(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (part > 0) BrandButton("السابق", Modifier.weight(0.6f), style = "ghost", enabled = !busy) { part--; told = false }
                // Two quick touches would pass over a part no one has seen, or send it twice.
                val onward = once {
                    if (busy) Unit
                    else if (missing != null) told = true
                    else if (!last) { part++; told = false }
                    else { busy = true; refused = null; scope.launch { refused = onSubmit(action, formValues(fields, values)); busy = false; if (refused == null) open.value = null } }
                }
                BrandButton(if (busy) "لحظة…" else if (last) action.s("submitLabel") ?: "احفظ" else "التالي", Modifier.weight(1f), enabled = !busy, onClick = onward)
            }
        }
    }
}
@Composable private fun Notice(text: String) { val p = LocalPalette.current; Text(text, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.accentSoft).padding(12.dp), style = MaterialTheme.typography.titleSmall, color = p.accent) }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FormField(f: JsonObject, values: MutableMap<String, Any?>) {
    val p = LocalPalette.current; val key = f.s("key")!!; val label = f.s("label") ?: ""; val options = f.a("options")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (f.s("kind")) {
            // A few are seen at once; many are a list to search.
            "choice" -> if (options.size > 8) PickField(label, options, setOf(values[key] as? String ?: ""), many = false) { values[key] = it.firstOrNull() ?: "" }
                else { Text(label, style = MaterialTheme.typography.titleSmall, color = p.head); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { o -> Chip(o.s("label") ?: "", values[key] == o.s("value")) { values[key] = o.s("value") } } } }
            "multi" -> { @Suppress("UNCHECKED_CAST") val set = values[key] as? Set<String> ?: emptySet()
                if (options.size > 8) PickField(label, options, set, many = true) { values[key] = it }
                else { Text(label, style = MaterialTheme.typography.titleSmall, color = p.head); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { o -> val value = o.s("value")!!; Chip(o.s("label") ?: "", value in set) { values[key] = if (value in set) set - value else set + value } } } } }
            "toggle" -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card).pressable { values[key] = values[key] != true }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f).padding(end = 10.dp), color = p.head, style = MaterialTheme.typography.titleSmall); Switch(values[key] == true, { values[key] = it }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.greenStrong, checkedThumbColor = androidx.compose.ui.graphics.Color.White)) }
            "date" -> DateField(label, values[key] as? String ?: "") { values[key] = it }
            "time" -> TimeField(label, values[key] as? String ?: "") { values[key] = it }
            else -> Field(values[key] as? String ?: "", { values[key] = it }, label, when (f.s("kind")) { "number" -> KeyboardType.Number; "phone" -> KeyboardType.Phone; "password" -> KeyboardType.Password; else -> KeyboardType.Text }, secret = f.s("kind") == "password", singleLine = f.s("kind") != "multiline", placeholder = f.s("placeholder"))
        }
        f.s("hint")?.let { Text(it, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = p.muted) }
    }
}

/** What was chosen from a long list, and the list itself to search. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun PickField(label: String, options: List<JsonObject>, chosen: Set<String>, many: Boolean, onChange: (Set<String>) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val said = options.filter { it.s("value") in chosen }.mapNotNull { it.s("label") }.joinToString("، ")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card).border(1.dp, p.line, RoundedCornerShape(16.dp)).pressable { open = true }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, color = p.muted, style = MaterialTheme.typography.bodySmall); Text(said.ifEmpty { "اختر" }, color = if (said.isEmpty()) p.accent else p.head, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Icon(Icons.Filled.ArrowDropDown, null, tint = p.accent)
    }
    if (open) ModalBottomSheet({ open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.paper) {
        var query by remember { mutableStateOf("") }
        val found = options.filter { plainArabic(it.s("label") ?: "").contains(plainArabic(query.trim())) }
        Column(Modifier.fillMaxHeight(0.8f).imePadding().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, color = p.head, style = MaterialTheme.typography.titleLarge)
            Field(query, { query = it }, "ابحث")
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(found, key = { it.s("value") ?: "" }) { o ->
                    val value = o.s("value")!!; val on = value in chosen
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) p.accentSoft else p.card).pressable { if (many) onChange(if (on) chosen - value else chosen + value) else { onChange(setOf(value)); open = false } }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(o.s("label") ?: "", Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleSmall); if (on) Icon(Icons.Filled.Check, "مختار", tint = p.accent, modifier = Modifier.size(20.dp)) }
                }
            }
            if (many) BrandButton("تمّ (${chosen.size.ar()})", Modifier.fillMaxWidth().padding(bottom = 16.dp)) { open = false }
        }
    }
}

@Composable private fun Pressed(label: String, value: String, icon: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card).border(1.dp, p.line, RoundedCornerShape(16.dp)).pressable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(iconOf(icon), null, tint = p.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f), color = p.muted, style = MaterialTheme.typography.bodyMedium); Text(value.ifEmpty { "اختر" }, color = if (value.isEmpty()) p.accent else p.head, style = MaterialTheme.typography.titleSmall)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun DateField(label: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val format = remember { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") } }
    val date = runCatching { format.parse(value) }.getOrNull()
    val said = date?.let { java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("ar", "JO")).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(it) } ?: ""
    Pressed(label, said, "calendar") { open = true }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date?.time)
        DatePickerDialog({ open = false }, confirmButton = { TextButton({ state.selectedDateMillis?.let { onChange(format.format(java.util.Date(it))) }; open = false }) { Text("اختر") } }, dismissButton = { TextButton({ open = false }) { Text("تراجع") } }) { DatePicker(state) }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val at = value.split(":").mapNotNull { it.toIntOrNull() }
    Pressed(label, if (at.size == 2) "${at[0].ar()}:${at[1].ar().padStart(2, '٠')}" else "", "clock") { open = true }
    if (open) {
        val state = rememberTimePickerState(at.getOrElse(0) { 17 }, at.getOrElse(1) { 0 }, is24Hour = false)
        AlertDialog({ open = false }, text = { TimePicker(state) }, confirmButton = { TextButton({ onChange("%02d:%02d".format(java.util.Locale.US, state.hour, state.minute)); open = false }) { Text("اختر") } }, dismissButton = { TextButton({ open = false }) { Text("تراجع") } })
    }
}

/** What an answer holds that is shown once: a number, a PIN, a first password. */
@Composable fun RevealDialog(reveal: JsonObject, answer: JsonObject, close: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog({}, title = { Text(reveal.s("title") ?: "", style = MaterialTheme.typography.titleLarge) }, confirmButton = { TextButton(close) { Text("سلّمتُها") } }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            reveal.s("text")?.let { Text(it, color = p.muted, style = MaterialTheme.typography.bodyMedium) }
            reveal.a("items").forEach { item -> answer.s(item.s("key") ?: "")?.takeIf { it.isNotBlank() }?.let { value -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.tint).padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Text(item.s("label") ?: "", Modifier.weight(1f), color = p.muted, style = MaterialTheme.typography.bodyMedium); SelectionContainer { Text(value, color = p.head, style = MaterialTheme.typography.titleLarge) } } } }
        }
    })
}
