package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppFont
import com.example.data.model.FontSizeOption
import com.example.ui.theme.family

/** Clock style (12 or 24 hour), text size and typeface. */
@Composable
fun DisplaySettingsCard(
    use24HourClock: Boolean,
    fontScale: Float,
    appFont: AppFont,
    hijriOffsetDays: Int = 0,
    onHijriOffsetChange: (Int) -> Unit = {},
    onUse24HourClockChange: (Boolean) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onAppFontChange: (AppFont) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().testTag("display_settings_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "الساعة والخط",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
            }

            SectionLabel("نظام الساعة")
            ChoiceChips(
                options = listOf(false, true),
                isSelected = { it == use24HourClock },
                label = { if (it) "24 ساعة" else "12 ساعة (ص / م)" },
                onSelect = onUse24HourClockChange,
                tagPrefix = "clock",
                tagOf = { if (it) "24h" else "12h" }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            SectionLabel("تصحيح التاريخ الهجري")
            ChoiceChips(
                options = listOf(-1, 0, 1),
                isSelected = { it == hijriOffsetDays },
                label = { when (it) { -1 -> "يوم أقل"; 1 -> "يوم أكثر"; else -> "كما هو" } },
                onSelect = onHijriOffsetChange,
                tagPrefix = "hijri_offset",
                tagOf = { it.toString() }
            )
            Text(
                text = "التاريخ محسوب مسبقًا وقد يخالف إعلان دار الإفتاء المصرية بيوم في بعض الشهور. إن حدث ذلك صحّحه من هنا.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            SectionLabel("حجم الخط")
            val currentSize = FontSizeOption.fromScale(fontScale)
            ChoiceChips(
                options = FontSizeOption.entries,
                isSelected = { it == currentSize },
                label = { it.title },
                onSelect = { onFontScaleChange(it.scale) },
                tagPrefix = "font_size",
                tagOf = { it.name.lowercase() }
            )

            SectionLabel("نوع الخط")
            ChoiceChips(
                options = AppFont.entries,
                isSelected = { it == appFont },
                label = { it.title },
                onSelect = onAppFontChange,
                tagPrefix = "font_family",
                tagOf = { it.id },
                fontFamilyOf = { it.family() }
            )

            Text(
                text = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ — مواقيت الصلاة في مصر",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
}
