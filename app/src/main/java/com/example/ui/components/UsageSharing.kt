package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.telemetry.UsageReporter

private const val SHARED_DATA_SUMMARY =
    "يرسل التطبيق مواصفات جهازك (الطراز وإصدار أندرويد والشاشة والذاكرة)، واللغة، وشركة الاتصالات " +
        "ونوع الشبكة، والمدينة التي اخترتها، وإعدادات التطبيق، مع معرّف مجهول لعدّ المستخدمين. " +
        "ولا يرسل اسمك أو رقم هاتفك أو جهات الاتصال أو موقعك."

@Composable
private fun PrivacyPolicyButton() {
    val context = LocalContext.current
    TextButton(
        onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UsageReporter.PRIVACY_URL)))
            } catch (e: Exception) {
                e.printStackTrace() // no browser installed
            }
        }
    ) { Text("سياسة الخصوصية") }
}

/** Asks once, on first launch, before anything is sent. */
@Composable
fun UsageConsentDialog() {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(UsageReporter.consent(context) == null) }
    if (!visible) return

    fun answer(granted: Boolean) {
        UsageReporter.setConsent(context, granted)
        visible = false
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        AlertDialog(
            onDismissRequest = {}, // needs an explicit answer
            modifier = Modifier.testTag("usage_consent_dialog"),
            title = { Text("ساعدنا في تحسين نداء", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(SHARED_DATA_SUMMARY)
                    Text(
                        text = "يمكنك تغيير اختيارك في أي وقت من الإعدادات.",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                    PrivacyPolicyButton()
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { answer(true) },
                    modifier = Modifier.testTag("usage_consent_accept")
                ) { Text("أوافق", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { answer(false) },
                    modifier = Modifier.testTag("usage_consent_decline")
                ) { Text("لا أوافق") }
            }
        )
    }
}

@Composable
fun UsageSharingCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(UsageReporter.consent(context) == true) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("usage_sharing_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "مشاركة بيانات الاستخدام",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        UsageReporter.setConsent(context, it)
                    },
                    modifier = Modifier.testTag("usage_sharing_switch")
                )
            }
            Text(
                text = "$SHARED_DATA_SUMMARY وعند الإيقاف تُحذف بيانات جهازك من الخادم.",
                style = MaterialTheme.typography.bodySmall
            )
            PrivacyPolicyButton()
        }
    }
}
