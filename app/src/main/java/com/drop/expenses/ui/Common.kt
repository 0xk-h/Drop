package com.drop.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.drop.expenses.data.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMM")
private val MONTH = DateTimeFormatter.ofPattern("LLL")
private val MONTH_YEAR = DateTimeFormatter.ofPattern("LLL yy")
private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy")

fun LocalDate.short(): String = format(DAY)
fun LocalDate.monthLabel(year: Boolean): String = format(if (year) MONTH_YEAR else MONTH)
fun dateOf(at: Long): LocalDate = dateAt(at, ZoneId.systemDefault())

fun dayName(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(if (date.year == today.year) DAY else DAY_YEAR)
}

fun Month.range(): String = "${dateOf(startedAt).short()} – ${endedAt?.let { dateOf(it).short() } ?: "today"}"

fun percent(part: Long, whole: Long): String = when {
    whole <= 0 || part <= 0 -> "0%"
    part * 100 < whole -> "<1%"
    else -> "${Math.round(part * 100.0 / whole)}%"
}

val EDGE = 20.dp

@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.card).padding(18.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Ink.muted)
        if (title != null) Spacer(Modifier.height(14.dp))
        content()
    }
}

/** A large amount that shrinks to fit, with the paise or cents kept quiet. */
@Composable
fun BigMoney(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Ink.text) {
    val cents = Regex("[.,]\\d{2}$").find(text.trimEnd())
    Text(
        buildAnnotatedString {
            if (cents == null) append(text) else {
                append(text.substring(0, cents.range.first))
                withStyle(SpanStyle(fontSize = 0.55.em, color = Ink.muted)) { append(cents.value) }
            }
        },
        modifier, color = color, style = style, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = style.fontSize),
    )
}

@Composable
fun IconTile(category: Category, size: Int = 42) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.32f).dp)).background(category.color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) { Icon(category.icon, null, Modifier.size((size * 0.5f).dp), tint = category.color) }
}

@Composable
fun PersonTile(name: String) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Ink.good.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleSmall, color = Ink.good)
    }
}

/** Icon, two lines of text, and up to two lines of figures. */
@Composable
fun ListRow(
    title: String,
    detail: String,
    amount: String,
    modifier: Modifier = Modifier,
    amountColor: Color = Ink.text,
    tile: (@Composable () -> Unit)? = null,
    under: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tile != null) { tile(); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Ink.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold, color = amountColor)
            under?.invoke()
        }
    }
}

@Composable
fun EntryRow(entry: Entry, money: MoneyFormat, modifier: Modifier = Modifier, date: Boolean = false, onClick: () -> Unit) {
    val kind = when {
        entry.isIncome -> "Received"
        entry.category == null -> "Sorting…"
        else -> Category.of(entry.category).label
    }
    ListRow(
        entry.title,
        if (date) "$kind · ${dayName(dateOf(entry.at))}" else kind,
        (if (entry.isIncome) "+" else "") + money.full(entry.amountMinor),
        Modifier.clickable(onClick = onClick).then(modifier),
        amountColor = if (entry.isIncome) Ink.good else Ink.text,
        tile = { if (entry.isIncome) PersonTile(entry.title) else IconTile(Category.of(entry.category)) },
    )
}

/** An arrow and an amount: green for spending less, red for spending more. */
@Composable
fun Change(minor: Long, money: MoneyFormat, suffix: String = "", style: TextStyle = MaterialTheme.typography.bodySmall) {
    if (minor == 0L) {
        Text("No change$suffix", style = style, color = Ink.muted)
        return
    }
    val more = minor > 0
    val color = if (more) Ink.bad else Ink.good
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (more) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, if (more) "More by" else "Less by",
            Modifier.size(14.dp), tint = color,
        )
        Spacer(Modifier.width(2.dp))
        Text(money.full(kotlin.math.abs(minor)), style = style, color = color, fontWeight = FontWeight.Medium)
        if (suffix.isNotEmpty()) Text(suffix, style = style, color = Ink.muted)
    }
}

@Composable
fun StatTile(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Ink.card).padding(16.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Ink.muted)
        Spacer(Modifier.height(4.dp))
        BigMoney(value, MaterialTheme.typography.headlineSmall)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Ink.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Equal-width choices in one pill. */
@Composable
fun <T> PillTabs(
    options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
    on: Color = Ink.raised, track: Color = Ink.card,
) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(track).padding(4.dp)) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (chosen) on else Color.Transparent)
                    .selectable(chosen, role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelMedium, color = if (chosen) Ink.text else Ink.muted,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center,
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
                )
            }
        }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, category: Category? = null, onClick: () -> Unit) {
    FilterChip(
        selected, onClick, { Text(label, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = category?.let { { Icon(it.icon, null, Modifier.size(18.dp), tint = if (selected) Ink.onAccent else it.color) } },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Ink.raised, labelColor = Ink.text, selectedContainerColor = Ink.accent, selectedLabelColor = Ink.onAccent,
        ),
        border = null,
    )
}

@Composable
fun DropField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: () -> Unit = {},
    isError: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = TextField(
    value, onChange, modifier.fillMaxWidth(),
    label = { Text(label) }, singleLine = true, isError = isError, leadingIcon = leading, trailingIcon = trailing,
    keyboardOptions = keyboard, keyboardActions = KeyboardActions(onDone = { onDone() }),
    shape = RoundedCornerShape(16.dp),
    colors = TextFieldDefaults.colors(
        focusedContainerColor = Ink.raised, unfocusedContainerColor = Ink.raised, errorContainerColor = Ink.raised,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Ink.bad,
    ),
)

@Composable
fun AmountField(value: String, onChange: (String) -> Unit, label: String, onDone: () -> Unit, modifier: Modifier = Modifier) = DropField(
    value, { new -> if (new.length <= 16 && new.all { it.isDigit() || it == '.' || it == ',' }) onChange(new) }, label, modifier,
    KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), onDone,
    isError = value.isNotEmpty() && parseAmount(value) == null,
)

@Composable
fun MainButton(label: String, enabled: Boolean, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(disabledContainerColor = Ink.raised, disabledContentColor = Ink.muted),
) { Text(label, style = MaterialTheme.typography.labelLarge) }

@Composable
fun SalaryDialog(month: Month, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(plainAmount(month.salaryMinor)) }
    val amount = parseAmount(text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = { if (amount != null) { onSave(amount); onDismiss() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fix this month's salary") },
        text = { AmountField(text, { text = it }, "Salary", save, Modifier.focusRequester(focus)) },
        confirmButton = { TextButton(onClick = save, enabled = amount != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
