package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.AnswerVisibilityState
import com.example.data.model.LiveConnectionStatus
import com.example.data.model.MatchedWinner
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.LiveCoral
import com.example.ui.theme.LiveCoralContainer
import com.example.ui.theme.RankBronze
import com.example.ui.theme.RankGold
import com.example.ui.theme.RankGoldContainer
import com.example.ui.theme.RankSilver
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SurfaceCardBorder
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun LiveStatusBadge(
    status: LiveConnectionStatus,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    val (label, dotColor, bgColor) = when (status) {
        LiveConnectionStatus.CONNECTED_LIVE -> Triple("مباشر الآن", LiveCoral, LiveCoralContainer)
        LiveConnectionStatus.CONNECTED_SIMULATION -> Triple("وضع تجربة", WarningAmber, Color(0xFF332609))
        LiveConnectionStatus.CONNECTING -> Triple("جارٍ الاتصال...", ElectricCyan, SurfaceElevated)
        LiveConnectionStatus.ERROR -> Triple("تنبيه اتصال", LiveCoral, LiveCoralContainer)
        LiveConnectionStatus.DISCONNECTED -> Triple("غير متصل", TextMuted, SurfaceElevated)
    }

    val isPulsing = status == LiveConnectionStatus.CONNECTED_LIVE ||
        status == LiveConnectionStatus.CONNECTED_SIMULATION ||
        status == LiveConnectionStatus.CONNECTING

    Surface(
        modifier = modifier,
        color = bgColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(if (isPulsing) pulseAlpha else 1f)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = dotColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Broadcast-Safe Answer Shield Card:
 * Answers remain strictly hidden by default so TikTok Live viewers cannot cheat.
 */
@Composable
fun BroadcastSafeAnswerCard(
    promptLabel: String,
    answers: List<String>,
    visibility: AnswerVisibilityState,
    roundIndexDisplay: String,
    onToggleReveal: () -> Unit,
    onPeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isVisibleToScreen = visibility != AnswerVisibilityState.MASKED
    val borderColor = when (visibility) {
        AnswerVisibilityState.MASKED -> SurfaceCardBorder
        AnswerVisibilityState.PEEKING -> WarningAmber.copy(alpha = 0.8f)
        AnswerVisibilityState.REVEALED -> EmeraldMatch.copy(alpha = 0.85f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.5.dp, borderColor),
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF17243A),
                            Color(0xFF0E1626)
                        )
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isVisibleToScreen) Icons.Filled.Visibility else Icons.Filled.Lock,
                        contentDescription = if (isVisibleToScreen) "الإجابة ظاهرة" else "الإجابة مخفية عن البث",
                        tint = if (isVisibleToScreen) EmeraldMatch else ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = promptLabel.ifBlank { "الجولة الحالية" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = ElectricCyan.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = roundIndexDisplay,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        fontFamily = ReadexProFont,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Strictly gated answer content
            AnimatedContent(
                targetState = visibility,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "spoiler_mask_transition"
            ) { state ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (state == AnswerVisibilityState.MASKED) Color(0xFF0A101D)
                            else if (state == AnswerVisibilityState.PEEKING) Color(0xFF2B2009)
                            else EmeraldContainer
                        )
                        .border(
                            1.dp,
                            if (state == AnswerVisibilityState.MASKED) SurfaceCardBorder
                            else if (state == AnswerVisibilityState.PEEKING) WarningAmber.copy(alpha = 0.4f)
                            else EmeraldMatch.copy(alpha = 0.45f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (answers.isEmpty()) {
                        Text(
                            text = "لا توجد إجابة محددة — أضف إجاباتك في الطابور",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else if (state == AnswerVisibilityState.MASKED) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "● ● ● ● ● ●",
                                style = MaterialTheme.typography.headlineMedium,
                                color = ElectricCyan.copy(alpha = 0.75f),
                                letterSpacing = 4.sp
                            )
                            Text(
                                text = "الإجابة مخفية لحماية البث المباشر (${answers.size} صيغ مقبولة)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = answers.joinToString("  •  "),
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (state == AnswerVisibilityState.PEEKING) WarningAmber else EmeraldMatch
                            )
                            Text(
                                text = if (state == AnswerVisibilityState.PEEKING) "معاينة مؤقتة — ارفع إصبعك للإخفاء" else "الإجابة ظاهرة الآن للجميع",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            if (answers.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Explicit Reveal / Hide Button
                    Button(
                        onClick = onToggleReveal,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_reveal_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (visibility == AnswerVisibilityState.REVEALED) SurfaceCardBorder else ElectricCyan,
                            contentColor = if (visibility == AnswerVisibilityState.REVEALED) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = if (visibility == AnswerVisibilityState.REVEALED) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (visibility == AnswerVisibilityState.REVEALED) "إخفاء الإجابة" else "إظهار الإجابة",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Hold-to-Peek privacy button
                    Surface(
                        modifier = Modifier
                            .weight(0.85f)
                            .height(48.dp)
                            .testTag("peek_answer_button")
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        onPeekingChanged(true)
                                        tryAwaitRelease()
                                        onPeekingChanged(false)
                                    }
                                )
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF142033),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "اضغط مطولاً للمعاينة",
                                tint = WarningAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "معاينة بالضغط",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarningAmber
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WinnerRankCard(
    winner: MatchedWinner,
    showAvatars: Boolean,
    answerRevealed: Boolean,
    modifier: Modifier = Modifier
) {
    val rankColor = when (winner.rank) {
        1 -> RankGold
        2 -> RankSilver
        3 -> RankBronze
        else -> ElectricCyan
    }
    val cardBg = if (winner.rank == 1) RankGoldContainer.copy(alpha = 0.45f) else SurfaceElevated

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("winner_rank_card_${winner.rank}"),
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(
            width = if (winner.rank == 1) 1.5.dp else 1.dp,
            color = if (winner.rank == 1) RankGold.copy(alpha = 0.6f) else SurfaceCardBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Rank medal badge
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(rankColor.copy(alpha = 0.16f), CircleShape)
                    .border(1.dp, rankColor.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (winner.rank == 1) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = "المركز الأول",
                        tint = RankGold,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = "#${winner.rank}",
                        style = MaterialTheme.typography.labelMedium,
                        color = rankColor,
                        fontFamily = ReadexProFont,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Optional cached viewer avatar (can be hidden instantly for ultra-fast mode)
            if (showAvatars) {
                if (winner.avatarUrl.startsWith("https://")) {
                    AsyncImage(
                        model = winner.avatarUrl,
                        contentDescription = "صورة ${winner.displayName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.dp, rankColor.copy(alpha = 0.5f), CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(0xFF1E2D47), CircleShape)
                            .border(1.dp, rankColor.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = winner.displayName.take(1),
                            style = MaterialTheme.typography.titleMedium,
                            color = rankColor
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = winner.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "@${winner.uniqueUsername}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Mask winner's comment text while host keeps the answer hidden on live stream
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldMatch,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (answerRevealed) winner.commentText else "إجابة صحيحة — مخفية حتى الكشف",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (answerRevealed) TextSecondary else EmeraldMatch,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Arrival speed delta pill
            Column(horizontalAlignment = Alignment.End) {
                val secondsFormatted = formatDeltaSeconds(winner.deltaFromStartMs)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = rankColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = rankColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = secondsFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            color = rankColor,
                            fontFamily = ReadexProFont,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (winner.rank > 1) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "+${formatDeltaSeconds(winner.deltaFromFirstMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontFamily = ReadexProFont
                    )
                }
            }
        }
    }
}

@Composable
fun DeveloperAttributionFooter(
    onOpenTikTok: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenTikTok)
            .testTag("developer_attribution_card"),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceElevated.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, SurfaceCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "من تطوير ربيع العراقي",
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan
                )
                Text(
                    text = "اضغط للتواصل والاستفسارات عبر تيك توك",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            OutlinedButton(
                onClick = onOpenTikTok,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                modifier = Modifier.height(48.dp)
            ) {
                Text("تيك توك", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "فتح صفحة المطور على تيك توك",
                    tint = ElectricCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

fun formatDeltaSeconds(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    return if (safeMs < 1000L) {
        "${safeMs}ms"
    } else {
        val sec = safeMs / 1000.0
        String.format(java.util.Locale.US, "%.2fs", sec)
    }
}
