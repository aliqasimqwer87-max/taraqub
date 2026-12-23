package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.RoundHistory
import com.example.data.model.RoundMode
import com.example.data.model.UserProfile
import com.example.ui.components.DeveloperAttributionFooter
import com.example.ui.components.formatDeltaSeconds
import com.example.ui.theme.DividerSubtle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.LiveCoral
import com.example.ui.theme.RankGold
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SurfaceCardBorder
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun HistoryScreen(
    rounds: List<RoundHistory>,
    onDeleteRound: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "سجل الجولات",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "آخر ${rounds.size} جولة محفوظة وموثقة بالوقت والترتيب",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        if (rounds.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceElevated.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, SurfaceCardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(34.dp))
                        Text("لا توجد جولات محفوظة بعد", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "عند الضغط على «حفظ والتالي» في شاشة البث تُحفظ نتائج الفائزين هنا تلقائياً دون التأثير على سرعة الاستجابة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(rounds, key = { it.id }) { round ->
                val isSim = round.parsedMode == RoundMode.SIMULATION
                val winners = round.parsedWinners()
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, SurfaceCardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = round.promptLabel.ifBlank { "جولة محفوظة" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "الإجابة: ${round.revealedAnswer}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldMatch
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSim) WarningAmber.copy(alpha = 0.14f) else LiveCoral.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = if (isSim) "تجربة" else "مباشر",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSim) WarningAmber else LiveCoral
                                    )
                                }
                                IconButton(onClick = { onDeleteRound(round.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف الجولة", tint = TextMuted)
                                }
                            }
                        }

                        HorizontalDivider(color = DividerSubtle)

                        if (winners.isEmpty()) {
                            Text("لم يُسجّل فائزون في هذه الجولة.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        } else {
                            winners.take(3).forEach { w ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.EmojiEvents,
                                            contentDescription = null,
                                            tint = if (w.rank == 1L) RankGold else ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "#${w.rank} @${w.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = formatDeltaSeconds(w.deltaMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        fontFamily = ReadexProFont,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun SettingsScreen(
    profile: UserProfile,
    initialApiKey: String,
    onToggleSetting: (key: String, value: Boolean) -> Unit,
    onSaveConnectionSettings: (tiktokUser: String, wssUrl: String, devUrl: String, apiKey: String) -> Unit,
    onOpenDeveloperTikTok: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tiktokDraft by remember(profile.tiktokUsername) { mutableStateOf(profile.tiktokUsername) }
    var wssUrlDraft by remember(profile.wssBridgeUrl) { mutableStateOf(profile.wssBridgeUrl) }
    var devUrlDraft by remember(profile.developerTiktokUrl) { mutableStateOf(profile.developerTiktokUrl) }
    var apiKeyDraft by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var showApiKey by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "الإعدادات والأمان",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = profile.email.ifBlank { "حساب Google موثّق" },
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan
                )
            }
        }

        // Performance & Matching Toggles
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, SurfaceCardBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الأداء والمطابقة الذكية", style = MaterialTheme.typography.titleLarge)
                    ToggleRow(
                        title = "إظهار صور المتابعين",
                        subtitle = "تُحمّل مصغّرة مع ذاكرة مؤقتة — أوقفها في البثوث الضخمة للسرعة القصوى",
                        checked = profile.showAvatars,
                        onCheckedChange = { onToggleSetting("showAvatars", it) }
                    )
                    HorizontalDivider(color = DividerSubtle)
                    ToggleRow(
                        title = "التطبيع الذكي للنص العربي",
                        subtitle = "توحيد الهمزات (أ/إ/آ) والتاء المربوطة (ة/ه) وإزالة التشكيل",
                        checked = profile.smartArabicMatch,
                        onCheckedChange = { onToggleSetting("smartArabicMatch", it) }
                    )
                    HorizontalDivider(color = DividerSubtle)
                    ToggleRow(
                        title = "درع إخفاء إجابات الطابور",
                        subtitle = "يبقي كل الإجابات مخفية داخل شاشة الطابور لحماية البث المباشر",
                        checked = profile.privacyMaskInQueue,
                        onCheckedChange = { onToggleSetting("privacyMaskInQueue", it) }
                    )
                    HorizontalDivider(color = DividerSubtle)
                    ToggleRow(
                        title = "الانتقال التلقائي في الطابور",
                        subtitle = "تهيئة الجولة التالية فوراً بعد حفظ الجولة الحالية",
                        checked = profile.autoAdvanceQueue,
                        onCheckedChange = { onToggleSetting("autoAdvanceQueue", it) }
                    )
                }
            }
        }

        // Encrypted TikTok Live Bridge Settings
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, SurfaceCardBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = ElectricCyan)
                        Text("ربط خادم تيك توك لايف المشفّر", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        text = "يدعم الاتصال عبر WebSocket مشفّر (wss://) مع خوادم TikTokLiveJava أو EulerStream. يُحفظ المفتاح السري محلياً بتشفير Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = tiktokDraft,
                        onValueChange = { tiktokDraft = it.take(36) },
                        label = { Text("اسم مستخدم البث الافتراضي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = SurfaceCardBorder
                        )
                    )

                    OutlinedTextField(
                        value = wssUrlDraft,
                        onValueChange = { wssUrlDraft = it.take(240) },
                        label = { Text("رابط الخادم الوسيط (wss://...)") },
                        placeholder = { Text("wss://your-relay.example.com/live") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = SurfaceCardBorder
                        )
                    )

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it.take(240) },
                        label = { Text("مفتاح API للخادم (اختياري ومشفّر محلياً)") },
                        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, tint = ElectricCyan) },
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "إظهار أو إخفاء المفتاح"
                                )
                            }
                        },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = SurfaceCardBorder
                        )
                    )

                    OutlinedTextField(
                        value = devUrlDraft,
                        onValueChange = { devUrlDraft = it.take(200) },
                        label = { Text("رابط صفحة المطور على تيك توك (https://)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = SurfaceCardBorder
                        )
                    )

                    Button(
                        onClick = {
                            onSaveConnectionSettings(tiktokDraft, wssUrlDraft, devUrlDraft, apiKeyDraft)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("حفظ الإعدادات وتشفير المفتاح", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Security Summary Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, EmeraldMatch.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = EmeraldMatch)
                    Text(
                        text = "الاتصالات محمية بـ HTTPS/WSS فقط، والبيانات معزولة لكل حساب في Firestore، والمفاتيح مشفّرة عبر Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        item {
            DeveloperAttributionFooter(onOpenTikTok = onOpenDeveloperTikTok)
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LiveCoral.copy(alpha = 0.6f))
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = LiveCoral)
                Spacer(Modifier.width(8.dp))
                Text("تسجيل الخروج", style = MaterialTheme.typography.labelLarge, color = LiveCoral)
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = ElectricCyan
            )
        )
    }
}
