package com.dabindev.nfc

data class TraceWriteRecord(
    val label: String,
    val value: String,
)

data class TraceWriteGroup(
    val routeSuffix: String,
    val records: List<TraceWriteRecord>,
)

object TracePayloadFactory {
    private const val WebBasePath = "https://h5.daishub.com/#/parts-trace"
    private const val AppUriPath = "daishubao://parts-trace"
    private const val AndroidPackageName = "com.tongji.cloud"
    private val PartsTraceSuffixPattern = Regex("""/parts-trace([^\s]*)""", RegexOption.IGNORE_CASE)
    private val IdParameterPattern = Regex("""([?&]id=)([^&#\s]+)""", RegexOption.IGNORE_CASE)
    private val SequentialIdPattern = Regex("""^(DS)?(\d+)$""", RegexOption.IGNORE_CASE)

    fun extractTraceRouteSuffix(text: String): String? {
        val suffix = PartsTraceSuffixPattern.find(text)
            ?.groupValues
            ?.getOrNull(1)
            ?: return null

        return suffix.trim().takeIf { it.isNotEmpty() && it != "?" }
    }

    fun formatRouteSuffix(routeSuffix: String): String {
        return toRouteSuffix(routeSuffix).removePrefix("?")
    }

    fun extractTraceRouteSuffixes(records: List<String>): List<String> {
        return records
            .mapNotNull { record -> extractTraceRouteSuffix(record) }
            .distinct()
    }

    fun buildSequentialRouteSuffixes(startValue: String, count: Int): List<String> {
        if (count <= 0) return emptyList()

        val routeSuffix = toRouteSuffix(startValue)
        val idMatch = IdParameterPattern.find(routeSuffix)
            ?: throw IllegalArgumentException("起始参数必须包含id")
        val rawId = idMatch.groupValues[2]
        val idParts = SequentialIdPattern.matchEntire(rawId)
            ?: throw IllegalArgumentException("起始编号必须是数字或DS加数字")
        val prefix = idParts.groupValues[1]
        val digits = idParts.groupValues[2]

        val start = digits.toLong()
        val idRange = idMatch.groups[2]?.range
            ?: throw IllegalArgumentException("起始参数必须包含id")
        return List(count) { index ->
            val nextId = prefix + (start + index).toString().padStart(digits.length, '0')
            routeSuffix.replaceRange(idRange, nextId)
        }
    }

    fun buildWriteGroups(routeSuffixes: List<String>): List<TraceWriteGroup> {
        return routeSuffixes.map { buildWriteGroup(it) }
    }

    fun buildWriteQueueItems(routeSuffixes: List<String>): List<WriteQueueItem> {
        return buildWriteGroups(routeSuffixes).map { group -> WriteQueueItem(group = group) }
    }

    fun appendReadTraceRouteSuffixes(
        existingRouteSuffixes: List<String>,
        readRouteSuffixes: List<String>,
    ): List<String> {
        val mergedRouteSuffixes = LinkedHashSet<String>()
        existingRouteSuffixes
            .map { toRouteSuffix(it) }
            .filterTo(mergedRouteSuffixes) { it.isNotBlank() }
        readRouteSuffixes
            .map { toRouteSuffix(it) }
            .filterTo(mergedRouteSuffixes) { it.isNotBlank() }

        return mergedRouteSuffixes.toList()
    }

    fun findMatchingWriteItemIndex(
        writeItems: List<WriteQueueItem>,
        records: List<String>,
    ): Int? {
        val readRouteSuffixes = extractTraceRouteSuffixes(records).toSet()

        if (readRouteSuffixes.isEmpty()) return null

        return writeItems.indexOfFirst { item ->
            item.status != WriteStatus.Written && item.group.routeSuffix in readRouteSuffixes
        }.takeIf { index -> index >= 0 }
    }

    fun appendAutoWrittenRouteSuffix(
        existingRouteSuffixes: List<String>,
        writtenRouteSuffix: String,
    ): List<String> {
        val routeSuffix = toRouteSuffix(writtenRouteSuffix)
        if (routeSuffix.isBlank()) return existingRouteSuffixes

        return existingRouteSuffixes + routeSuffix
    }

    fun buildWriteGroup(routeSuffix: String): TraceWriteGroup {
        val normalizedRouteSuffix = toRouteSuffix(routeSuffix)
        return TraceWriteGroup(
            routeSuffix = normalizedRouteSuffix,
            records = listOf(
                TraceWriteRecord("URL", "$WebBasePath$normalizedRouteSuffix"),
                TraceWriteRecord("URL / URI", "$AppUriPath$normalizedRouteSuffix"),
                TraceWriteRecord("应用程序", AndroidPackageName),
            ),
        )
    }

    private fun toRouteSuffix(value: String): String {
        val trimmed = value.trim()
        require(trimmed.isNotEmpty()) { "参数不能为空" }

        extractTraceRouteSuffix(trimmed)?.let { return it }

        return when {
            trimmed.startsWith("?") -> trimmed
            trimmed.startsWith("&") -> "?${trimmed.drop(1)}"
            trimmed.contains("=") -> "?$trimmed"
            else -> "?id=$trimmed"
        }
    }
}
