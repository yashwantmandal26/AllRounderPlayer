package com.example.ymediaplayer.data.online

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Pure-Kotlin metadata & cover-art tag embedder for downloaded offline songs.
 * Supports MP4/M4A (iTunes `moov/udta/meta/ilst` atoms with `stco`/`co64` offset adjustment)
 * and MP3 (ID3v2.3 `TIT2`, `TPE1`, `TALB`, `APIC` frames) with zero external dependencies.
 */
object AudioFileTagWriter {

    private val ISO_8859_1: Charset = Charsets.ISO_8859_1

    fun embedMetadata(
        audioFile: File,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?
    ): Boolean {
        if (!audioFile.isFile || audioFile.length() < 16L) return false
        val header = ByteArray(12)
        FileInputStream(audioFile).use { input ->
            if (input.read(header) < 12) return false
        }
        return when {
            isMp4Header(header) -> embedIntoMp4(audioFile, title, artist, album, artworkBytes)
            isMp3File(audioFile, header) -> embedIntoMp3(audioFile, title, artist, album, artworkBytes)
            else -> false
        }
    }

    private fun isMp4Header(header: ByteArray): Boolean {
        return header.size >= 8 &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
    }

    private fun isMp3File(file: File, header: ByteArray): Boolean {
        val hasId3 = header[0] == 'I'.code.toByte() &&
            header[1] == 'D'.code.toByte() &&
            header[2] == '3'.code.toByte()
        val hasMpegSync = (header[0].toInt() and 0xFF) == 0xFF &&
            (header[1].toInt() and 0xE0) == 0xE0
        return hasId3 || hasMpegSync || file.extension.equals("mp3", ignoreCase = true)
    }

    // ─── MP4 / M4A Container Tagging ──────────────────────────────────────────

    private data class BoxSpan(
        val type: String,
        val offset: Long,
        val headerSize: Int,
        val totalSize: Long
    )

    private fun readTopLevelBoxes(bytes: ByteArray): List<BoxSpan> {
        val boxes = ArrayList<BoxSpan>(8)
        var pos = 0L
        val len = bytes.size.toLong()
        while (pos + 8L <= len) {
            val rawSize = readUInt32BE(bytes, pos.toInt())
            val type = String(bytes, pos.toInt() + 4, 4, ISO_8859_1)
            var headerSize = 8
            val totalSize = when (rawSize) {
                0L -> len - pos
                1L -> {
                    if (pos + 16L > len) break
                    headerSize = 16
                    readUInt64BE(bytes, pos.toInt() + 8)
                }
                else -> rawSize
            }
            if (totalSize < headerSize || pos + totalSize > len) break
            boxes.add(BoxSpan(type, pos, headerSize, totalSize))
            pos += totalSize
        }
        return boxes
    }

    private fun embedIntoMp4(
        audioFile: File,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?
    ): Boolean {
        if (audioFile.length() > 80L * 1024L * 1024L) return false
        val original = audioFile.readBytes()
        val topBoxes = readTopLevelBoxes(original)
        val moovBox = topBoxes.firstOrNull { it.type == "moov" } ?: return false
        val mdatBox = topBoxes.firstOrNull { it.type == "mdat" }

        // Keep every child inside moov except udta (and merge non-meta children of udta if any)
        val moovChildrenOut = ByteArrayOutputStream()
        val keptUdtaChildren = ByteArrayOutputStream()
        val moovPayloadStart = moovBox.offset.toInt() + moovBox.headerSize
        val moovEnd = (moovBox.offset + moovBox.totalSize).toInt()
        var pos = moovPayloadStart
        while (pos + 8 <= moovEnd) {
            val cSize = readUInt32BE(original, pos).toInt()
            if (cSize < 8 || pos + cSize > moovEnd) break
            val cType = String(original, pos + 4, 4, ISO_8859_1)
            if (cType == "udta") {
                var uPos = pos + 8
                val uEnd = pos + cSize
                while (uPos + 8 <= uEnd) {
                    val ucSize = readUInt32BE(original, uPos).toInt()
                    if (ucSize < 8 || uPos + ucSize > uEnd) break
                    val ucType = String(original, uPos + 4, 4, ISO_8859_1)
                    if (ucType != "meta") {
                        keptUdtaChildren.write(original, uPos, ucSize)
                    }
                    uPos += ucSize
                }
            } else {
                moovChildrenOut.write(original, pos, cSize)
            }
            pos += cSize
        }

        val ilstItems = ByteArrayOutputStream()
        if (title.isNotBlank()) ilstItems.write(buildItunesTextAtom("\u00A9nam", title))
        if (artist.isNotBlank()) ilstItems.write(buildItunesTextAtom("\u00A9ART", artist))
        if (album.isNotBlank()) ilstItems.write(buildItunesTextAtom("\u00A9alb", album))
        if (artworkBytes != null && artworkBytes.isNotEmpty()) {
            ilstItems.write(buildItunesCoverAtom(artworkBytes))
        }
        if (ilstItems.size() == 0) return false

        val ilstBox = wrapAtom("ilst", ilstItems.toByteArray())
        val hdlrBox = buildMdirHdlrAtom()
        val metaPayload = ByteArrayOutputStream().apply {
            write(byteArrayOf(0, 0, 0, 0)) // version & flags
            write(hdlrBox)
            write(ilstBox)
        }.toByteArray()
        val metaBox = wrapAtom("meta", metaPayload)

        val udtaPayload = ByteArrayOutputStream().apply {
            write(keptUdtaChildren.toByteArray())
            write(metaBox)
        }.toByteArray()
        val udtaBox = wrapAtom("udta", udtaPayload)
        moovChildrenOut.write(udtaBox)

        val newMoov = wrapAtom("moov", moovChildrenOut.toByteArray())
        val delta = newMoov.size.toLong() - moovBox.totalSize

        // If moov precedes mdat, shift chunk offsets inside stco/co64 by delta so playback remains valid
        if (mdatBox != null && moovBox.offset < mdatBox.offset && delta != 0L) {
            shiftChunkOffsetsInBox(newMoov, 8, newMoov.size, delta, thresholdOffset = mdatBox.offset)
        }

        val tmp = File(audioFile.parentFile, "${audioFile.name}.tagtmp")
        FileOutputStream(tmp).use { out ->
            for (box in topBoxes) {
                if (box.type == "moov") {
                    out.write(newMoov)
                } else {
                    out.write(original, box.offset.toInt(), box.totalSize.toInt())
                }
            }
            out.flush()
        }
        return replaceFile(tmp, audioFile)
    }

    private fun shiftChunkOffsetsInBox(
        bytes: ByteArray,
        start: Int,
        end: Int,
        delta: Long,
        thresholdOffset: Long
    ) {
        var pos = start
        while (pos + 8 <= end) {
            val size = readUInt32BE(bytes, pos).toInt()
            if (size < 8 || pos + size > end) break
            val type = String(bytes, pos + 4, 4, ISO_8859_1)
            when (type) {
                "trak", "mdia", "minf", "stbl" -> {
                    shiftChunkOffsetsInBox(bytes, pos + 8, pos + size, delta, thresholdOffset)
                }
                "stco" -> {
                    if (pos + 16 <= pos + size) {
                        val count = readUInt32BE(bytes, pos + 12).toInt()
                        val entriesStart = pos + 16
                        val maxCount = minOf(count, (pos + size - entriesStart) / 4)
                        for (i in 0 until maxCount) {
                            val offPos = entriesStart + i * 4
                            val oldOff = readUInt32BE(bytes, offPos)
                            if (oldOff >= thresholdOffset) {
                                writeUInt32BE(bytes, offPos, oldOff + delta)
                            }
                        }
                    }
                }
                "co64" -> {
                    if (pos + 16 <= pos + size) {
                        val count = readUInt32BE(bytes, pos + 12).toInt()
                        val entriesStart = pos + 16
                        val maxCount = minOf(count, (pos + size - entriesStart) / 8)
                        for (i in 0 until maxCount) {
                            val offPos = entriesStart + i * 8
                            val oldOff = readUInt64BE(bytes, offPos)
                            if (oldOff >= thresholdOffset) {
                                writeUInt64BE(bytes, offPos, oldOff + delta)
                            }
                        }
                    }
                }
            }
            pos += size
        }
    }

    private fun buildMdirHdlrAtom(): ByteArray {
        val out = ByteArrayOutputStream(33)
        writeUInt32BE(out, 33L)
        out.write("hdlr".toByteArray(ISO_8859_1))
        out.write(ByteArray(8)) // version/flags + pre_defined
        out.write("mdir".toByteArray(ISO_8859_1))
        out.write("appl".toByteArray(ISO_8859_1))
        out.write(ByteArray(9)) // reserved (8 bytes) + empty name (1 byte)
        return out.toByteArray()
    }

    private fun buildItunesTextAtom(atomName: String, value: String): ByteArray {
        val dataPayload = ByteArrayOutputStream().apply {
            write(byteArrayOf(0, 0, 0, 1)) // type 1 = UTF-8 text
            write(byteArrayOf(0, 0, 0, 0)) // default locale
            write(value.toByteArray(Charsets.UTF_8))
        }.toByteArray()
        return wrapAtom(atomName, wrapAtom("data", dataPayload))
    }

    private fun buildItunesCoverAtom(imageBytes: ByteArray): ByteArray {
        val isPng = imageBytes.size >= 4 &&
            (imageBytes[0].toInt() and 0xFF) == 0x89 &&
            imageBytes[1] == 'P'.code.toByte() &&
            imageBytes[2] == 'N'.code.toByte() &&
            imageBytes[3] == 'G'.code.toByte()
        val dataType = if (isPng) 14 else 13
        val dataPayload = ByteArrayOutputStream(8 + imageBytes.size).apply {
            write(byteArrayOf(0, 0, 0, dataType.toByte()))
            write(byteArrayOf(0, 0, 0, 0))
            write(imageBytes)
        }.toByteArray()
        return wrapAtom("covr", wrapAtom("data", dataPayload))
    }

    private fun wrapAtom(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(8 + payload.size)
        writeUInt32BE(out, (8 + payload.size).toLong())
        out.write(type.toByteArray(ISO_8859_1))
        out.write(payload)
        return out.toByteArray()
    }

    // ─── MP3 ID3v2.3 Tagging ──────────────────────────────────────────────────

    private fun embedIntoMp3(
        audioFile: File,
        title: String,
        artist: String,
        album: String,
        artworkBytes: ByteArray?
    ): Boolean {
        if (!audioFile.isFile || audioFile.length() > 80L * 1024L * 1024L) return false
        val original = audioFile.readBytes()
        var audioStart = 0
        if (original.size >= 10 &&
            original[0] == 'I'.code.toByte() &&
            original[1] == 'D'.code.toByte() &&
            original[2] == '3'.code.toByte()
        ) {
            val tagSize = ((original[6].toInt() and 0x7F) shl 21) or
                ((original[7].toInt() and 0x7F) shl 14) or
                ((original[8].toInt() and 0x7F) shl 7) or
                (original[9].toInt() and 0x7F)
            val footer = if ((original[5].toInt() and 0x10) != 0) 10 else 0
            val candidate = 10 + tagSize + footer
            if (candidate in 10..original.size) audioStart = candidate
        }

        val frames = ByteArrayOutputStream()
        if (title.isNotBlank()) frames.write(buildId3TextFrame("TIT2", title))
        if (artist.isNotBlank()) frames.write(buildId3TextFrame("TPE1", artist))
        if (album.isNotBlank()) frames.write(buildId3TextFrame("TALB", album))
        if (artworkBytes != null && artworkBytes.isNotEmpty()) {
            frames.write(buildId3ApicFrame(artworkBytes))
        }
        val framesBytes = frames.toByteArray()
        if (framesBytes.isEmpty()) return false

        val tmp = File(audioFile.parentFile, "${audioFile.name}.tagtmp")
        FileOutputStream(tmp).use { out ->
            out.write("ID3".toByteArray(ISO_8859_1))
            out.write(byteArrayOf(3, 0, 0)) // ID3v2.3.0, flags=0
            out.write(encodeSyncsafeInt(framesBytes.size))
            out.write(framesBytes)
            out.write(original, audioStart, original.size - audioStart)
            out.flush()
        }
        return replaceFile(tmp, audioFile)
    }

    private fun buildId3TextFrame(frameId: String, text: String): ByteArray {
        val encoded = text.toByteArray(Charsets.UTF_16LE)
        val payload = ByteArrayOutputStream(3 + encoded.size).apply {
            write(0x01) // UTF-16 with BOM
            write(0xFF)
            write(0xFE)
            write(encoded)
        }.toByteArray()
        val out = ByteArrayOutputStream(10 + payload.size)
        out.write(frameId.toByteArray(ISO_8859_1))
        writeUInt32BE(out, payload.size.toLong())
        out.write(byteArrayOf(0, 0))
        out.write(payload)
        return out.toByteArray()
    }

    private fun buildId3ApicFrame(imageBytes: ByteArray): ByteArray {
        val isPng = imageBytes.size >= 4 &&
            (imageBytes[0].toInt() and 0xFF) == 0x89 &&
            imageBytes[1] == 'P'.code.toByte()
        val mime = (if (isPng) "image/png" else "image/jpeg").toByteArray(ISO_8859_1)
        val payload = ByteArrayOutputStream(mime.size + 4 + imageBytes.size).apply {
            write(0x00) // ISO-8859-1 MIME/description
            write(mime)
            write(0x00) // null-terminated MIME
            write(0x03) // Cover (front)
            write(0x00) // empty description
            write(imageBytes)
        }.toByteArray()
        val out = ByteArrayOutputStream(10 + payload.size)
        out.write("APIC".toByteArray(ISO_8859_1))
        writeUInt32BE(out, payload.size.toLong())
        out.write(byteArrayOf(0, 0))
        out.write(payload)
        return out.toByteArray()
    }

    private fun encodeSyncsafeInt(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun replaceFile(tmp: File, dest: File): Boolean {
        if (!tmp.isFile || tmp.length() == 0L) return false
        if (dest.delete() && tmp.renameTo(dest)) return true
        return runCatching {
            FileInputStream(tmp).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            tmp.delete()
            true
        }.getOrElse {
            runCatching { tmp.delete() }
            false
        }
    }

    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long {
        return ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
    }

    private fun readUInt64BE(bytes: ByteArray, offset: Int): Long {
        return ByteBuffer.wrap(bytes, offset, 8).order(ByteOrder.BIG_ENDIAN).long
    }

    private fun writeUInt32BE(bytes: ByteArray, offset: Int, value: Long) {
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.BIG_ENDIAN).putInt(value.toInt())
    }

    private fun writeUInt64BE(bytes: ByteArray, offset: Int, value: Long) {
        ByteBuffer.wrap(bytes, offset, 8).order(ByteOrder.BIG_ENDIAN).putLong(value)
    }

    private fun writeUInt32BE(out: ByteArrayOutputStream, value: Long) {
        out.write(((value shr 24) and 0xFF).toInt())
        out.write(((value shr 16) and 0xFF).toInt())
        out.write(((value shr 8) and 0xFF).toInt())
        out.write((value and 0xFF).toInt())
    }
}
