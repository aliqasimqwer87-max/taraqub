package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.QueueItem
import com.example.data.model.QueueItemStatus
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMatch
import com.example.ui.theme.LiveCoral
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.ReadexProFont
import com.example.ui.theme.SurfaceCardBorder
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun QueueScreen(
    queueItems: List<QueueItem>,
    activeIndex: Int,
    privacyMaskEnabled: Boolean,
    onTogglePrivacyMask: (Boolean) -> Unit,
    onAddAnswer: (promptLabel: String, rawAnswers: String) -> Unit,
    onUpdateAnswer: (item: QueueItem, promptLabel: String, rawAnswers: String) -> Unit,
    onMoveItem: (item: QueueItem, moveUp: Boolean) -> Unit,
    onDeleteItem: (item: QueueItem) -> Unit,
    onActivateItem: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<QueueItem?>(null) }
    val locallyRevealedIds = remember { mutableStateListOf<String>() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ObsidianBackground,
        floatingActionButton = {
            if (queueItems.size < 40) {
                FloatingActionButton(
                    onClick = {
                        editingItem = null
                        showEditor = true
                    },
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier.testTag("add_queue_item_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة إجابة للطابور")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "طابور الإجابات",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "تعمل تلقائياً بالتسلسل حتى 40 إجابة",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = ElectricCyan.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${queueItems.size} / 40",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan,
                                fontFamily = ReadexProFont,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (queueItems.size / 40f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = ElectricCyan,
                        trackColor = SurfaceElevated
                    )
                }
            }

            // Streamer Privacy Shield Toggle
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (privacyMaskEnabled) ElectricCyan.copy(alpha = 0.45f) else WarningAmber.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (privacyMaskEnabled) Icons.Filled.Lock else Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = if (privacyMaskEnabled) ElectricCyan else WarningAmber
                            )
                            Column {
                                Text(
                                    text = "درع خصوصية البث",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (privacyMaskEnabled) "جميع الإجابات مخفية تماماً أثناء البث" else "تنبيه: الإجابات ظاهرة على الشاشة الآن",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (privacyMaskEnabled) TextSecondary else WarningAmber
                                )
                            }
                        }
                        Switch(
                            checked = privacyMaskEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) locallyRevealedIds.clear()
                                onTogglePrivacyMask(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = ElectricCyan
                            ),
                            modifier = Modifier.testTag("queue_privacy_switch")
                        )
                    }
                }
            }

            if (queueItems.isEmpty()) {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(36.dp))
                            Text("أضف أول إجابة إلى الطابور", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "يمكنك إدخال أكثر من صيغة لنفس الإجابة (مثال: الرياض، مدينة الرياض) وتبقى مخفية عن البث حتى تختار إظهارها.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Button(
                                onClick = { editingItem = null; showEditor = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("إضافة إجابة جديدة", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(queueItems, key = { _, item -> item.id }) { idx, item ->
                    val isCurrent = idx == activeIndex
                    val isRevealedHere = !privacyMaskEnabled || locallyRevealedIds.contains(item.id)
                    val statusColor = when (item.parsedStatus) {
                        QueueItemStatus.ACTIVE -> ElectricCyan
                        QueueItemStatus.REVEALED -> WarningAmber
                        QueueItemStatus.COMPLETED -> EmeraldMatch
                        QueueItemStatus.WAITING -> TextMuted
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onActivateItem(idx) }
                            .testTag("queue_item_card_$idx"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isCurrent) Color(0xFF13243B) else SurfaceElevated,
                        border = BorderStroke(
                            if (isCurrent) 1.5.dp else 1.dp,
                            if (isCurrent) ElectricCyan.copy(alpha = 0.7f) else SurfaceCardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(statusColor.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = statusColor,
                                        fontFamily = ReadexProFont,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.promptLabel.ifBlank { "الجولة ${idx + 1}" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isRevealedHere)
                                            item.answers.joinToString("  •  ")
                                        else
                                            "●●●●●● (${item.answers.size} صيغ مخفية)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isRevealedHere) EmeraldMatch else TextMuted
                                    )
                                }

                                if (isCurrent) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ElectricCyan.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "النشطة",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row {
                                    IconButton(
                                        onClick = {
                                            if (locallyRevealedIds.contains(item.id)) locallyRevealedIds.remove(item.id)
                                            else locallyRevealedIds.add(item.id)
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isRevealedHere) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "إظهار أو إخفاء الإجابة",
                                            tint = if (isRevealedHere) WarningAmber else TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(onClick = { editingItem = item; showEditor = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = TextSecondary, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onMoveItem(item, true) }, enabled = idx > 0) {
                                        Icon(Icons.Filled.ArrowUpward, contentDescription = "تحريك للأعلى", modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onMoveItem(item, false) }, enabled = idx < queueItems.lastIndex) {
                                        Icon(Icons.Filled.ArrowDownward, contentDescription = "تحريك للأسفل", modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onDeleteItem(item) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = LiveCoral, modifier = Modifier.size(20.dp))
                                    }
                                }

                                TextButton(onClick = { onActivateItem(idx) }) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("تشغيل", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(76.dp)) }
        }
    }

    if (showEditor) {
        QueueItemEditorDialog(
            initialItem = editingItem,
            defaultLabel = "الجولة ${queueItems.size + 1}",
            maskByDefault = privacyMaskEnabled,
            onDismiss = { showEditor = false },
            onSave = { label, answersText ->
                val target = editingItem
                if (target == null) onAddAnswer(label, answersText)
                else onUpdateAnswer(target, label, answersText)
                showEditor = false
            }
        )
    }
}

@Composable
private fun QueueItemEditorDialog(
    initialItem: QueueItem?,
    defaultLabel: String,
    maskByDefault: Boolean,
    onDismiss: () -> Unit,
    onSave: (promptLabel: String, rawAnswers: String) -> Unit
) {
    var promptLabel by remember { mutableStateOf(initialItem?.promptLabel ?: defaultLabel) }
    var answersInput by remember { mutableStateOf(initialItem?.answers?.joinToString("، ") ?: "") }
    var maskInput by remember { mutableStateOf(maskByDefault) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text(
                text = if (initialItem == null) "إضافة إجابة للطابور" else "تعديل إجابة",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = promptLabel,
                    onValueChange = { promptLabel = it.take(100) },
                    label = { Text("عنوان الجولة (آمن للعرض على البث)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = SurfaceCardBorder
                    )
                )

                OutlinedTextField(
                    value = answersInput,
                    onValueChange = { answersInput = it },
                    label = { Text("الإجابات المقبولة (افصل بفاصلة ،)") },
                    placeholder = { Text("مثال: بغداد، مدينة بغداد") },
                    visualTransformation = if (maskInput) PasswordVisualTransformation() else VisualTransformation.None,
                    trailingIcon = {
                        IconButton(onClick = { maskInput = !maskInput }) {
                            Icon(
                                imageVector = if (maskInput) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = "إظهار أو إخفاء أثناء الكتابة",
                                tint = ElectricCyan
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("queue_editor_answers_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = SurfaceCardBorder
                    )
                )

                Text(
                    text = if (maskInput) "الكتابة مخفية لحمايتك أثناء البث المباشر." else "يمكنك إدخال حتى 10 صيغ مقبولة لنفس الجولة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (maskInput) ElectricCyan else TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(promptLabel, answersInput) },
                enabled = answersInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                modifier = Modifier.testTag("queue_editor_save_button")
            ) {
                Text("حفظ آمن", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextSecondary)
            }
        }
    )
}
