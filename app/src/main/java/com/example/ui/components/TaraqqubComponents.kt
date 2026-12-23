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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.AnswerVisibilityState
import com.example.data.model.LiveConnectionStatus
import com.example.data.model.MatchedWinner
import com.example.ui.theme.CamelGold
import com.example.ui.theme.CamelGoldDeep
import com.example.ui.theme.CamelGoldGlow
import com.example.ui.theme.CamelGoldSoft
import com.example.ui.theme.DividerSand
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonSoft
import com.example.ui.theme.OchreSoft
import com.example.ui.theme.OchreWarning
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.PalmEmerald
import com.example.ui.theme.PalmEmeraldSoft
import com.example.ui.theme.RankBronze
import com.example.ui.theme.RankBronzeSoft
import com.example.ui.theme.RankSilver
import com.example.ui.theme.RankSilverSoft
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SandBorder
import com.example.ui.theme.SandstoneMuted
import com.example.ui.theme.SurfaceIvory
import com.example.ui.theme.SurfaceSand
import com.example.ui.theme.UmberSecondary
import com.example.ui.theme.YearOfTheCamelFont

@Composable
fun LiveStatusBadge(
    status: LiveConnectionStatus,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    val (label, dotColor, bgColor) = when (status) {
        LiveConnectionStatus.CONNECTED_LIVE -> Triple("مباشر", LiveCrimson, LiveCrimsonSoft)
        LiveConnectionStatus.CONNECTED_SIMULATION -> Triple("تجربة", OchreWarning, OchreSoft)
        LiveConnectionStatus.CONNECTING -> Triple("جارٍ الربط", PalmEmerald, PalmEmeraldSoft)
        LiveConnectionStatus.ERROR -> Triple("تنبيه", LiveCrimson, LiveCrimsonSoft)
        LiveConnectionStatus.DISCONNECTED -> Triple("غير متصل", UmberSecondary, SurfaceSand)
    }

    val isPulsing = status == LiveConnectionStatus.CONNECTED_LIVE ||
        status == LiveConnectionStatus.CONNECTED_SIMULATION ||
        status == LiveConnectionStatus.CONNECTING

    Surface(
        modifier = modifier,
        color = bgColor,
        shape = CircleShape,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.28f))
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
 * Camel Heritage Spoiler-Safe Answer Vault Card:
 * Warm ivory card with delicate gold border; keeps answers hidden on broadcast until host chooses to reveal.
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
    val isVisible = visibility != AnswerVisibilityState.MASKED
    val borderColor = when (visibility) {
        AnswerVisibilityState.MASKED -> CamelGold.copy(alpha = 0.65f)
        AnswerVisibilityState.PEEKING -> OchreWarning
        AnswerVisibilityState.REVEALED -> PalmEmerald
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 10.dp, shape = RoundedCornerShape(24.dp), ambientColor = CamelGold.copy(alpha = 0.18f), spotColor = CamelGold.copy(alpha = 0.16f)),
            shape = RoundedCornerShape(24.dp),
            color = SurfaceIvory,
            border = BorderStroke(1.2.dp, borderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top metadata row inside vault card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = promptLabel.ifBlank { "الجولة الحالية" },
                        style = MaterialTheme.typography.titleMedium,
                        color = UmberSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = CamelGoldSoft
                    ) {
                        Text(
                            text = roundIndexDisplay,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = CamelGoldDeep,
                            fontFamily = ReadexProFont,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Padlock / Eye emblem
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(
                            if (isVisible) PalmEmeraldSoft else CamelGoldSoft.copy(alpha = 0.7f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (visibility) {
                            AnswerVisibilityState.MASKED -> Icons.Filled.Lock
                            AnswerVisibilityState.PEEKING -> Icons.Filled.Visibility
                            AnswerVisibilityState.REVEALED -> Icons.Filled.Visibility
                        },
                        contentDescription = if (isVisible) "الإجابة ظاهرة" else "الإجابة مخفية عن البث",
                        tint = when (visibility) {
                            AnswerVisibilityState.MASKED -> CamelGoldDeep
                            AnswerVisibilityState.PEEKING -> OchreWarning
                            AnswerVisibilityState.REVEALED -> PalmEmerald
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                AnimatedContent(
                    targetState = visibility,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "heritage_answer_transition"
                ) { state ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (answers.isEmpty()) {
                            Text(
                                text = "الطابور فارغ حالياً",
                                style = MaterialTheme.typography.headlineSmall,
                                color = EspressoInk
                            )
                            Text(
                                text = "أضف حتى 40 إجابة من تبويب الطابور",
                                style = MaterialTheme.typography.bodySmall,
                                color = UmberSecondary
                            )
                        } else if (state == AnswerVisibilityState.MASKED) {
                            Text(
                                text = "●  ●  ●  ●  ●  ●",
                                style = MaterialTheme.typography.headlineMedium,
                                color = EspressoInk.copy(alpha = 0.75f),
                                letterSpacing = 2.sp
                            )
                            Text(
                                text = "الإجابة مخفية عن البث المباشر",
                                style = MaterialTheme.typography.titleMedium,
                                color = EspressoInk
                            )
                            Text(
                                text = "${answers.size} صيغ إجابة معتمدة للمطابقة الفورية",
                                style = MaterialTheme.typography.bodySmall,
                                color = SandstoneMuted
                            )
                        } else {
                            Text(
                                text = answers.joinToString("  •  "),
                                style = MaterialTheme.typography.displaySmall,
                                color = if (state == AnswerVisibilityState.PEEKING) OchreWarning else PalmEmerald,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (state == AnswerVisibilityState.PEEKING) "معاينة سريعة — ارفع إصبعك للإخفاء" else "الإجابة ظاهرة الآن للمشتركين",
                                style = MaterialTheme.typography.bodySmall,
                                color = UmberSecondary
                            )
                        }
                    }
                }
            }
        }

        // Signature Primary Action Button directly below card (matches Camel Heritage mockup)
        if (answers.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onToggleReveal,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(52.dp)
                        .testTag("toggle_reveal_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (visibility == AnswerVisibilityState.REVEALED) SurfaceSand else PalmEmerald,
                        contentColor = if (visibility == AnswerVisibilityState.REVEALED) EspressoInk else OnEmerald
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                ) {
                    Icon(
                        imageVector = if (visibility == AnswerVisibilityState.REVEALED) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (visibility == AnswerVisibilityState.REVEALED) "إخفاء الإجابة" else "كشف الإجابة للمشتركين",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                // Hold-to-peek warm sand pill
                Surface(
                    modifier = Modifier
                        .weight(0.65f)
                        .height(52.dp)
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
                    shape = RoundedCornerShape(16.dp),
                    color = CamelGoldSoft,
                    border = BorderStroke(1.dp, CamelGold.copy(alpha = 0.6f))
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "معاينة مؤقتة",
                            tint = CamelGoldDeep,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "معاينة",
                            style = MaterialTheme.typography.labelLarge,
                            color = CamelGoldDeep
                        )
                    }
                }
            }
        }
    }
}

/**
 * Showstopping 3-Column Camel Heritage Winner Podium (#2 Right/Left, #1 Elevated Center Gold, #3 Opposite).
 */
@Composable
fun HeritageWinnerPodium(
    winners: List<MatchedWinner>,
    showAvatars: Boolean,
    answerRevealed: Boolean,
    modifier: Modifier = Modifier
) {
    val first = winners.getOrNull(0)
    val second = winners.getOrNull(1)
    val third = winners.getOrNull(2)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SurfaceIvory,
        border = BorderStroke(1.dp, SandBorder),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) {
            // 3-column podium
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PodiumColumn(
                    winner = second,
                    rank = 2,
                    showAvatars = showAvatars,
                    modifier = Modifier.weight(1f)
                )
                PodiumColumn(
                    winner = first,
                    rank = 1,
                    showAvatars = showAvatars,
                    modifier = Modifier.weight(1.14f)
                )
                PodiumColumn(
                    winner = third,
                    rank = 3,
                    showAvatars = showAvatars,
                    modifier = Modifier.weight(1f)
                )
            }

            // Remaining winners (4+) styled with refined hairline rows & emerald check circle
            if (winners.size > 3) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = DividerSand)
                winners.drop(3).take(12).forEachIndexed { idx, w ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(PalmEmerald, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "إجابة صحيحة",
                                tint = OnEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                        }

                        if (showAvatars) {
                            SmallAvatar(w.avatarUrl, w.displayName, PalmEmerald, 30.dp)
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = w.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = EspressoInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (answerRevealed) {
                                Text(
                                    text = w.commentText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = UmberSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Text(
                            text = formatDeltaSeconds(w.deltaFromStartMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = UmberSecondary,
                            fontFamily = ReadexProFont,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (idx < winners.drop(3).take(12).lastIndex) {
                        HorizontalDivider(
                            color = DividerSand.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    winner: MatchedWinner?,
    rank: Int,
    showAvatars: Boolean,
    modifier: Modifier = Modifier
) {
    val isFirst = rank == 1
    val pedestalHeight = if (isFirst) 128.dp else if (rank == 2) 104.dp else 94.dp
    val ringColor = when (rank) {
        1 -> CamelGoldDeep
        2 -> RankSilver
        else -> RankBronze
    }
    val pedestalBrush = when (rank) {
        1 -> Brush.verticalGradient(listOf(CamelGoldSoft, CamelGoldGlow, CamelGold.copy(alpha = 0.85f)))
        2 -> Brush.verticalGradient(listOf(RankSilverSoft, Color(0xFFE3E0D8)))
        else -> Brush.verticalGradient(listOf(RankBronzeSoft, Color(0xFFE8DDD2)))
    }
    val avatarSize = if (isFirst) 58.dp else 46.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Overlapping rank number + circular avatar
        Box(contentAlignment = Alignment.TopCenter) {
            Text(
                text = "$rank",
                fontFamily = YearOfTheCamelFont,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (isFirst) 30.sp else 24.sp,
                color = ringColor.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(end = avatarSize - 10.dp)
            )
            if (showAvatars) {
                Box(modifier = Modifier.padding(top = 6.dp)) {
                    SmallAvatar(
                        avatarUrl = winner?.avatarUrl.orEmpty(),
                        displayName = winner?.displayName ?: "",
                        ringColor = ringColor,
                        size = avatarSize
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(avatarSize)
                        .background(SurfaceIvory, CircleShape)
                        .border(2.5.dp, ringColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isFirst) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = "المركز الأول", tint = CamelGoldDeep, modifier = Modifier.size(26.dp))
                    } else {
                        Text(
                            text = "#$rank",
                            fontFamily = ReadexProFont,
                            fontWeight = FontWeight.Bold,
                            color = ringColor
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                .background(pedestalBrush)
                .border(
                    width = if (isFirst) 1.dp else 0.5.dp,
                    color = ringColor.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
                )
                .padding(horizontal = 6.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (winner == null) {
                Text(
                    text = "بانتظار...",
                    style = MaterialTheme.typography.bodySmall,
                    color = UmberSecondary.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = winner.displayName,
                        style = if (isFirst) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = EspressoInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        shape = CircleShape,
                        color = SurfaceIvory.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = formatDeltaSeconds(winner.deltaFromStartMs),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = EspressoInk,
                            fontFamily = ReadexProFont,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallAvatar(
    avatarUrl: String,
    displayName: String,
    ringColor: Color,
    size: androidx.compose.ui.unit.Dp
) {
    if (avatarUrl.startsWith("https://")) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = "صورة $displayName",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(SurfaceIvory)
                .border(2.5.dp, ringColor, CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(SurfaceSand, CircleShape)
                .border(2.5.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (displayName.isBlank()) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = SandstoneMuted,
                    modifier = Modifier.size(size * 0.55f)
                )
            } else {
                Text(
                    text = displayName.take(1),
                    style = MaterialTheme.typography.titleMedium,
                    color = EspressoInk
                )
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
        shape = RoundedCornerShape(18.dp),
        color = SurfaceIvory,
        border = BorderStroke(1.dp, SandBorder)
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
                    color = PalmEmerald
                )
                Text(
                    text = "للتواصل والاستفسارات عبر تيك توك",
                    style = MaterialTheme.typography.bodySmall,
                    color = UmberSecondary
                )
            }
            OutlinedButton(
                onClick = onOpenTikTok,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CamelGold),
                modifier = Modifier.height(48.dp)
            ) {
                Text("تيك توك", style = MaterialTheme.typography.labelLarge, color = CamelGoldDeep)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "فتح صفحة المطور على تيك توك",
                    tint = CamelGoldDeep,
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
