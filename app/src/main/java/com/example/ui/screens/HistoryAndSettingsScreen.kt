package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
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
import com.example.ui.theme.AlabasterCanvas
import com.example.ui.theme.CamelGold
import com.example.ui.theme.CamelGoldDeep
import com.example.ui.theme.DividerSand
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonSoft
import com.example.ui.theme.OchreSoft
import com.example.ui.theme.OchreWarning
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.PalmEmerald
import com.example.ui.theme.PalmEmeraldSoft
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SandBorder
import com.example.ui.theme.SandstoneMuted
import com.example.ui.theme.SurfaceIvory
import com.example.ui.theme.UmberSecondary

@Composable
fun HistoryScreen(
    rounds: List<RoundHistory>,
    onDeleteRound: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AlabasterCanvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("سجل الجولات", style = MaterialTheme.typography.displaySmall, color = EspressoInk)
                Text(
                    text = "آخر ${rounds.size} جولة محفوظة بالترتيب والوقت الدقيق",
                    style = MaterialTheme.typography.bodySmall,
                    color = UmberSecondary
                )
            }
        }

        if (rounds.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = SurfaceIvory,
                    border = BorderStroke(1.dp, SandBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = CamelGold, modifier = Modifier.size(36.dp))
                        Text("لا توجد جولات محفوظة بعد", style = MaterialTheme.typography.titleLarge, color = EspressoInk)
                        Text(
                            "عند الضغط على «حفظ والتالي» في شاشة البث تُحفظ نتائج الفائزين هنا تلقائياً دون التأثير على سرعة الاستجابة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = UmberSecondary
                        )
                    }
                }
            }
        } else {
            items(rounds, key = { it.id }) { round ->
                val isSim = round.parsedMode == RoundMode.SIMULATION
                val winners = round.parsedWinners()
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(),
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceIvory,
                    border = BorderStroke(1.dp, SandBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(round.promptLabel.ifBlank { "جولة محفوظة" }, style = MaterialTheme.typography.titleMedium, color = EspressoInk)
                                Text("الإجابة: ${round.revealedAnswer}", style = MaterialTheme.typography.bodySmall, color = PalmEmerald)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSim) OchreSoft else LiveCrimsonSoft
                                ) {
                                    Text(
                                        text = if (isSim) "تجربة" else "مباشر",
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSim) OchreWarning else LiveCrimson
                                    )
                                }
                                IconButton(onClick = { onDeleteRound(round.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف الجولة", tint = SandstoneMuted)
                                }
                            }
                        }

                        HorizontalDivider(color = DividerSand)

                        if (winners.isEmpty()) {
                            Text("لم يُسجّل فائزون في هذه الجولة.", style = MaterialTheme.typography.bodySmall, color = SandstoneMuted)
                        } else {
                            winners.take(3).forEach { w ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            imageVector = Icons.Filled.EmojiEvents,
                                            contentDescription = null,
                                            tint = if (w.rank == 1L) CamelGold else PalmEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text("#${w.rank} @${w.username}", style = MaterialTheme.typography.bodySmall, color = EspressoInk)
                                    }
                                    Text(
                                        text = formatDeltaSeconds(w.deltaMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CamelGoldDeep,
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
    }
}

@Composable
fun SettingsScreen(
    profile: UserProfile,
    screenPrivacyEnabled: Boolean,
    isDeletingData: Boolean,
    initialApiKey: String,
    onToggleSetting: (key: String, value: Boolean) -> Unit,
    onToggleScreenPrivacy: (Boolean) -> Unit,
    onSaveConnectionSettings: (tiktokUser: String, wssUrl: String, devUrl: String, apiKey: String) -> Unit,
    onOpenDeveloperTikTok: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tiktokDraft by remember(profile.tiktokUsername) { mutableStateOf(profile.tiktokUsername) }
    var wssUrlDraft by remember(profile.wssBridgeUrl) { mutableStateOf(profile.wssBridgeUrl) }
    var devUrlDraft by remember(profile.developerTiktokUrl) { mutableStateOf(profile.developerTiktokUrl) }
    var apiKeyDraft by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AlabasterCanvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("الإعدادات والأمان", style = MaterialTheme.typography.displaySmall, color = EspressoInk)
                Text(
                    text = profile.email.ifBlank { "حساب Google موثّق" },
                    style = MaterialTheme.typography.bodySmall,
                    color = PalmEmerald
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SurfaceIvory,
                border = BorderStroke(1.dp, SandBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الأداء والمطابقة الذكية", style = MaterialTheme.typography.titleLarge, color = EspressoInk)
                    ToggleRow(
                        title = "إظهار صور المتابعين",
                        subtitle = "تُحمّل مصغّرة مع ذاكرة مؤقتة — أوقفها في البثوث الضخمة للسرعة القصوى",
                        checked = profile.showAvatars,
                        onCheckedChange = { onToggleSetting("showAvatars", it) }
                    )
                    HorizontalDivider(color = DividerSand)
                    ToggleRow(
                        title = "التطبيع الذكي للنص العربي",
                        subtitle = "توحيد الهمزات (أ/إ/آ) والتاء المربوطة (ة/ه) وإزالة التشكيل",
                        checked = profile.smartArabicMatch,
                        onCheckedChange = { onToggleSetting("smartArabicMatch", it) }
                    )
                    HorizontalDivider(color = DividerSand)
                    ToggleRow(
                        title = "درع إخفاء إجابات الطابور",
                        subtitle = "يبقي كل الإجابات مخفية داخل شاشة الطابور لحماية البث المباشر",
                        checked = profile.privacyMaskInQueue,
                        onCheckedChange = { onToggleSetting("privacyMaskInQueue", it) }
                    )
                    HorizontalDivider(color = DividerSand)
                    ToggleRow(
                        title = "منع تصوير الشاشة واللقطات",
                        subtitle = "يُفعّل حماية FLAG_SECURE لمنع تسريب الإجابات عبر لقطات أو تسجيل الشاشة",
                        checked = screenPrivacyEnabled,
                        onCheckedChange = onToggleScreenPrivacy
                    )
                    HorizontalDivider(color = DividerSand)
                    ToggleRow(
                        title = "الانتقال التلقائي في الطابور",
                        subtitle = "تهيئة الجولة التالية فوراً بعد حفظ الجولة الحالية",
                        checked = profile.autoAdvanceQueue,
                        onCheckedChange = { onToggleSetting("autoAdvanceQueue", it) }
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SurfaceIvory,
                border = BorderStroke(1.dp, SandBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = PalmEmerald)
                        Text("ربط خادم تيك توك لايف المشفّر", style = MaterialTheme.typography.titleLarge, color = EspressoInk)
                    }
                    Text(
                        text = "يدعم الاتصال عبر WebSocket مشفّر (wss://) مع خوادم TikTokLiveJava أو EulerStream. يُحفظ المفتاح محلياً بتشفير Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = UmberSecondary
                    )

                    OutlinedTextField(
                        value = tiktokDraft,
                        onValueChange = { tiktokDraft = it.take(36) },
                        label = { Text("اسم مستخدم البث الافتراضي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PalmEmerald, unfocusedBorderColor = SandBorder)
                    )

                    OutlinedTextField(
                        value = wssUrlDraft,
                        onValueChange = { wssUrlDraft = it.take(240) },
                        label = { Text("رابط الخادم الوسيط (wss://...)") },
                        placeholder = { Text("wss://your-relay.example.com/live") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PalmEmerald, unfocusedBorderColor = SandBorder)
                    )

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it.take(240) },
                        label = { Text("مفتاح API للخادم (مشفّر محلياً)") },
                        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, tint = CamelGoldDeep) },
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "إظهار أو إخفاء المفتاح")
                            }
                        },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PalmEmerald, unfocusedBorderColor = SandBorder)
                    )

                    OutlinedTextField(
                        value = devUrlDraft,
                        onValueChange = { devUrlDraft = it.take(200) },
                        label = { Text("رابط صفحة المطور على تيك توك (https://)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PalmEmerald, unfocusedBorderColor = SandBorder)
                    )

                    Button(
                        onClick = { onSaveConnectionSettings(tiktokDraft, wssUrlDraft, devUrlDraft, apiKeyDraft) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_settings_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PalmEmerald, contentColor = OnEmerald)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("حفظ الإعدادات وتشفير المفتاح", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PalmEmeraldSoft,
                border = BorderStroke(1.dp, PalmEmerald.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = PalmEmerald)
                    Text(
                        text = "حماية شاملة: تشفير TLS حديث (HTTPS/WSS فقط) دون إعادة توجيه، تصفية رموز التزييف في التعليقات، عزل البيانات لكل حساب في Firestore، وتشفير المفاتيح عبر Android Keystore مع مسحها عند الخروج.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PalmEmerald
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
                border = BorderStroke(1.dp, SandBorder)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = EspressoInk)
                Spacer(Modifier.width(8.dp))
                Text("تسجيل الخروج", style = MaterialTheme.typography.labelLarge, color = EspressoInk)
            }
        }

        item {
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                enabled = !isDeletingData,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("delete_all_data_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = LiveCrimson)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isDeletingData) "جارٍ مسح البيانات..." else "حذف جميع بياناتي نهائياً",
                    style = MaterialTheme.typography.labelLarge,
                    color = LiveCrimson
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SurfaceIvory,
            title = {
                Text("حذف جميع البيانات نهائياً؟", style = MaterialTheme.typography.headlineSmall, color = EspressoInk)
            },
            text = {
                Text(
                    "سيتم حذف طابور الإجابات وسجل الجولات وملف الحساب والمفاتيح المشفّرة نهائياً من السحابة والجهاز، ثم تسجيل الخروج.",
                    style = MaterialTheme.typography.bodySmall,
                    color = UmberSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LiveCrimson, contentColor = OnEmerald),
                    modifier = Modifier.testTag("confirm_delete_all_data_button")
                ) {
                    Text("نعم، احذف نهائياً", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء", color = UmberSecondary)
                }
            }
        )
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
            Text(title, style = MaterialTheme.typography.titleMedium, color = EspressoInk)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = UmberSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OnEmerald, checkedTrackColor = PalmEmerald)
        )
    }
}
