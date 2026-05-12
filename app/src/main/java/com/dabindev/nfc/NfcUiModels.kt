package com.dabindev.nfc

enum class NfcScanMode(val label: String) {
    Idle("待机"),
    Reading("读取中"),
    Writing("写入中"),
}

enum class NfcWorkflowMode(val label: String) {
    Batch("批量模式"),
    Auto("自动模式"),
}

enum class WriteStatus(val label: String) {
    Pending("待写入"),
    Written("已写入"),
    Failed("失败"),
}

data class ReadTagEntry(
    val tagId: String,
    val records: List<String>,
    val traceRouteSuffixes: List<String>,
)

data class WriteQueueItem(
    val group: TraceWriteGroup,
    val status: WriteStatus = WriteStatus.Pending,
    val message: String = "",
)
