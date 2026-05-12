package com.dabindev.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TracePayloadFactoryTest {
    @Test
    fun extractsRouteSuffixFromWebUrlWithAllParameters() {
        val routeSuffix = TracePayloadFactory.extractTraceRouteSuffix(
            "https://h5test.daishub.com/#/parts-trace?id=ds202600000204&source=1&type=1"
        )

        assertEquals("?id=ds202600000204&source=1&type=1", routeSuffix)
    }

    @Test
    fun extractsRouteSuffixFromAppUri() {
        val routeSuffix = TracePayloadFactory.extractTraceRouteSuffix(
            "daishubao://parts-trace?id=202600000204&source=1&type=1"
        )

        assertEquals("?id=202600000204&source=1&type=1", routeSuffix)
    }

    @Test
    fun returnsNullWhenRouteSuffixIsMissing() {
        val routeSuffix = TracePayloadFactory.extractTraceRouteSuffix("https://h5.daishub.com/#/parts-trace")

        assertNull(routeSuffix)
    }

    @Test
    fun buildsSequentialRouteSuffixesByChangingOnlyIdParameter() {
        val routeSuffixes = TracePayloadFactory.buildSequentialRouteSuffixes(
            "id=202600000204&source=1&type=1",
            3,
        )

        assertEquals(
            listOf(
                "?id=202600000204&source=1&type=1",
                "?id=202600000205&source=1&type=1",
                "?id=202600000206&source=1&type=1",
            ),
            routeSuffixes
        )
    }

    @Test
    fun buildsThreeWriteRecordsForEachRouteSuffix() {
        val group = TracePayloadFactory.buildWriteGroup("?id=202600000204&source=1&type=1")

        assertEquals("?id=202600000204&source=1&type=1", group.routeSuffix)
        assertEquals(
            listOf(
                TraceWriteRecord("URL", "https://h5.daishub.com/#/parts-trace?id=202600000204&source=1&type=1"),
                TraceWriteRecord("URL / URI", "daishubao://parts-trace?id=202600000204&source=1&type=1"),
                TraceWriteRecord("应用程序", "com.tongji.cloud"),
            ),
            group.records
        )
    }

    @Test
    fun appendsReadRouteSuffixesToLeftListInReadOrderWithoutDuplicates() {
        val routeSuffixes = TracePayloadFactory.appendReadTraceRouteSuffixes(
            existingRouteSuffixes = listOf("?id=202600000201&source=1"),
            readRouteSuffixes = listOf(
                "?id=202600000202&source=1",
                "?id=202600000201&source=1",
                "?id=202600000203&source=2",
            ),
        )

        assertEquals(
            listOf(
                "?id=202600000201&source=1",
                "?id=202600000202&source=1",
                "?id=202600000203&source=2",
            ),
            routeSuffixes
        )
    }

    @Test
    fun formatsRouteSuffixWithoutLeadingQuestionMark() {
        val displayText = TracePayloadFactory.formatRouteSuffix("?id=202600000204&source=1&type=1")

        assertEquals("id=202600000204&source=1&type=1", displayText)
    }

    @Test
    fun treatsPlainIdAsIdParameterWhenFormatting() {
        val displayText = TracePayloadFactory.formatRouteSuffix("204")

        assertEquals("id=204", displayText)
    }

    @Test
    fun findsPendingWriteItemByRouteSuffixReadFromTagRecords() {
        val writeItems = TracePayloadFactory.buildWriteGroups(
            listOf(
                "?id=202600000203&source=1&type=1",
                "?id=202600000204&source=1&type=1",
                "?id=202600000205&source=1&type=1",
            ),
        ).mapIndexed { index, group ->
            WriteQueueItem(
                group = group,
                status = if (index == 0) WriteStatus.Written else WriteStatus.Pending,
            )
        }

        val index = TracePayloadFactory.findMatchingWriteItemIndex(
            writeItems = writeItems,
            records = listOf(
                "https://h5test.daishub.com/#/parts-trace?id=202600000204&source=1&type=1",
                "应用程序：com.tongji.cloud",
            ),
        )

        assertEquals(1, index)
    }

    @Test
    fun skipsAlreadyWrittenItemWhenMatchingWriteItem() {
        val writeItems = listOf(
            WriteQueueItem(
                group = TracePayloadFactory.buildWriteGroup("?id=202600000204&source=1&type=1"),
                status = WriteStatus.Written,
            ),
        )

        val index = TracePayloadFactory.findMatchingWriteItemIndex(
            writeItems = writeItems,
            records = listOf("daishubao://parts-trace?id=202600000204&source=1&type=1"),
        )

        assertNull(index)
    }

    @Test
    fun buildsPendingWriteQueueItemsForBatchRouteSuffixes() {
        val items = TracePayloadFactory.buildWriteQueueItems(
            listOf("?id=DS202600000204&source=1", "?id=202600000205&source=2"),
        )

        assertEquals(2, items.size)
        assertEquals("?id=DS202600000204&source=1", items[0].group.routeSuffix)
        assertEquals(WriteStatus.Pending, items[0].status)
        assertEquals(3, items[0].group.records.size)
        assertEquals("?id=202600000205&source=2", items[1].group.routeSuffix)
    }

    @Test
    fun appendsAutoWrittenRouteSuffixInWriteOrder() {
        val routeSuffixes = TracePayloadFactory.appendAutoWrittenRouteSuffix(
            existingRouteSuffixes = listOf("?id=202600000203&source=1"),
            writtenRouteSuffix = "?id=202600000204&source=1&type=1",
        )

        assertEquals(
            listOf("?id=202600000203&source=1", "?id=202600000204&source=1&type=1"),
            routeSuffixes
        )
    }

    @Test
    fun buildsWriteGroupFromPlainIdForManualGenerationCompatibility() {
        val group = TracePayloadFactory.buildWriteGroup("202600000204")

        assertEquals("?id=202600000204", group.routeSuffix)
        assertEquals(
            "https://h5.daishub.com/#/parts-trace?id=202600000204",
            group.records[0].value
        )
    }
}
