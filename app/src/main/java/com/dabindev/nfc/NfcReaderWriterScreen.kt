package com.dabindev.nfc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dabindev.nfc.ui.theme.NFC读写Theme
import kotlin.math.roundToInt

@Composable
fun NfcReaderWriterScreen(
    workflowMode: NfcWorkflowMode,
    scanMode: NfcScanMode,
    statusMessage: String,
    readEntries: List<ReadTagEntry>,
    leftRouteSuffixes: List<String>,
    writeItems: List<WriteQueueItem>,
    autoWrittenRouteSuffixes: List<String>,
    onWorkflowModeChange: (NfcWorkflowMode) -> Unit,
    onStartReading: () -> Unit,
    onStopScanning: () -> Unit,
    onGenerate: (startId: String, count: Int) -> Unit,
    onConvert: () -> Unit,
    onStartWriting: () -> Unit,
    onStartAutoWriting: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var startId by rememberSaveable { mutableStateOf("202600000204") }
    var countText by rememberSaveable { mutableStateOf("1") }
    var showBatchWriteConfirm by rememberSaveable { mutableStateOf(false) }
    var showAutoStartConfirm by rememberSaveable { mutableStateOf(false) }
    val count = countText.toIntOrNull() ?: 0

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Header(scanMode = scanMode, workflowMode = workflowMode)
            WorkflowSwitch(
                workflowMode = workflowMode,
                onWorkflowModeChange = onWorkflowModeChange,
            )

            if (workflowMode == NfcWorkflowMode.Batch) {
                BatchActionBar(
                    startId = startId,
                    countText = countText,
                    scanMode = scanMode,
                    statusMessage = statusMessage,
                    canConvert = leftRouteSuffixes.isNotEmpty(),
                    canWrite = writeItems.isNotEmpty(),
                    onStartIdChange = { startId = it },
                    onCountChange = { countText = it.filter(Char::isDigit).take(4) },
                    onStartReading = onStartReading,
                    onStopScanning = onStopScanning,
                    onGenerate = { onGenerate(startId, count) },
                    onConvert = onConvert,
                    onStartWriting = { showBatchWriteConfirm = true },
                    onClear = onClear,
                )
                BatchContent(
                    readEntries = readEntries,
                    leftRouteSuffixes = leftRouteSuffixes,
                    writeItems = writeItems,
                    onConvert = onConvert,
                    modifier = Modifier.weight(1f),
                )
            } else {
                AutoModeContent(
                    scanMode = scanMode,
                    statusMessage = statusMessage,
                    autoWrittenRouteSuffixes = autoWrittenRouteSuffixes,
                    onStart = { showAutoStartConfirm = true },
                    onStop = onStopScanning,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showBatchWriteConfirm) {
        ConfirmDialog(
            title = "开启批量写入",
            text = "将按右侧待写入记录匹配标签参数，匹配成功后写入对应3条数据。",
            confirmText = "开启",
            onConfirm = {
                showBatchWriteConfirm = false
                onStartWriting()
            },
            onDismiss = { showBatchWriteConfirm = false },
        )
    }

    if (showAutoStartConfirm) {
        ConfirmDialog(
            title = "开启自动模式",
            text = "识别到标签参数后会立即写入对应3条数据。",
            confirmText = "开始",
            onConfirm = {
                showAutoStartConfirm = false
                onStartAutoWriting()
            },
            onDismiss = { showAutoStartConfirm = false },
        )
    }
}

@Composable
private fun Header(
    scanMode: NfcScanMode,
    workflowMode: NfcWorkflowMode,
) {
    Surface(
        color = Color(0xFF111827),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "NFC读写",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (workflowMode == NfcWorkflowMode.Batch) {
                        "批量读取、自动转换、确认后匹配写入"
                    } else {
                        "识别参数后自动写入对应3条记录"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1),
                )
            }
            ModePill(scanMode)
        }
    }
}

@Composable
private fun ModePill(scanMode: NfcScanMode) {
    val color = when (scanMode) {
        NfcScanMode.Idle -> Color(0xFF334155)
        NfcScanMode.Reading -> Color(0xFF0369A1)
        NfcScanMode.Writing -> Color(0xFFB45309)
    }
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = color,
        contentColor = Color.White,
    ) {
        Text(
            text = scanMode.label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

@Composable
private fun WorkflowSwitch(
    workflowMode: NfcWorkflowMode,
    onWorkflowModeChange: (NfcWorkflowMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NfcWorkflowMode.entries.forEach { mode ->
            val selected = mode == workflowMode
            if (selected) {
                Button(
                    onClick = { onWorkflowModeChange(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp),
                ) {
                    Text(mode.label, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = { onWorkflowModeChange(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp),
                ) {
                    Text(mode.label, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BatchActionBar(
    startId: String,
    countText: String,
    scanMode: NfcScanMode,
    statusMessage: String,
    canConvert: Boolean,
    canWrite: Boolean,
    onStartIdChange: (String) -> Unit,
    onCountChange: (String) -> Unit,
    onStartReading: () -> Unit,
    onStopScanning: () -> Unit,
    onGenerate: () -> Unit,
    onConvert: () -> Unit,
    onStartWriting: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = startId,
                    onValueChange = onStartIdChange,
                    modifier = Modifier.weight(1f),
                    label = { Text("起始参数") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = countText,
                    onValueChange = onCountChange,
                    modifier = Modifier.weight(0.42f),
                    label = { Text("数量") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onStartReading,
                    enabled = scanMode != NfcScanMode.Reading,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                ) {
                    Text("读取", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onGenerate,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                ) {
                    Text("生成", maxLines = 1)
                }
                Button(
                    onClick = onConvert,
                    enabled = canConvert,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                ) {
                    Text("转换", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onStartWriting,
                    enabled = canWrite && scanMode != NfcScanMode.Writing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                ) {
                    Text("写入", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onStopScanning,
                    enabled = scanMode != NfcScanMode.Idle,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                ) {
                    Text("停止", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                ) {
                    Text("清空", maxLines = 1)
                }
            }

            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BatchContent(
    readEntries: List<ReadTagEntry>,
    leftRouteSuffixes: List<String>,
    writeItems: List<WriteQueueItem>,
    onConvert: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val useTwoColumns = NfcListLayoutPolicy.useSideBySidePanes(maxWidth.value.roundToInt())
        if (useTwoColumns) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LeftPanel(
                    leftRouteSuffixes = leftRouteSuffixes,
                    readEntries = readEntries,
                    canConvert = leftRouteSuffixes.isNotEmpty(),
                    onConvert = onConvert,
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight(),
                )
                RightPanel(
                    writeItems = writeItems,
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight(),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LeftPanel(
                    leftRouteSuffixes = leftRouteSuffixes,
                    readEntries = readEntries,
                    canConvert = leftRouteSuffixes.isNotEmpty(),
                    onConvert = onConvert,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
                RightPanel(
                    writeItems = writeItems,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AutoModeContent(
    scanMode: NfcScanMode,
    statusMessage: String,
    autoWrittenRouteSuffixes: List<String>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (scanMode == NfcScanMode.Writing) {
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp),
                        ) {
                            Text("停止", maxLines = 1)
                        }
                    } else {
                        Button(
                            onClick = onStart,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                        ) {
                            Text("开始", maxLines = 1)
                        }
                    }
                    Text(
                        text = "写入数量：${autoWrittenRouteSuffixes.size}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Panel(
            title = "写入记录",
            countText = "${autoWrittenRouteSuffixes.size}条",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (autoWrittenRouteSuffixes.isEmpty()) {
                EmptyState("暂无成功记录")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(autoWrittenRouteSuffixes) { routeSuffix ->
                        ListRow(
                            title = TracePayloadFactory.formatRouteSuffix(routeSuffix),
                            subtitle = "已写入",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeftPanel(
    leftRouteSuffixes: List<String>,
    readEntries: List<ReadTagEntry>,
    canConvert: Boolean,
    onConvert: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Panel(
        title = "左侧列表",
        countText = "${leftRouteSuffixes.size}条",
        modifier = modifier,
        action = {
            OutlinedButton(
                onClick = onConvert,
                enabled = canConvert,
                modifier = Modifier.heightIn(min = 36.dp),
            ) {
                Text("转换", maxLines = 1)
            }
        },
    ) {
        if (leftRouteSuffixes.isEmpty()) {
            ReadPreview(readEntries = readEntries)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(leftRouteSuffixes) { routeSuffix ->
                    ListRow(
                        title = TracePayloadFactory.formatRouteSuffix(routeSuffix),
                        subtitle = "待转换参数",
                    )
                }
            }
        }
    }
}

@Composable
private fun RightPanel(
    writeItems: List<WriteQueueItem>,
    modifier: Modifier = Modifier,
) {
    Panel(
        title = "右侧列表",
        countText = "${writeItems.size}组",
        modifier = modifier,
    ) {
        if (writeItems.isEmpty()) {
            EmptyState("暂无写入记录")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(writeItems) { item ->
                    WriteGroupRow(item)
                }
            }
        }
    }
}

@Composable
private fun Panel(
    title: String,
    countText: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (action != null) {
                    action()
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(Modifier.weight(1f)) {
                content()
            }
        }
    }
}

@Composable
private fun ReadPreview(readEntries: List<ReadTagEntry>) {
    if (readEntries.isEmpty()) {
        EmptyState("暂无读取记录")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(readEntries) { entry ->
            val subtitle = entry.traceRouteSuffixes.takeIf { it.isNotEmpty() }
                ?.joinToString(separator = "，")
                ?: "未识别到追溯参数"
            ListRow(
                title = "标签 ${entry.tagId}",
                subtitle = subtitle,
            )
        }
    }
}

@Composable
private fun ListRow(
    title: String,
    subtitle: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WriteGroupRow(item: WriteQueueItem) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, statusColor(item.status)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = TracePayloadFactory.formatRouteSuffix(item.group.routeSuffix),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(item.status)
            }

            item.group.records.forEach { record ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = record.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = record.value,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (item.message.isNotBlank()) {
                Text(
                    text = item.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatusPill(status: WriteStatus) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = statusColor(status),
        contentColor = Color.White,
    ) {
        Text(
            text = status.label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

@Composable
private fun statusColor(status: WriteStatus): Color {
    return when (status) {
        WriteStatus.Pending -> Color(0xFF64748B)
        WriteStatus.Written -> Color(0xFF15803D)
        WriteStatus.Failed -> Color(0xFFB91C1C)
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Preview(showBackground = true, widthDp = 900, heightDp = 640)
@Composable
private fun NfcReaderWriterScreenPreview() {
    NFC读写Theme {
        NfcReaderWriterScreen(
            workflowMode = NfcWorkflowMode.Batch,
            scanMode = NfcScanMode.Idle,
            statusMessage = "准备就绪",
            readEntries = listOf(
                ReadTagEntry(
                    tagId = "04A1B2C3",
                    records = listOf("https://h5.daishub.com/#/parts-trace?id=DS202600000202&source=1&type=1"),
                    traceRouteSuffixes = listOf("?id=DS202600000202&source=1&type=1"),
                ),
            ),
            leftRouteSuffixes = listOf("?id=202600000204&source=1&type=1"),
            writeItems = TracePayloadFactory.buildWriteGroups(listOf("?id=202600000204&source=1&type=1"))
                .map { WriteQueueItem(it) },
            autoWrittenRouteSuffixes = listOf("?id=202600000204&source=1&type=1"),
            onWorkflowModeChange = {},
            onStartReading = {},
            onStopScanning = {},
            onGenerate = { _, _ -> },
            onConvert = {},
            onStartWriting = {},
            onStartAutoWriting = {},
            onClear = {},
        )
    }
}
