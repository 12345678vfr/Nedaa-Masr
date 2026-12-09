package com.example.ui.components

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.SilenceSettings
import com.example.data.model.SilenceStart
import com.example.service.PrayerSilence

/** Silences the phone for a few minutes after the adhan or at the iqama, then restores it. */
@Composable
fun SilenceSettingsCard(
    settings: SilenceSettings,
    onChange: (SilenceSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAccess by remember { mutableStateOf(PrayerSilence.hasPolicyAccess(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasAccess = PrayerSilence.hasPolicyAccess(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var customMode by remember { mutableStateOf(settings.minutes !in SilenceSettings.PRESETS) }
    var customText by remember { mutableStateOf(settings.minutes.toString()) }

    Card(
        modifier = modifier.fillMaxWidth().testTag("silence_settings_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "كتم الهاتف أثناء الصلاة",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { onChange(settings.copy(enabled = it)) },
                    modifier = Modifier.testTag("silence_switch")
                )
            }

            Text(
                text = "يصير الهاتف صامتًا مدة تختارها، ثم يعود إلى وضعه السابق تلقائيًا. يعمل مع الصلوات المفعّل لها تنبيه الأذان.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (settings.enabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                Text("بداية الكتم", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                ChoiceChips(
                    options = SilenceStart.entries,
                    isSelected = { it == settings.start },
                    label = { it.title },
                    onSelect = { onChange(settings.copy(start = it)) },
                    tagPrefix = "silence_start",
                    tagOf = { it.id }
                )

                Text("مدة الكتم", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                // The presets plus a "custom" choice, shown as one row
                val choices = SilenceSettings.PRESETS.map { it as Int? } + listOf<Int?>(null)
                ChoiceChips(
                    options = choices,
                    isSelected = { if (it == null) customMode else (!customMode && it == settings.minutes) },
                    label = { if (it == null) "رقم مخصص" else "$it د" },
                    onSelect = { minutes ->
                        if (minutes == null) {
                            customMode = true
                            customText = settings.minutes.toString()
                        } else {
                            customMode = false
                            onChange(settings.copy(minutes = minutes))
                        }
                    },
                    tagPrefix = "silence_minutes",
                    tagOf = { it?.toString() ?: "custom" }
                )

                if (customMode) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(3)
                            customText = digits
                            digits.toIntOrNull()
                                ?.takeIf { it in SilenceSettings.MIN_MINUTES..SilenceSettings.MAX_MINUTES }
                                ?.let { onChange(settings.copy(minutes = it)) }
                        },
                        label = { Text("عدد الدقائق (من ${SilenceSettings.MIN_MINUTES} إلى ${SilenceSettings.MAX_MINUTES})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("silence_custom_minutes")
                    )
                }

                if (!hasAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "يلزم إذن «عدم الإزعاج»",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "بدونه يكتفي الهاتف بالاهتزاز بدل الصمت التام. اسمح لتطبيق «نداء» في الشاشة التي ستفتح.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Button(
                                onClick = {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                    } catch (e: Exception) {
                                        e.printStackTrace() // this phone has no such screen
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("السماح", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
