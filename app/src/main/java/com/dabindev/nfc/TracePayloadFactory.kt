package com.dabindev.nfc

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class TraceWriteRecord(
    val label: String,
    val value: String,
)

data class TraceWriteGroup(
    val id: String,
    val records: List<TraceWriteRecord>,
)

object TracePayloadFactory {
    private const val WebBaseUrl = "https://h5.daishub.com/#/parts-trace?id="
    private const val AppUriBase = "daishubao://parts-trace?id="
    private const val AndroidPackageName = "com.tongji.cloud"
    private val IdQueryPattern = Regex("""[?&]id=([^&#\s]+)""", RegexOption.IGNORE_CASE)
    private val DsPrefixPattern = Regex("""^DS""", RegexOption.IGNORE_CASE)

    fun extractTraceId(text: String): String? {
        val rawId = IdQueryPattern.find(text)?.groupValues?.getOrNull(1) ?: return null
        return URLDecoder.decode(rawId, StandardCharsets.UTF_8.name())
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    fun normalizeTraceId(rawId: String): String {
        return rawId.trim().replaceFirst(DsPrefixPattern, "")
    }

    fun formatTailId(rawId: String, tailLength: Int = 4): String {
        val normalizedId = normalizeTraceId(rawId)
        if (tailLength <= 0) return normalizedId
        if (normalizedId.length <= tailLength) return normalizedId

        return "...${normalizedId.takeLast(tailLength)}"
    }

    fun extractNormalizedTraceIds(records: List<String>): List<String> {
        return records
            .mapNotNull { record -> extractTraceId(record) }
            .map { id -> normalizeTraceId(id) }
            .filter { id -> id.isNotBlank() }
            .distinct()
    }

    fun buildSequentialIds(startId: String, count: Int): List<String> {
        if (count <= 0) return emptyList()

        val normalizedStart = normalizeTraceId(startId)
        require(normalizedStart.isNotEmpty()) { "起始编号不能为空" }
        require(normalizedStart.all { it.isDigit() }) { "起始编号必须是数字或DS加数字" }

        val start = normalizedStart.toLong()
        return List(count) { index ->
            (start + index).toString().padStart(normalizedStart.length, '0')
        }
    }

    fun buildWriteGroups(ids: List<String>): List<TraceWriteGroup> {
        return ids.map { buildWriteGroup(it) }
    }

    fun buildWriteQueueItems(ids: List<String>): List<WriteQueueItem> {
        return buildWriteGroups(ids).map { group -> WriteQueueItem(group = group) }
    }

    fun appendReadTraceIds(
        existingIds: List<String>,
        readTraceIds: List<String>,
    ): List<String> {
        val mergedIds = LinkedHashSet<String>()
        existingIds
            .map { normalizeTraceId(it) }
            .filterTo(mergedIds) { it.isNotBlank() }
        readTraceIds
            .map { normalizeTraceId(it) }
            .filterTo(mergedIds) { it.isNotBlank() }

        return mergedIds.toList()
    }

    fun findMatchingWriteItemIndex(
        writeItems: List<WriteQueueItem>,
        records: List<String>,
    ): Int? {
        val readIds = extractNormalizedTraceIds(records).toSet()

        if (readIds.isEmpty()) return null

        return writeItems.indexOfFirst { item ->
            item.status != WriteStatus.Written && normalizeTraceId(item.group.id) in readIds
        }.takeIf { index -> index >= 0 }
    }

    fun appendAutoWrittenTraceId(
        existingIds: List<String>,
        writtenTraceId: String,
    ): List<String> {
        val normalizedId = normalizeTraceId(writtenTraceId)
        if (normalizedId.isBlank()) return existingIds

        return existingIds + normalizedId
    }

    fun buildWriteGroup(id: String): TraceWriteGroup {
        val normalizedId = normalizeTraceId(id)
        return TraceWriteGroup(
            id = normalizedId,
            records = listOf(
                TraceWriteRecord("URL", "$WebBaseUrl$normalizedId"),
                TraceWriteRecord("URL / URI", "$AppUriBase$normalizedId"),
                TraceWriteRecord("应用程序", AndroidPackageName),
            ),
        )
    }
}
