package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.LiveConnectionStatus
import com.example.data.model.QueueItem
import com.example.data.model.UserProfile
import com.example.ui.components.HeritageWinnerPodium
import com.example.ui.components.LiveStatusBadge
import com.example.ui.components.TaraqqubTactileButton
import com.example.ui.components.TaraqqubTactileIconButton
import com.example.ui.components.formatQueueCounter
import com.example.ui.state.LiveBoardState
import com.example.ui.theme.AlabasterCanvas
import com.example.ui.theme.CamelGold
import com.example.ui.theme.CamelGoldDeep
import com.example.ui.theme.CamelGoldSoft
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonSoft
import com.example.ui.theme.LogoRibbonStageBackdrop
import com.example.ui.theme.OchreSoft
import com.example.ui.theme.OchreWarning
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.PalmEmerald
import com.example.ui.theme.PalmEmeraldLight
import com.example.ui.theme.PalmEmeraldSoft
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SandBorder
import com.example.ui.theme.SurfaceIvory
import com.example.ui.theme.UmberSecondary
import com.example.ui.theme.stageBottomArcShape

/**
 * Pure, broadcast-safe Live Winners Board:
 * - Shows ONLY the viewers who answered correctly, in exact arrival order & timing.
 * - Zero answers, zero answer reveals, zero usernames/handles exposed on the main screen.
 * - Stream connection & simulation controls stay cleanly tucked inside a modal bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveBoardScreen(
    liveState: LiveBoardState,
    profile: UserProfile,
    queueItems: List<QueueItem>,
    onConnectLive: (String) -> Unit,
    onStartSimulation: (String) -> Unit,
    onStartBurstSimulation: (String) -> Unit,
    onDisconnect: () -> Unit,
    onStartOrResumeRound: () -> Unit,
    onPauseRound: () -> Unit,
    onResetRound: () -> Unit,
    onCompleteAndAdvance: () -> Unit,
    onNavigateToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var usernameDraft by remember(profile.tiktokUsername, liveState.connectedUsername) {
        mutableStateOf(liveState.connectedUsername.ifBlank { profile.tiktokUsername })
    }
    var showConnectSheet by remember { mutableStateOf(false) }

    val safeIndex = if (queueItems.isEmpty()) 0 else liveState.activeQueueIndex.coerceIn(0, queueItems.lastIndex)
    val activeItem = queueItems.getOrNull(safeIndex)
    val isConnected = liveState.connectionStatus == LiveConnectionStatus.CONNECTED_LIVE ||
        liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION
    val isConnectingOrReconnecting = liveState.connectionStatus == LiveConnectionStatus.CONNECTING

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AlabasterCanvas),
        contentPadding = PaddingValues(bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal, Broadcast-Ready Midnight Tigris Lapis Header Stage
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(stageBottomArcShape(28.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(PalmEmerald, Color(0xFF10243E), PalmEmeraldLight.copy(alpha = 0.94f))
                        )
                    )
            ) {
                LogoRibbonStageBackdrop(
                    accentColor = CamelGold,
                    lineColor = OnEmerald,
                    modifier = Modifier.matchParentSize()
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp)
                        .padding(top = 12.dp, bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Clean Header Row (no exposed username or private data)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveStatusBadge(
                            status = liveState.connectionStatus,
                            isReconnecting = liveState.isReconnecting
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.taraqqub_icon_fg),
                                contentDescription = "شعار ترقّب",
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, CamelGold.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            )
                            Text(
                                text = "ترقّب",
                                style = MaterialTheme.typography.headlineLarge,
                                color = OnEmerald
                            )
                        }

                        IconButton(
                            onClick = { showConnectSheet = true },
                            modifier = Modifier
                                .background(
                                    if (isConnected) CamelGold.copy(alpha = 0.30f) else OnEmerald.copy(alpha = 0.14f),
                                    CircleShape
                                )
                                .testTag("open_connect_sheet_button")
                        ) {
                            Icon(
                                imageVector = if (isConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                contentDescription = "التحكم باتصال البث",
                                tint = OnEmerald
                            )
                        }
                    }

                    // Clean Round Title (no answer words, only label & winners count)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (queueItems.isEmpty()) "أصحاب الإجابات الصحيحة"
                            else activeItem?.promptLabel?.ifBlank { "الجولة ${safeIndex + 1}" } ?: "الجولة ${safeIndex + 1}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = OnEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StageMetricChip(
                                label = "الجولة",
                                value = if (queueItems.isEmpty()) formatQueueCounter(0, 40) else formatQueueCounter(safeIndex + 1, queueItems.size),
                                modifier = Modifier.weight(1f)
                            )
                            StageMetricChip(
                                label = "الفائزون",
                                value = "${liveState.winners.size}",
                                highlight = liveState.winners.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            )
                            StageMetricChip(
                                label = if (liveState.activeRelayLatencyMs > 0L) "الاستجابة" else "السرعة",
                                value = when {
                                    liveState.commentsPerSecond > 0 -> "${liveState.commentsPerSecond}/ث"
                                    liveState.activeRelayLatencyMs > 0L -> "${liveState.activeRelayLatencyMs}ms"
                                    else -> "جاهز"
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OchreWarning.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, OchreWarning.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (liveState.simulationBurstMode) {
                                    "وضع اختبار ضغط محلي — الفائزون المعروضون للتجربة فقط."
                                } else {
                                    "وضع تجربة محلي — الفائزون المعروضون للتجربة فقط."
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = OnEmerald,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else if (liveState.isReconnecting) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OchreWarning.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, OchreWarning.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = liveState.connectionError ?: "جارٍ إعادة الاتصال تلقائياً بالبث — الفائزون محفوظون.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = OnEmerald,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Main Showcase: Prominent 3-Column Iraqi Winner Podium + Ranked List (Winners ONLY, zero answers!)
        item {
            HeritageWinnerPodium(
                winners = liveState.winners,
                showAvatars = profile.showAvatars,
                answerRevealed = false,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        // Friendly minimal hint when empty & disconnected
        if (liveState.winners.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceIvory,
                    border = BorderStroke(1.dp, SandBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(CamelGoldSoft, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = CamelGoldDeep,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = when {
                                liveState.isReconnecting -> "يُعاد الاتصال تلقائياً بالبث الآن — لا تحتاج لأي إجراء."
                                queueItems.isEmpty() -> "أضف الإجابة من تبويب الطابور ثم ابدأ الرصد ليظهر الفائزون هنا."
                                !isConnected -> "اضغط أيقونة الاتصال في الأعلى لربط البث بأسرع خادم تلقائياً."
                                !liveState.roundRunning -> "اضغط زر «بدء» لرصد أسرع المتابعين الذين يكتبون الإجابة الصحيحة."
                                else -> "جارٍ رصد التعليقات الآن — أول من يصيب يظهر في المنصة فوراً."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = UmberSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Tactile Physical Broadcast Controls Dock
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaraqqubTactileButton(
                    text = if (liveState.roundRunning) "إيقاف" else "بدء",
                    onClick = if (liveState.roundRunning) onPauseRound else onStartOrResumeRound,
                    leadingIcon = if (liveState.roundRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    containerColor = if (liveState.roundRunning) OchreSoft else PalmEmerald,
                    contentColor = if (liveState.roundRunning) OchreWarning else OnEmerald,
                    borderColor = if (liveState.roundRunning) OchreWarning.copy(alpha = 0.5f) else Color.Transparent,
                    height = 54.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1.05f)
                        .testTag("play_pause_round_button")
                )

                TaraqqubTactileIconButton(
                    icon = Icons.Filled.Refresh,
                    contentDescription = "تصفير الجولة",
                    onClick = onResetRound,
                    containerColor = SurfaceIvory,
                    iconTint = UmberSecondary,
                    borderColor = SandBorder,
                    size = 54.dp,
                    modifier = Modifier.testTag("reset_round_button")
                )

                TaraqqubTactileButton(
                    text = if (queueItems.isEmpty()) "الطابور" else "التالي",
                    onClick = if (queueItems.isEmpty()) onNavigateToQueue else onCompleteAndAdvance,
                    trailingIcon = Icons.AutoMirrored.Filled.NavigateNext,
                    enabled = !liveState.isSavingRound,
                    containerColor = SurfaceIvory,
                    contentColor = EspressoInk,
                    lipColor = Color(0xFFD9D1C0),
                    borderColor = SandBorder,
                    height = 54.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1.05f)
                        .testTag("next_queue_button")
                )
            }
        }
    }

    // Hidden Connection Modal Bottom Sheet (keeps main broadcast screen 100% spotless)
    if (showConnectSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showConnectSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceIvory,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "اتصال البث التلقائي",
                            style = MaterialTheme.typography.headlineSmall,
                            color = EspressoInk
                        )
                        Text(
                            text = "يفحص عدة خوادم تلقائياً ويختار الأسرع",
                            style = MaterialTheme.typography.bodySmall,
                            color = UmberSecondary
                        )
                    }
                    if (isConnected || isConnectingOrReconnecting) {
                        IconButton(
                            onClick = {
                                onDisconnect()
                                showConnectSheet = false
                            },
                            modifier = Modifier
                                .background(LiveCrimsonSoft, CircleShape)
                                .testTag("disconnect_stream_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "قطع الاتصال", tint = LiveCrimson)
                        }
                    }
                }

                if (liveState.activeRelayLabel.isNotBlank() && isConnected) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PalmEmeraldSoft,
                        border = BorderStroke(1.dp, PalmEmerald.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = if (liveState.activeRelayLatencyMs > 0L) {
                                "متصل الآن عبر ${liveState.activeRelayLabel} (${liveState.activeRelayLatencyMs}ms)"
                            } else {
                                "متصل الآن: ${liveState.activeRelayLabel}"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = PalmEmerald
                        )
                    }
                }

                OutlinedTextField(
                    value = usernameDraft,
                    onValueChange = { usernameDraft = it.take(36) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_tiktok_handle_input"),
                    label = { Text("يوزر تيك توك للبث") },
                    placeholder = {
                        Text(
                            "rabieealiraqi",
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr)
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                    leadingIcon = {
                        Icon(Icons.Filled.AlternateEmail, contentDescription = null, tint = PalmEmerald)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PalmEmerald,
                        unfocusedBorderColor = SandBorder,
                        focusedLabelColor = PalmEmerald,
                        cursorColor = PalmEmerald
                    )
                )

                TaraqqubTactileButton(
                    text = "اتصال تلقائي بأسرع خادم",
                    onClick = {
                        onConnectLive(usernameDraft)
                        showConnectSheet = false
                    },
                    leadingIcon = Icons.Filled.Wifi,
                    containerColor = PalmEmerald,
                    contentColor = OnEmerald,
                    height = 52.dp,
                    modifier = Modifier.testTag("connect_live_button")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaraqqubTactileButton(
                        text = "تجربة هادئة",
                        onClick = {
                            onStartSimulation(usernameDraft)
                            showConnectSheet = false
                        },
                        leadingIcon = Icons.Filled.Science,
                        containerColor = CamelGoldSoft,
                        contentColor = CamelGoldDeep,
                        borderColor = CamelGold.copy(alpha = 0.6f),
                        height = 48.dp,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_simulation_button")
                    )

                    TaraqqubTactileButton(
                        text = "اختبار زخم",
                        onClick = {
                            onStartBurstSimulation(usernameDraft)
                            showConnectSheet = false
                        },
                        leadingIcon = Icons.Filled.Bolt,
                        containerColor = SurfaceIvory,
                        contentColor = PalmEmerald,
                        lipColor = Color(0xFFD9D1C0),
                        borderColor = PalmEmerald.copy(alpha = 0.35f),
                        height = 48.dp,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_burst_simulation_button")
                    )
                }

                if (liveState.connectionError != null) {
                    val isSoftReconnect = liveState.isReconnecting
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSoftReconnect) OchreSoft else LiveCrimsonSoft,
                        border = BorderStroke(
                            1.dp,
                            if (isSoftReconnect) OchreWarning.copy(alpha = 0.35f) else LiveCrimson.copy(alpha = 0.25f)
                        )
                    ) {
                        Text(
                            text = liveState.connectionError,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSoftReconnect) OchreWarning else LiveCrimson
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun StageMetricChip(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) CamelGold.copy(alpha = 0.28f) else OnEmerald.copy(alpha = 0.08f),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) CamelGold.copy(alpha = 0.60f) else OnEmerald.copy(alpha = 0.14f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = OnEmerald,
                fontFamily = ReadexProFont,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = OnEmerald.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}
