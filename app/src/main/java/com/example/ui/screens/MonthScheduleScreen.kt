package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.PrayerRepository
import com.example.ui.MainUiState
import java.util.Calendar

@Composable
fun MonthScheduleScreen(
    uiState: MainUiState,
    repository: PrayerRepository,
    onSelectMonth: (Int) -> Unit,
    onDayClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCalendar = Calendar.getInstance()
    val currentCalMonth = currentCalendar.get(Calendar.MONTH) + 1
    val currentCalDay = currentCalendar.get(Calendar.DAY_OF_MONTH)
    val horizontalScrollState = rememberScrollState()
    val monthTabListState = rememberLazyListState()

    val monthSchedule = repository.getMonthSchedule(uiState.selectedMonth, uiState.selectedCity.id)
    val hasSunset = monthSchedule.days.any { it.sunset != null }
    val monthName = monthSchedule.monthName
    val totalDays = monthSchedule.days.size
    val supportedMonths = repository.getSupportedMonths()
    val use24 = uiState.use24HourClock
    fun clock(t: String) = com.example.util.ClockFormat.format(t, use24)
    val textScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val cellW = (if (use24) 64.dp else 84.dp) * textScale
    val dayW = 52.dp * textScale

    LaunchedEffect(uiState.selectedMonth) {
        monthTabListState.animateScrollToItem((uiState.selectedMonth - 1).coerceAtLeast(0))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("month_schedule_screen")
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Month Selector Bar (جميع الشهور 1..12)
        LazyRow(
            state = monthTabListState,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(supportedMonths) { (monthNum, label) ->
                val isSelected = uiState.selectedMonth == monthNum
                Box(
                    modifier = Modifier
                        .testTag("tab_month_$monthNum")
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectMonth(monthNum) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$label ($monthNum)",
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Fixed Responsive Header Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "مواقيت شهر $monthName - ${uiState.selectedCity.name}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.wrapContentWidth()
                ) {
                    Text(
                        text = "$totalDays يومًا",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Table container with horizontal scroll
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp)
                )
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(horizontalScrollState)
            ) {
                // Table Header Row
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableHeaderCell("اليوم", width = dayW)
                    TableHeaderCell("الفجر", width = cellW)
                    TableHeaderCell("الشروق", width = cellW)
                    TableHeaderCell("الظهر", width = cellW)
                    TableHeaderCell("العصر", width = cellW)
                    if (hasSunset) TableHeaderCell("الغروب", width = cellW)
                    TableHeaderCell("المغرب", width = cellW)
                    TableHeaderCell("العشاء", width = cellW)
                }

                // Table Rows
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(monthSchedule.days) { day ->
                        val isToday = (uiState.selectedMonth == currentCalMonth && day.day == currentCalDay)
                        val isSelected = (day.day == uiState.selectedDay)

                        val fajr = clock(repository.computeAdjustedTime(day.fajr, uiState.timeMode, monthSchedule.baseTimezone).time24)
                        val sunrise = clock(repository.computeAdjustedTime(day.sunrise, uiState.timeMode, monthSchedule.baseTimezone).time24)
                        val dhuhr = clock(repository.computeAdjustedTime(day.dhuhr, uiState.timeMode, monthSchedule.baseTimezone).time24)
                        val asr = clock(repository.computeAdjustedTime(day.asr, uiState.timeMode, monthSchedule.baseTimezone).time24)
                        val sunset = day.sunset?.let {
                            clock(repository.computeAdjustedTime(it, uiState.timeMode, monthSchedule.baseTimezone).time24)
                        }
                        val maghrib = clock(repository.computeAdjustedTime(day.maghrib, uiState.timeMode, monthSchedule.baseTimezone).time24)
                        val isha = clock(repository.computeAdjustedTime(day.isha, uiState.timeMode, monthSchedule.baseTimezone).time24)

                        val rowBackground = when {
                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                            day.day % 2 == 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            else -> MaterialTheme.colorScheme.surface
                        }

                        Row(
                            modifier = Modifier
                                .testTag("table_row_${day.day}")
                                .background(rowBackground)
                                .clickable { onDayClick(day.day) }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableCell(
                                text = "${day.day}${if (isToday) " ★" else ""}",
                                width = dayW,
                                isHighlight = isToday || isSelected,
                                isBold = true
                            )
                            TableCell(text = fajr, width = cellW)
                            TableCell(text = sunrise, width = cellW, isSecondary = true)
                            TableCell(text = dhuhr, width = cellW)
                            TableCell(text = asr, width = cellW)
                            if (hasSunset) {
                                TableCell(text = sunset ?: "--:--", width = cellW, isSecondary = true)
                            }
                            TableCell(text = maghrib, width = cellW)
                            TableCell(text = isha, width = cellW)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "★ اليوم الحالي • اضغط على أي يوم لعرض تفاصيله في الشاشة الرئيسية",
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            ),
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun TableHeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Text(
        text = text,
        modifier = Modifier.width(width),
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary
        ),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    isHighlight: Boolean = false,
    isSecondary: Boolean = false,
    isBold: Boolean = false
) {
    Text(
        text = text,
        modifier = Modifier.width(width),
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = if (isBold || isHighlight) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp,
            color = when {
                isHighlight -> MaterialTheme.colorScheme.primary
                isSecondary -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                else -> MaterialTheme.colorScheme.onSurface
            }
        ),
        textAlign = TextAlign.Center
    )
}
