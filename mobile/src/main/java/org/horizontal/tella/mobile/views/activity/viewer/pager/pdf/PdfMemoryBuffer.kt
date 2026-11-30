package org.horizontal.tella.mobile.views.activity.viewer.pager.pdf

import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/** Bounded, seekable plaintext held only in memory, without a second full-size copy. */
internal class PdfMemoryBuffer private constructor(
    private val chunks: MutableList<ByteArray>,
    val size: Int
) : Closeable {
    private var closed = false

    @Synchronized
    fun read(offset: Long, count: Int, destination: ByteArray): Int {
        if (closed) throw IOException("PDF memory has been released")
        require(offset >= 0 && count >= 0 && count <= destination.size)
        if (offset >= size) return 0
        val available = minOf(count.toLong(), size.toLong() - offset).toInt()
        var copied = 0
        while (copied < available) {
            val sourceOffset = offset.toInt() + copied
            val chunk = chunks[sourceOffset / CHUNK_BYTES]
            val withinChunk = sourceOffset % CHUNK_BYTES
            val length = minOf(available - copied, chunk.size - withinChunk)
            chunk.copyInto(destination, copied, withinChunk, withinChunk + length)
            copied += length
        }
        return copied
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        chunks.forEach { it.fill(0) }
        chunks.clear()
    }

    companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
        private const val CHUNK_BYTES = 64 * 1024

        /** The actual stream length is checked, even when vault size metadata is incorrect. */
        fun load(
            input: InputStream,
            maxBytes: Int = MAX_BYTES,
            checkCancellation: () -> Unit = {}
        ): PdfMemoryBuffer {
            require(maxBytes > 0)
            val chunks = mutableListOf<ByteArray>()
            var total = 0
            try {
                while (total < maxBytes) {
                    checkCancellation()
                    val chunk = ByteArray(minOf(CHUNK_BYTES, maxBytes - total))
                    chunks.add(chunk)
                    var filled = 0
                    while (filled < chunk.size) {
                        checkCancellation()
                        val count = input.read(chunk, filled, chunk.size - filled)
                        if (count < 0) return PdfMemoryBuffer(chunks, total + filled)
                        if (count == 0) {
                            val byte = input.read()
                            if (byte < 0) return PdfMemoryBuffer(chunks, total + filled)
                            chunk[filled++] = byte.toByte()
                        } else filled += count
                    }
                    total += filled
                }
                checkCancellation()
                if (input.read() != -1) throw PdfTooLargeException()
                return PdfMemoryBuffer(chunks, total)
            } catch (error: Throwable) {
                chunks.forEach { it.fill(0) }
                chunks.clear()
                throw error
            }
        }
    }
}

internal class PdfTooLargeException : IOException("PDF exceeds the in-memory preview limit")
