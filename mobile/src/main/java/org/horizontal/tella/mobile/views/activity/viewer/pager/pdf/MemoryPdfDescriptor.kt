package org.horizontal.tella.mobile.views.activity.viewer.pager.pdf

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.io.Closeable
import java.io.IOException

/** Read-only virtual descriptor. Every read comes from memory; no file is created or written. */
@RequiresApi(26)
internal class MemoryPdfDescriptor private constructor(
    val descriptor: ParcelFileDescriptor,
    private val contents: PdfMemoryBuffer,
    private val worker: HandlerThread
) : Closeable {
    override fun close() {
        contents.close()
        worker.quitSafely()
    }

    companion object {
        fun open(context: Context, contents: PdfMemoryBuffer): MemoryPdfDescriptor {
            val worker = HandlerThread("TellaPdfMemory")
            try {
                worker.start()
                val storage = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
                val descriptor = storage.openProxyFileDescriptor(
                    ParcelFileDescriptor.MODE_READ_ONLY,
                    object : ProxyFileDescriptorCallback() {
                        override fun onGetSize(): Long = contents.size.toLong()

                        override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
                            try {
                                return contents.read(offset, size, data)
                            } catch (_: IOException) {
                                throw ErrnoException("PDF memory read", OsConstants.EBADF)
                            } catch (_: IllegalArgumentException) {
                                throw ErrnoException("PDF memory read", OsConstants.EINVAL)
                            }
                        }

                        override fun onRelease() {
                            contents.close()
                            worker.quitSafely()
                        }
                    },
                    Handler(worker.looper)
                )
                return MemoryPdfDescriptor(descriptor, contents, worker)
            } catch (error: Throwable) {
                contents.close()
                worker.quitSafely()
                throw error
            }
        }
    }
}
