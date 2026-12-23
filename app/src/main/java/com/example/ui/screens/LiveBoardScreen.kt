package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AnswerVisibilityState
import com.example.data.model.LiveConnectionStatus
import com.example.data.model.QueueItem
import com.example.data.model.UserProfile
import com.example.ui.components.BroadcastSafeAnswerCard
import com.example.ui.components.LiveStatusBadge
import com.example.ui.components.WinnerRankCard
import com.example.ui.state.LiveBoardState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.LiveCoral
import com.example.ui.theme.LiveCoralContainer
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SurfaceCardBorder
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun LiveBoardScreen(
    liveState: LiveBoardState,
    profile: UserProfile,
    queueItems: List<QueueItem>,
    onConnectLive: (String) -> Unit,
    onStartSimulation: (String) -> Unit,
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

    val safeIndex = if (queueItems.isEmpty()) 0 else liveState.activeQueueIndex.coerceIn(0, queueItems.lastIndex)
    val activeItem = queueItems.getOrNull(safeIndex)
    val isConnected = liveState.connectionStatus == LiveConnectionStatus.CONNECTED_LIVE ||
        liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION
    val isAnswerRevealed = liveState.answerVisibility == AnswerVisibilityState.REVEALED

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row: Brand + Live Badge + Avatar Speed Toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "ترقّب",
                        style = MaterialTheme.typography.displaySmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = "لوحة البث المباشر المحمية",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                LiveStatusBadge(status = liveState.connectionStatus)
            }
        }

        // Stream Connection Panel
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, SurfaceCardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = usernameDraft,
                            onValueChange = { usernameDraft = it.take(36) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("live_tiktok_handle_input"),
                            label = { Text("يوزر تيك توك لايف") },
                            placeholder = { Text("rabie_live") },
                            leadingIcon = {
                                Icon(Icons.Filled.AlternateEmail, contentDescription = null, tint = ElectricCyan)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = SurfaceCardBorder,
                                focusedLabelColor = ElectricCyan,
                                unfocusedLabelColor = TextSecondary
                            )
                        )
                        if (isConnected) {
                            IconButton(
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .background(LiveCoralContainer, CircleShape)
                                    .testTag("disconnect_stream_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "قطع الاتصال", tint = LiveCoral)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onConnectLive(usernameDraft) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("connect_live_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ربط مباشر", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { onStartSimulation(usernameDraft) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("start_simulation_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                Icons.Filled.Science,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("وضع التجربة", style = MaterialTheme.typography.labelLarge, color = WarningAmber)
                        }
                    }

                    AnimatedVisibility(
                        visible = liveState.connectionError != null,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LiveCoralContainer
                        ) {
                            Text(
                                text = liveState.connectionError ?: "",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = LiveCoral
                            )
                        }
                    }

                    // Explicit simulation badge notice when simulating
                    if (liveState.connectionStatus == LiveConnectionStatus.CONNECTED_SIMULATION) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF2B2009),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "وضع محاكاة وتجربة محلي — التعليقات المعروضة تجريبية لاختبار سرعة الفرز وإخفاء الإجابة.",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber
                            )
                        }
                    }
                }
            }
        }

        // Spoiler-Protected Broadcast Answer Card
        item {
            BroadcastSafeAnswerCard(
                promptLabel = activeItem?.promptLabel ?: "لا توجد جولة نشطة",
                answers = activeItem?.answers.orEmpty(),
                visibility = liveState.answerVisibility,
                roundIndexDisplay = if (queueItems.isEmpty()) "0 / 40" else "${safeIndex + 1} / ${queueItems.size}",
                onToggleReveal = onToggleReveal,
                onPeekingChanged = onPeekingChanged
            )
        }

        // Round Playback Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = if (liveState.roundRunning) onPauseRound else onStartOrResumeRound,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("play_pause_round_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (liveState.roundRunning) WarningAmber else EmeraldMatch,
                        contentColor = Color(0xFF041410)
                    )
                ) {
                    Icon(
                        imageVector = if (liveState.roundRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (liveState.roundRunning) "إيقاف الرصد" else "ابدأ الرصد",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onResetRound,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("reset_round_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SurfaceCardBorder)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "تصفير الجولة", tint = TextSecondary)
                }

                Button(
                    onClick = if (queueItems.isEmpty()) onNavigateToQueue else onCompleteAndAdvance,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("next_queue_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SurfaceElevated,
                        contentColor = ElectricCyan
                    ),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = if (queueItems.isEmpty()) "أضف إجابات" else "حفظ والتالي",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Fast Telemetry Strip + Avatar Speed Toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricTile("الفائزون", liveState.winners.size.toString(), ElectricCyan, Modifier.weight(1f))
                MetricTile("التعليقات", liveState.processedCommentsCount.toString(), TextSecondary, Modifier.weight(1f))

                FilterChip(
                    selected = !profile.showAvatars,
                    onClick = { onToggleAvatars(!profile.showAvatars) },
                    label = {
                        Text(
                            text = if (profile.showAvatars) "إخفاء الصور" else "سرعة قصوى",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (profile.showAvatars) Icons.Filled.AccountCircle else Icons.Filled.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.16f),
                        selectedLabelColor = ElectricCyan,
                        selectedLeadingIconColor = ElectricCyan,
                        containerColor = SurfaceElevated,
                        labelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("toggle_avatars_speed_chip")
                )
            }
        }

        // Live Incoming Ticker (respects spoiler masking!)
        if (liveState.latestCommentUser.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0D1524),
                    border = BorderStroke(1.dp, SurfaceCardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                        Text(
                            text = "آخر تعليق:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "${liveState.latestCommentUser}: ${liveState.latestCommentPreview}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Winners Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = "ترتيب الأسرع في الإجابة",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (isAnswerRevealed) "النصوص ظاهرة" else "مخفية عن البث",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isAnswerRevealed) EmeraldMatch else WarningAmber
                )
            }
        }

        if (liveState.winners.isEmpty()) {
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
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .background(ElectricCyan.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = if (queueItems.isEmpty()) "الطابور فارغ حالياً" else "بانتظار أول إجابة صحيحة...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (queueItems.isEmpty())
                                "انتقل إلى تبويب «الطابور» وأضف حتى 40 إجابة مشفّرة وجاهزة للبث."
                            else
                                "شغّل «وضع التجربة» أو اربط بثك المباشر، وسيظهر الفائزون فوراً بالترتيب والوقت.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(
                items = liveState.winners,
                key = { "${it.rank}_${it.uniqueUsername}" }
            ) { winner ->
                WinnerRankCard(
                    winner = winner,
                    showAvatars = profile.showAvatars,
                    answerRevealed = isAnswerRevealed
                )
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, SurfaceCardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = valueColor,
                fontFamily = ReadexProFont,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
