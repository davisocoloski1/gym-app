package com.davi.gymapp.history.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.davi.gymapp.execution.data.ValidationStatus
import com.davi.gymapp.execution.data.trainingDate
import com.davi.gymapp.history.data.HistoryPeriod
import com.davi.gymapp.training.ui.TrainingError
import com.davi.gymapp.training.ui.TrainingProgress
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val portuguese = Locale.forLanguageTag("pt-BR")
private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy", portuguese)
private val timeFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", portuguese)

internal fun formatDate(date: String) = LocalDate.parse(date).format(dateFormat)
internal fun formatDate(date: LocalDate) = date.format(dateFormat)
internal fun formatInstant(value: String, zone: ZoneId = ZoneId.systemDefault()) = Instant.parse(value).atZone(zone).format(timeFormat)
internal fun formatNumber(value: Double): String = String.format(portuguese, "%.3f", value).trimEnd('0').trimEnd(',')
internal fun formatDecimal(value: String) = value.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString()?.replace('.', ',') ?: value
internal fun elapsed(seconds: Int): String = "${seconds / 60} min ${seconds % 60} s"

internal fun ValidationStatus.label(): String = when (this) {
    ValidationStatus.Pending -> "Validação pendente"
    ValidationStatus.Approved -> "Aprovado"
    ValidationStatus.Inconclusive -> "Inconclusivo"
    ValidationStatus.Rejected -> "Reprovado"
    ValidationStatus.Administrative -> "Intervenção administrativa"
}

@Composable
internal fun PeriodControls(period: HistoryPeriod, onChange: (HistoryPeriod) -> Unit) {
    val today = LocalDate.parse(trainingDate(Instant.now(), ZoneId.systemDefault()))
    val options = listOf("Tudo" to HistoryPeriod(), "30 dias" to HistoryPeriod(today.minusDays(29), today), "90 dias" to HistoryPeriod(today.minusDays(89), today))
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (name, range) -> FilterChip(selected = period == range, onClick = { onChange(range) }, label = { Text(name) }) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickingStart = true }, modifier = Modifier.weight(1f)) { Text(period.from?.let(::formatDate) ?: "Data inicial") }
            OutlinedButton(onClick = { pickingStart = false }, modifier = Modifier.weight(1f)) { Text(period.to?.let(::formatDate) ?: "Data final") }
        }
    }
    pickingStart?.let { start ->
        CalendarDialog(if (start) period.from ?: today else period.to ?: today, today, onDismiss = { pickingStart = null }) { date ->
            pickingStart = null
            if (start) onChange(HistoryPeriod(date, period.to?.let { maxOf(it, date) }))
            else onChange(HistoryPeriod(period.from?.let { minOf(it, date) }, date))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarDialog(initial: LocalDate, latest: LocalDate, onDismiss: () -> Unit, onSelect: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(latest)
            override fun isSelectableYear(year: Int) = year <= latest.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onSelect(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } }, enabled = state.selectedDateMillis != null) { Text("Selecionar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) { DatePicker(state = state) }
}

data class TrendPoint(val time: Long, val date: String, val value: Double)
data class ChartPosition(val x: Float, val y: Float)
data class TrendScale(val low: Double, val high: Double, val positions: List<ChartPosition>)

fun trendScale(points: List<TrendPoint>): TrendScale? {
    if (points.isEmpty()) return null
    val minimum = points.minOf { it.value }
    val maximum = points.maxOf { it.value }
    val padding = if (minimum == maximum) maxOf(abs(minimum) * 0.05, 1.0) else (maximum - minimum) * 0.08
    val low = maxOf(0.0, minimum - padding)
    val high = maximum + padding
    val first = points.minOf { it.time }
    val last = points.maxOf { it.time }
    return TrendScale(low, high, points.map { point ->
        ChartPosition(if (last == first) 0.5f else ((point.time - first).toDouble() / (last - first)).toFloat(), ((high - point.value) / (high - low)).toFloat())
    })
}

@Composable
internal fun TrendChart(title: String, unit: String, data: List<TrendPoint>) {
    val points = data.sortedBy { it.time }
    val scale = trendScale(points)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (scale == null) {
                Text("Sem registros para exibir.", style = MaterialTheme.typography.bodyMedium)
            } else {
                val color = MaterialTheme.colorScheme.primary
                val grid = MaterialTheme.colorScheme.outlineVariant
                val current = points.last()
                Text("${formatNumber(current.value)} $unit", style = MaterialTheme.typography.headlineSmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.height(120.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
                        Text(formatNumber(scale.high), style = MaterialTheme.typography.labelSmall)
                        Text(formatNumber((scale.high + scale.low) / 2), style = MaterialTheme.typography.labelSmall)
                        Text(formatNumber(scale.low), style = MaterialTheme.typography.labelSmall)
                    }
                    Canvas(Modifier.weight(1f).height(120.dp).semantics {
                        contentDescription = "$title, ${points.size} registros, último valor ${formatNumber(current.value)} $unit"
                    }) {
                        val inset = 5.dp.toPx()
                        val plotWidth = (size.width - inset * 2).coerceAtLeast(1f)
                        val plotHeight = (size.height - inset * 2).coerceAtLeast(1f)
                        fun position(p: ChartPosition) = Offset(inset + p.x * plotWidth, inset + p.y * plotHeight)
                        repeat(3) { index ->
                            val y = inset + plotHeight * index / 2
                            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                        }
                        scale.positions.zipWithNext().forEach { (a, b) -> drawLine(color, position(a), position(b), strokeWidth = 2.dp.toPx()) }
                        scale.positions.forEach { drawCircle(color, radius = 3.dp.toPx(), center = position(it)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDate(points.first().date), style = MaterialTheme.typography.labelSmall)
                    if (points.size > 1) Text(formatDate(points.last().date), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun <T> PageFooter(page: HistoryPage<T>, onRetry: () -> Unit, onMore: () -> Unit) {
    if (page.loading) TrainingProgress()
    TrainingError(page.error, onRetry)
    if (page.hasMore && !page.loading) OutlinedButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("Carregar mais") }
}
