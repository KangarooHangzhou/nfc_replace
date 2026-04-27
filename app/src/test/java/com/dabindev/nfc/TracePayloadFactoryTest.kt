package com.dabindev.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TracePayloadFactoryTest {
    @Test
    fun extractsTraceIdFromWebUrlWithFragmentQuery() {
        val id = TracePayloadFactory.extractTraceId(
            "https://h5.daishub.com/#/parts-trace?id=DS202600000202"
        )

        assertEquals("DS202600000202", id)
    }

    @Test
    fun extractsTraceIdFromAppUri() {
        val id = TracePayloadFactory.extractTraceId(
            "daishubao://parts-trace?id=202600000204"
        )

        assertEquals("202600000204", id)
    }

    @Test
    fun returnsNullWhenTraceIdIsMissing() {
        val id = TracePayloadFactory.extractTraceId("https://h5.daishub.com/#/parts-trace")

        assertNull(id)
    }

    @Test
    fun buildsSequentialIdsWithOriginalWidthAndDsPrefixRemoved() {
        val ids = TracePayloadFactory.buildSequentialIds("DS202600000204", 3)

        assertEquals(listOf("202600000204", "202600000205", "202600000206"), ids)
    }

    @Test
    fun buildsThreeWriteRecordsForEachTraceId() {
        val group = TracePayloadFactory.buildWriteGroup("202600000204")

        assertEquals("202600000204", group.id)
        assertEquals(
            listOf(
                TraceWriteRecord("URL", "https://h5.daishub.com/#/parts-trace?id=202600000204"),
                TraceWriteRecord("URL / URI", "daishubao://parts-trace?id=202600000204"),
                TraceWriteRecord("应用程序", "com.tongji.cloud"),
            ),
            group.records
        )
    }

    @Test
    fun appendsReadTraceIdsToLeftListInReadOrderWithoutDuplicates() {
        val ids = TracePayloadFactory.appendReadTraceIds(
            existingIds = listOf("202600000201"),
            readTraceIds = listOf("DS202600000202", "202600000201", "DS202600000203"),
        )

        assertEquals(
            listOf("202600000201", "202600000202", "202600000203"),
            ids
        )
    }

    @Test
    fun formatsTraceIdWithLeadingEllipsisAndTailDigits() {
        val displayText = TracePayloadFactory.formatTailId("202600000204")

        assertEquals("...0204", displayText)
    }

    @Test
    fun formatsShortTraceIdWithoutEllipsis() {
        val displayText = TracePayloadFactory.formatTailId("204")

        assertEquals("204", displayText)
    }

    @Test
    fun findsPendingWriteItemByTraceIdReadFromTagRecords() {
        val writeItems = TracePayloadFactory.buildWriteGroups(
            listOf("202600000203", "202600000204", "202600000205"),
        ).mapIndexed { index, group ->
            WriteQueueItem(
                group = group,
                status = if (index == 0) WriteStatus.Written else WriteStatus.Pending,
            )
        }

        val index = TracePayloadFactory.findMatchingWriteItemIndex(
            writeItems = writeItems,
            records = listOf(
                "https://h5.daishub.com/#/parts-trace?id=DS202600000204",
                "应用程序：com.tongji.cloud",
            ),
        )

        assertEquals(1, index)
    }

    @Test
    fun skipsAlreadyWrittenItemWhenMatchingWriteItem() {
        val writeItems = listOf(
            WriteQueueItem(
                group = TracePayloadFactory.buildWriteGroup("202600000204"),
                status = WriteStatus.Written,
            ),
        )

        val index = TracePayloadFactory.findMatchingWriteItemIndex(
            writeItems = writeItems,
            records = listOf("daishubao://parts-trace?id=202600000204"),
        )

        assertNull(index)
    }

    @Test
    fun buildsPendingWriteQueueItemsForBatchIds() {
        val items = TracePayloadFactory.buildWriteQueueItems(
            listOf("DS202600000204", "202600000205"),
        )

        assertEquals(2, items.size)
        assertEquals("202600000204", items[0].group.id)
        assertEquals(WriteStatus.Pending, items[0].status)
        assertEquals(3, items[0].group.records.size)
        assertEquals("202600000205", items[1].group.id)
    }

    @Test
    fun appendsAutoWrittenTraceIdInWriteOrder() {
        val ids = TracePayloadFactory.appendAutoWrittenTraceId(
            existingIds = listOf("202600000203"),
            writtenTraceId = "DS202600000204",
        )

        assertEquals(listOf("202600000203", "202600000204"), ids)
    }
}
