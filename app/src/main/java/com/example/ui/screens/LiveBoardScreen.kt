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
import com.example.ui.theme.CamelGoldSoft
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
import com.example.ui.theme.SurfaceIvory
import com.example.ui.theme.UmberSecondary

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
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Minimal Header: Official Iraqi Logo + Title + Live Badge + Avatar Speed Toggle
        item {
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
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, CamelGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = "ترقّب",
                        style = MaterialTheme.typography.headlineLarge,
                        color = EspressoInk
                    )
                }

                IconButton(
                    onClick = { onToggleAvatars(!profile.showAvatars) },
                    modifier = Modifier
                        .background(
                            if (profile.showAvatars) SurfaceIvory else PalmEmeraldSoft,
                            CircleShape
                        )
                        .testTag("toggle_avatars_speed_chip")
                ) {
                    Icon(
                        imageVector = if (profile.showAvatars) Icons.Filled.AccountCircle else Icons.Filled.Speed,
                        contentDescription = if (profile.showAvatars) "إخفاء صور المتابعين للسرعة" else "إظهار صور المتابعين",
                        tint = if (profile.showAvatars) UmberSecondary else PalmEmerald
                    )
                }
            }
        }

        // Simulation banner only when simulating
        if (liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OchreSoft,
                    border = BorderStroke(1.dp, OchreWarning.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (liveState.simulationBurstMode) {
                                "اختبار ضغط عالٍ محلي (~45 تعليق/ث) — التطبيق يعالجها بسلاسة."
                            } else {
                                "وضع تجربة محلي — التعليقات تجريبية لاختبار السرعة وحماية البث."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = OchreWarning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Hero Spoiler-Safe Answer Vault Card
        item {
            BroadcastSafeAnswerCard(
                promptLabel = activeItem?.promptLabel ?: "الجولة الحالية",
                answers = activeItem?.answers.orEmpty(),
                visibility = liveState.answerVisibility,
                roundIndexDisplay = if (queueItems.isEmpty()) "0 / 40" else "${safeIndex + 1} / ${queueItems.size}",
                onToggleReveal = onToggleReveal,
                onPeekingChanged = onPeekingChanged
            )
        }

        // Animated 3-Column Iraqi Lapis & Terracotta Winner Podium
        item {
            HeritageWinnerPodium(
                winners = liveState.winners,
                showAvatars = profile.showAvatars,
                answerRevealed = isAnswerRevealed
            )
        }

        // Clean Tactile Round Controls Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = if (liveState.roundRunning) onPauseRound else onStartOrResumeRound,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("play_pause_round_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (liveState.roundRunning) OchreSoft else PalmEmeraldSoft,
                        contentColor = if (liveState.roundRunning) OchreWarning else PalmEmerald
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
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
                        .height(48.dp)
                        .testTag("reset_round_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SandBorder)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "تصفير الجولة", tint = UmberSecondary)
                }

                Button(
                    onClick = if (queueItems.isEmpty()) onNavigateToQueue else onCompleteAndAdvance,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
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

        // Compact Expandable Stream Connector with Throughput Telemetry & Burst Stress Test
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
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
                                val speedSuffix = if (liveState.commentsPerSecond > 0) " • ${liveState.commentsPerSecond}/ث" else ""
                                Text(
                                    text = "${liveState.processedCommentsCount} تعليق مرصود • ${liveState.winners.size} فائز$speedSuffix",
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
