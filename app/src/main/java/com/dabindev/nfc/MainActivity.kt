package com.dabindev.nfc

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dabindev.nfc.ui.theme.NFC读写Theme
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val nfcBusy = AtomicBoolean(false)

    @Volatile
    private var activeScanMode = NfcScanMode.Idle

    @Volatile
    private var activeWorkflowMode = NfcWorkflowMode.Batch

    private var workflowMode by mutableStateOf(NfcWorkflowMode.Batch)
    private var scanMode by mutableStateOf(NfcScanMode.Idle)
    private var statusMessage by mutableStateOf("准备就绪")
    private val readEntries = mutableStateListOf<ReadTagEntry>()
    private val leftRouteSuffixes = mutableStateListOf<String>()
    private val writeItems = mutableStateListOf<WriteQueueItem>()
    private val autoWrittenRouteSuffixes = mutableStateListOf<String>()
    private var nextWriteIndex = 0
    private var lastHandledTagId: String? = null
    private var lastHandledAtMillis = 0L

    private sealed class WriteAttemptResult {
        data class Success(
            val index: Int,
            val item: WriteQueueItem,
            val tagId: String,
        ) : WriteAttemptResult()

        data class Failed(
            val index: Int,
            val item: WriteQueueItem,
            val error: Throwable,
        ) : WriteAttemptResult()

        data class NoMatch(
            val tagId: String,
            val routeSuffixes: List<String>,
        ) : WriteAttemptResult()

        data class ReadFailed(
            val tagId: String,
            val error: Throwable,
        ) : WriteAttemptResult()

        object Completed : WriteAttemptResult()
    }

    private sealed class AutoWriteAttemptResult {
        data class Success(
            val routeSuffix: String,
            val tagId: String,
        ) : AutoWriteAttemptResult()

        data class NoTraceId(
            val tagId: String,
        ) : AutoWriteAttemptResult()

        data class ReadFailed(
            val tagId: String,
            val error: Throwable,
        ) : AutoWriteAttemptResult()

        data class WriteFailed(
            val routeSuffix: String,
            val error: Throwable,
        ) : AutoWriteAttemptResult()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        enableEdgeToEdge()

        setContent {
            NFC读写Theme {
                NfcReaderWriterScreen(
                    workflowMode = workflowMode,
                    scanMode = scanMode,
                    statusMessage = statusMessage,
                    readEntries = readEntries,
                    leftRouteSuffixes = leftRouteSuffixes,
                    writeItems = writeItems,
                    autoWrittenRouteSuffixes = autoWrittenRouteSuffixes,
                    onWorkflowModeChange = ::selectWorkflowMode,
                    onStartReading = ::startReading,
                    onStopScanning = ::stopScanning,
                    onGenerate = ::generateLeftIds,
                    onConvert = ::convertToWriteGroups,
                    onStartWriting = ::startBatchWriting,
                    onStartAutoWriting = ::startAutoWriting,
                    onClear = ::clearAll,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (activeScanMode != NfcScanMode.Idle) {
            enableReaderMode()
        }
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    private fun startReading() {
        if (!ensureNfcReady()) return

        activeWorkflowMode = NfcWorkflowMode.Batch
        workflowMode = NfcWorkflowMode.Batch
        updateScanMode(NfcScanMode.Reading)
        statusMessage = "批量读取已开启，识别成功后会自动生成右侧写入记录"
    }

    private fun startBatchWriting() {
        if (writeItems.isEmpty()) {
            statusMessage = "请先读取或生成右侧写入记录"
            return
        }
        if (!ensureNfcReady()) return

        val pendingIndex = writeItems.indexOfFirst { it.status != WriteStatus.Written }
        if (pendingIndex < 0) {
            statusMessage = "全部记录已经写入完成"
            return
        }

        nextWriteIndex = pendingIndex
        activeWorkflowMode = NfcWorkflowMode.Batch
        workflowMode = NfcWorkflowMode.Batch
        updateScanMode(NfcScanMode.Writing)
        statusMessage = "批量写入已开启，将先读取标签参数并匹配右侧记录"
    }

    private fun startAutoWriting() {
        if (!ensureNfcReady()) return

        activeWorkflowMode = NfcWorkflowMode.Auto
        workflowMode = NfcWorkflowMode.Auto
        updateScanMode(NfcScanMode.Writing)
        statusMessage = "自动模式已开启，识别到参数后会立即写入对应3条记录"
    }

    private fun selectWorkflowMode(mode: NfcWorkflowMode) {
        if (mode == workflowMode) return

        updateScanMode(NfcScanMode.Idle)
        activeWorkflowMode = mode
        workflowMode = mode
        statusMessage = when (mode) {
            NfcWorkflowMode.Batch -> "已切换到批量模式"
            NfcWorkflowMode.Auto -> "已切换到自动模式"
        }
    }

    private fun stopScanning() {
        updateScanMode(NfcScanMode.Idle)
        statusMessage = "已停止NFC扫描"
    }

    private fun clearAll() {
        updateScanMode(NfcScanMode.Idle)
        readEntries.clear()
        leftRouteSuffixes.clear()
        writeItems.clear()
        autoWrittenRouteSuffixes.clear()
        nextWriteIndex = 0
        statusMessage = "已清空当前批次数据"
    }

    private fun generateLeftIds(startId: String, count: Int) {
        val routeSuffixesFromReads = readEntries
            .flatMap { entry -> entry.traceRouteSuffixes }
            .distinct()

        val generatedRouteSuffixes = if (routeSuffixesFromReads.isNotEmpty()) {
            routeSuffixesFromReads
        } else {
            runCatching { TracePayloadFactory.buildSequentialRouteSuffixes(startId, count) }
                .getOrElse { error ->
                    statusMessage = error.message ?: "生成失败"
                    return
                }
        }

        if (generatedRouteSuffixes.isEmpty()) {
            statusMessage = "没有可生成的参数"
            return
        }

        leftRouteSuffixes.clear()
        leftRouteSuffixes.addAll(generatedRouteSuffixes)
        rebuildWriteItems(generatedRouteSuffixes)
        statusMessage = "已生成左侧列表和右侧写入记录：${generatedRouteSuffixes.size}组"
    }

    private fun convertToWriteGroups() {
        if (leftRouteSuffixes.isEmpty()) {
            statusMessage = "左侧列表为空，无法转换"
            return
        }

        rebuildWriteItems(leftRouteSuffixes)
        statusMessage = "已生成右侧写入记录：${writeItems.size}组"
    }

    private fun rebuildWriteItems(routeSuffixes: List<String>) {
        writeItems.clear()
        writeItems.addAll(TracePayloadFactory.buildWriteQueueItems(routeSuffixes))
        nextWriteIndex = 0
    }

    private fun ensureNfcReady(): Boolean {
        val adapter = nfcAdapter
        if (adapter == null) {
            statusMessage = "当前设备不支持NFC"
            return false
        }
        if (!adapter.isEnabled) {
            statusMessage = "请先在系统设置中打开NFC"
            return false
        }
        return true
    }

    private fun updateScanMode(mode: NfcScanMode) {
        activeScanMode = mode
        scanMode = mode
        if (mode == NfcScanMode.Idle) {
            nfcAdapter?.disableReaderMode(this)
        } else {
            enableReaderMode()
        }
    }

    private fun enableReaderMode() {
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NFC_BARCODE

        nfcAdapter?.enableReaderMode(
            this,
            { tag -> handleTag(tag) },
            flags,
            null,
        )
    }

    private fun handleTag(tag: Tag) {
        val tagId = NfcTagCodec.tagIdHex(tag)
        if (isRepeatedTag(tagId)) return
        if (!nfcBusy.compareAndSet(false, true)) return

        try {
            when (activeScanMode) {
                NfcScanMode.Reading -> handleRead(tag)
                NfcScanMode.Writing -> when (activeWorkflowMode) {
                    NfcWorkflowMode.Batch -> handleBatchWrite(tag)
                    NfcWorkflowMode.Auto -> handleAutoWrite(tag)
                }
                NfcScanMode.Idle -> Unit
            }
        } finally {
            nfcBusy.set(false)
        }
    }

    private fun isRepeatedTag(tagId: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        val repeated = tagId == lastHandledTagId && now - lastHandledAtMillis < 4_000L
        if (!repeated) {
            lastHandledTagId = tagId
            lastHandledAtMillis = now
        }
        return repeated
    }

    private fun handleRead(tag: Tag) {
        val result = runCatching { NfcTagCodec.read(tag) }
        runOnUiThread {
            result
                .onSuccess { readResult ->
                    val routeSuffixes = TracePayloadFactory.extractTraceRouteSuffixes(readResult.records)
                    val updatedLeftRouteSuffixes = TracePayloadFactory.appendReadTraceRouteSuffixes(
                        existingRouteSuffixes = leftRouteSuffixes,
                        readRouteSuffixes = routeSuffixes,
                    )
                    readEntries.add(
                        ReadTagEntry(
                            tagId = readResult.tagId,
                            records = readResult.records,
                            traceRouteSuffixes = routeSuffixes,
                        ),
                    )
                    if (updatedLeftRouteSuffixes != leftRouteSuffixes) {
                        leftRouteSuffixes.clear()
                        leftRouteSuffixes.addAll(updatedLeftRouteSuffixes)
                        rebuildWriteItems(updatedLeftRouteSuffixes)
                    }
                    statusMessage = if (routeSuffixes.isEmpty()) {
                        "已读取标签${readResult.tagId}，未识别到追溯参数"
                    } else {
                        "已读取标签${readResult.tagId}：${routeSuffixes.joinToString()}，已生成右侧记录${writeItems.size}组"
                    }
                }
                .onFailure { error ->
                    statusMessage = "读取失败：${error.message ?: error::class.java.simpleName}"
                }
        }
    }

    private fun handleBatchWrite(tag: Tag) {
        val result = attemptMatchedWrite(tag, writeItems.toList())

        runOnUiThread {
            when (result) {
                WriteAttemptResult.Completed -> {
                    updateScanMode(NfcScanMode.Idle)
                    statusMessage = "全部记录已经写入完成"
                }

                is WriteAttemptResult.Success -> {
                    writeItems[result.index] = result.item.copy(
                        status = WriteStatus.Written,
                        message = "已写入标签${result.tagId}",
                    )
                    nextWriteIndex = writeItems.indexOfFirst { item ->
                        item.status != WriteStatus.Written
                    }.takeIf { index -> index >= 0 } ?: writeItems.size
                    if (nextWriteIndex >= writeItems.size) {
                        updateScanMode(NfcScanMode.Idle)
                        statusMessage = "全部写入完成"
                    } else {
                        statusMessage = "已写入${result.item.group.routeSuffix}，继续贴近待写入标签"
                    }
                }

                is WriteAttemptResult.Failed -> {
                    writeItems[result.index] = result.item.copy(
                        status = WriteStatus.Failed,
                        message = "写入失败：${result.error.message ?: result.error::class.java.simpleName}",
                    )
                    nextWriteIndex = result.index
                    statusMessage = "写入失败，参数${result.item.group.routeSuffix}仍待处理"
                }

                is WriteAttemptResult.NoMatch -> {
                    statusMessage = if (result.routeSuffixes.isEmpty()) {
                        "已读取标签${result.tagId}，未识别到追溯参数，未写入"
                    } else {
                        "标签${result.tagId}参数${result.routeSuffixes.joinToString()}未匹配右侧待写入记录，未写入"
                    }
                }

                is WriteAttemptResult.ReadFailed -> {
                    statusMessage = "读取标签${result.tagId}失败，未写入：${result.error.message ?: result.error::class.java.simpleName}"
                }
            }
        }
    }

    private fun handleAutoWrite(tag: Tag) {
        val result = attemptAutoWrite(tag)

        runOnUiThread {
            when (result) {
                is AutoWriteAttemptResult.Success -> {
                    val updatedRouteSuffixes = TracePayloadFactory.appendAutoWrittenRouteSuffix(
                        existingRouteSuffixes = autoWrittenRouteSuffixes,
                        writtenRouteSuffix = result.routeSuffix,
                    )
                    autoWrittenRouteSuffixes.clear()
                    autoWrittenRouteSuffixes.addAll(updatedRouteSuffixes)
                    statusMessage = "已自动写入${result.routeSuffix}，累计${autoWrittenRouteSuffixes.size}条"
                }

                is AutoWriteAttemptResult.NoTraceId -> {
                    statusMessage = "已读取标签${result.tagId}，未识别到追溯参数，未写入"
                }

                is AutoWriteAttemptResult.ReadFailed -> {
                    statusMessage = "读取标签${result.tagId}失败，未写入：${result.error.message ?: result.error::class.java.simpleName}"
                }

                is AutoWriteAttemptResult.WriteFailed -> {
                    statusMessage = "自动写入${result.routeSuffix}失败：${result.error.message ?: result.error::class.java.simpleName}"
                }
            }
        }
    }

    private fun attemptMatchedWrite(
        tag: Tag,
        itemsSnapshot: List<WriteQueueItem>,
    ): WriteAttemptResult {
        if (itemsSnapshot.none { item -> item.status != WriteStatus.Written }) {
            return WriteAttemptResult.Completed
        }

        val fallbackTagId = NfcTagCodec.tagIdHex(tag)
        val readResult = try {
            NfcTagCodec.read(tag)
        } catch (error: Throwable) {
            return WriteAttemptResult.ReadFailed(fallbackTagId, error)
        }

        val routeSuffixes = TracePayloadFactory.extractTraceRouteSuffixes(readResult.records)
        val targetIndex = TracePayloadFactory.findMatchingWriteItemIndex(
            writeItems = itemsSnapshot,
            records = readResult.records,
        ) ?: return WriteAttemptResult.NoMatch(
            tagId = readResult.tagId,
            routeSuffixes = routeSuffixes,
        )
        val item = itemsSnapshot[targetIndex]

        return try {
            NfcTagCodec.write(tag, item.group)
            WriteAttemptResult.Success(
                index = targetIndex,
                item = item,
                tagId = readResult.tagId,
            )
        } catch (error: Throwable) {
            WriteAttemptResult.Failed(
                index = targetIndex,
                item = item,
                error = error,
            )
        }
    }

    private fun attemptAutoWrite(tag: Tag): AutoWriteAttemptResult {
        val fallbackTagId = NfcTagCodec.tagIdHex(tag)
        val readResult = try {
            NfcTagCodec.read(tag)
        } catch (error: Throwable) {
            return AutoWriteAttemptResult.ReadFailed(fallbackTagId, error)
        }

        val routeSuffix = TracePayloadFactory.extractTraceRouteSuffixes(readResult.records)
            .firstOrNull()
            ?: return AutoWriteAttemptResult.NoTraceId(readResult.tagId)
        val group = TracePayloadFactory.buildWriteGroup(routeSuffix)

        return try {
            NfcTagCodec.write(tag, group)
            AutoWriteAttemptResult.Success(
                routeSuffix = routeSuffix,
                tagId = readResult.tagId,
            )
        } catch (error: Throwable) {
            AutoWriteAttemptResult.WriteFailed(
                routeSuffix = routeSuffix,
                error = error,
            )
        }
    }
}
