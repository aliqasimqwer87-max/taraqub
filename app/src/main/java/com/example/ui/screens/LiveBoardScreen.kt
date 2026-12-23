package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AnswerVisibilityState
import com.example.data.model.LiveConnectionStatus
import com.example.data.model.QueueItem
import com.example.data.model.UserProfile
import com.example.ui.components.BroadcastSafeAnswerCard
import com.example.ui.components.HeritageWinnerPodium
import com.example.ui.components.LiveStatusBadge
import com.example.ui.state.LiveBoardState
import com.example.ui.theme.AlabasterCanvas
import com.example.ui.theme.CamelGold
import com.example.ui.theme.CamelGoldDeep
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
    onToggleReveal: () -> Unit,
    onPeekingChanged: (Boolean) -> Unit,
    onCompleteAndAdvance: () -> Unit,
    onToggleAvatars: (Boolean) -> Unit,
    onNavigateToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var usernameDraft by remember(profile.tiktokUsername, liveState.connectedUsername) {
        mutableStateOf(liveState.connectedUsername.ifBlank { profile.tiktokUsername })
    }
    var showStreamControls by remember { mutableStateOf(false) }

    val safeIndex = if (queueItems.isEmpty()) 0 else liveState.activeQueueIndex.coerceIn(0, queueItems.lastIndex)
    val activeItem = queueItems.getOrNull(safeIndex)
    val isConnected = liveState.connectionStatus == LiveConnectionStatus.CONNECTED_LIVE ||
        liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION
    val isAnswerRevealed = liveState.answerVisibility == AnswerVisibilityState.REVEALED

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AlabasterCanvas),
        contentPadding = PaddingValues(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Signature Edge-to-Edge Midnight Tigris Lapis Broadcast Stage
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(stageBottomArcShape(26.dp))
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
                        .padding(top = 12.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Stage Top Header Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveStatusBadge(status = liveState.connectionStatus)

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
                            onClick = { onToggleAvatars(!profile.showAvatars) },
                            modifier = Modifier
                                .background(
                                    if (profile.showAvatars) OnEmerald.copy(alpha = 0.12f) else CamelGold.copy(alpha = 0.28f),
                                    CircleShape
                                )
                                .testTag("toggle_avatars_speed_chip")
                        ) {
                            Icon(
                                imageVector = if (profile.showAvatars) Icons.Filled.AccountCircle else Icons.Filled.Speed,
                                contentDescription = if (profile.showAvatars) "إخفاء صور المتابعين للسرعة" else "إظهار صور المتابعين",
                                tint = OnEmerald
                            )
                        }
                    }

                    // Compact Live Telemetry Strip (only crisp key metrics)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StageMetricChip(
                            label = "المرصود",
                            value = "${liveState.processedCommentsCount}",
                            modifier = Modifier.weight(1f)
                        )
                        StageMetricChip(
                            label = "السرعة",
                            value = if (liveState.commentsPerSecond > 0) "${liveState.commentsPerSecond}/ث" else "جاهز",
                            modifier = Modifier.weight(1f)
                        )
                        StageMetricChip(
                            label = "الحماية",
                            value = if (liveState.screenPrivacyEnabled) "مقفل" else "محمي",
                            highlight = liveState.screenPrivacyEnabled,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Simulation Badge inside stage when testing
                    if (liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OchreWarning.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, OchreWarning.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (liveState.simulationBurstMode) {
                                    "اختبار ضغط عالٍ محلي (~45 تعليق/ث) — المطابقة تعمل بالذاكرة الفورية."
                                } else {
                                    "وضع تجربة محلي — التعليقات المعروضة تجريبية لاختبار البث."
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = OnEmerald
                            )
                        }
                    }

                    // Broadcast-Safe Answer Vault Card framed on the Midnight Lapis stage
                    BroadcastSafeAnswerCard(
                        promptLabel = activeItem?.promptLabel ?: "الجولة الحالية",
                        answers = activeItem?.answers.orEmpty(),
                        visibility = liveState.answerVisibility,
                        roundIndexDisplay = if (queueItems.isEmpty()) "0 / 40" else "${safeIndex + 1} / ${queueItems.size}",
                        onToggleReveal = onToggleReveal,
                        onPeekingChanged = onPeekingChanged
                    )
                }
            }
        }

        // Sculpted 3-Column Iraqi Podium directly below the stage
        item {
            HeritageWinnerPodium(
                winners = liveState.winners,
                showAvatars = profile.showAvatars,
                answerRevealed = isAnswerRevealed,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }

        // Crisp Broadcast Controls Dock
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = if (liveState.roundRunning) onPauseRound else onStartOrResumeRound,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(50.dp)
                        .testTag("play_pause_round_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (liveState.roundRunning) OchreSoft else PalmEmerald,
                        contentColor = if (liveState.roundRunning) OchreWarning else OnEmerald
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp)
                ) {
                    Icon(
                        imageVector = if (liveState.roundRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (liveState.roundRunning) "إيقاف" else "بدء الرصد",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onResetRound,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("reset_round_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SandBorder)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "تصفير الجولة", tint = UmberSecondary)
                }

                Button(
                    onClick = if (queueItems.isEmpty()) onNavigateToQueue else onCompleteAndAdvance,
                    enabled = !liveState.isSavingRound,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(50.dp)
                        .testTag("next_queue_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceIvory,
                        contentColor = EspressoInk
                    ),
                    border = BorderStroke(1.dp, SandBorder),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp)
                ) {
                    Text(
                        text = if (queueItems.isEmpty()) "إضافة إجابات" else "حفظ والتالي",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Expandable Encrypted Stream Connector + Burst Stress Test
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .animateContentSize(spring(dampingRatio = Spring.DampingRatioNoBouncy)),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceIvory,
                border = BorderStroke(1.dp, SandBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showStreamControls = !showStreamControls },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(PalmEmeraldSoft, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, tint = PalmEmerald, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = if (usernameDraft.isBlank()) "ربط بث تيك توك لايف" else "@$usernameDraft",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EspressoInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${liveState.winners.size} فائز مسجّل • اضغط للتحكم بالاتصال",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = UmberSecondary,
                                    fontFamily = ReadexProFont
                                )
                            }
                        }

                        if (isConnected) {
                            IconButton(
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .background(LiveCrimsonSoft, CircleShape)
                                    .testTag("disconnect_stream_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "قطع الاتصال", tint = LiveCrimson, modifier = Modifier.size(18.dp))
                            }
                        } else {
                            Icon(
                                imageVector = if (showStreamControls) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = "عرض خيارات الربط",
                                tint = UmberSecondary
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showStreamControls || (!isConnected && liveState.connectionError != null),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = usernameDraft,
                                onValueChange = { usernameDraft = it.take(36) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("live_tiktok_handle_input"),
                                label = { Text("يوزر تيك توك للبث") },
                                placeholder = { Text("rabie_live") },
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

                            Button(
                                onClick = {
                                    onConnectLive(usernameDraft)
                                    showStreamControls = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("connect_live_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PalmEmerald,
                                    contentColor = OnEmerald
                                )
                            ) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ربط بث مباشر مشفّر (wss://)", style = MaterialTheme.typography.labelLarge)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onStartSimulation(usernameDraft)
                                        showStreamControls = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("start_simulation_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CamelGold)
                                ) {
                                    Icon(Icons.Filled.Science, contentDescription = null, tint = CamelGoldDeep, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تجربة هادئة", style = MaterialTheme.typography.labelLarge, color = CamelGoldDeep)
                                }

                                OutlinedButton(
                                    onClick = {
                                        onStartBurstSimulation(usernameDraft)
                                        showStreamControls = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("start_burst_simulation_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, PalmEmerald.copy(alpha = 0.45f))
                                ) {
                                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = PalmEmerald, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("اختبار زخم", style = MaterialTheme.typography.labelLarge, color = PalmEmerald)
                                }
                            }

                            if (liveState.connectionError != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LiveCrimsonSoft
                                ) {
                                    Text(
                                        text = liveState.connectionError,
                                        modifier = Modifier.padding(10.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LiveCrimson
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
private fun StageMetricChip(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) CamelGold.copy(alpha = 0.25f) else OnEmerald.copy(alpha = 0.08f),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) CamelGold.copy(alpha = 0.55f) else OnEmerald.copy(alpha = 0.14f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = OnEmerald,
                fontFamily = ReadexProFont,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = OnEmerald.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}
