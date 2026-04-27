package com.dabindev.nfc

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import java.io.IOException
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

data class NfcTagReadResult(
    val tagId: String,
    val records: List<String>,
)

object NfcTagCodec {
    fun tagIdHex(tag: Tag): String {
        return tag.id.joinToString(separator = "") { byte -> "%02X".format(byte) }
    }

    fun read(tag: Tag): NfcTagReadResult {
        val ndef = Ndef.get(tag) ?: return NfcTagReadResult(
            tagId = tagIdHex(tag),
            records = emptyList(),
        )

        return try {
            ndef.connect()
            val records = ndef.ndefMessage
                ?.records
                ?.mapNotNull { record -> recordToText(record) }
                .orEmpty()

            NfcTagReadResult(
                tagId = tagIdHex(tag),
                records = records,
            )
        } finally {
            closeQuietly(ndef)
        }
    }

    fun write(tag: Tag, group: TraceWriteGroup) {
        val message = buildMessage(group)
        val ndef = Ndef.get(tag)

        if (ndef != null) {
            writeNdefMessage(ndef, message)
            return
        }

        val formatable = NdefFormatable.get(tag)
            ?: throw IOException("当前标签不支持NDEF写入")
        formatNdefMessage(formatable, message)
    }

    private fun buildMessage(group: TraceWriteGroup): NdefMessage {
        val webUrl = group.records.first { it.label == "URL" }.value
        val appUri = group.records.first { it.label == "URL / URI" }.value
        val packageName = group.records.first { it.label == "应用程序" }.value

        return NdefMessage(
            arrayOf(
                NdefRecord.createUri(webUrl),
                NdefRecord.createUri(appUri),
                NdefRecord.createApplicationRecord(packageName),
            ),
        )
    }

    private fun writeNdefMessage(ndef: Ndef, message: NdefMessage) {
        try {
            ndef.connect()
            if (!ndef.isWritable) {
                throw IOException("当前标签不可写")
            }

            val size = message.toByteArray().size
            if (ndef.maxSize < size) {
                throw IOException("标签容量不足，需要${size}B，当前${ndef.maxSize}B")
            }

            ndef.writeNdefMessage(message)
        } finally {
            closeQuietly(ndef)
        }
    }

    private fun formatNdefMessage(formatable: NdefFormatable, message: NdefMessage) {
        try {
            formatable.connect()
            formatable.format(message)
        } finally {
            closeQuietly(formatable)
        }
    }

    private fun recordToText(record: NdefRecord): String? {
        if (record.tnf == NdefRecord.TNF_EXTERNAL_TYPE) {
            val type = String(record.type, StandardCharsets.UTF_8)
            if (type == "android.com:pkg") {
                return "应用程序：" + String(record.payload, StandardCharsets.UTF_8)
            }
        }

        if (record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT)) {
            return parseTextRecord(record.payload)
        }

        return record.toUri()?.toString()
            ?: record.payload
                .takeIf { it.isNotEmpty() }
                ?.toString(StandardCharsets.UTF_8)
    }

    private fun parseTextRecord(payload: ByteArray): String? {
        if (payload.isEmpty()) return null

        val status = payload[0].toInt()
        val languageLength = status and 0x3F
        val charset: Charset = if ((status and 0x80) == 0) {
            StandardCharsets.UTF_8
        } else {
            Charset.forName("UTF-16")
        }
        val textStart = 1 + languageLength
        if (textStart >= payload.size) return null

        return String(
            payload,
            textStart,
            payload.size - textStart,
            charset,
        ).trim().takeIf { it.isNotEmpty() }
    }

    private fun closeQuietly(closeable: AutoCloseable) {
        try {
            closeable.close()
        } catch (_: Exception) {
            // NFC连接关闭失败不影响已经完成的读写结果。
        }
    }
}
