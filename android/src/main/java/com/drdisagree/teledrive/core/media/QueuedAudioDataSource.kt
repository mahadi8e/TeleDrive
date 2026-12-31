package com.drdisagree.teledrive.core.media

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.preview.PreviewContent
import com.drdisagree.teledrive.presentation.preview.PreviewContentResolver
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Source lookup happens on the player's loader thread, only for the item being read. */
@UnstableApi
internal class QueuedAudioDataSource(
    private val files: FileRepository,
    private val resolver: PreviewContentResolver,
    private val sources: TelegramDataSourceFactory,
    private val activeChannel: ActiveChannel
) : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var delegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners.add(transferListener)
        delegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val id = dataSpec.uri.lastPathSegment ?: throw IOException("Missing audio id")
        val content = try {
            runBlocking {
                withTimeout(30_000) {
                    val file = files.getFile(id)
                    if (file == null || file.isHidden || file.isTrashed || file.category != FileCategory.AUDIO || (file.chatId != null && file.chatId != activeChannel.id())) {
                        throw IOException("Audio no longer available")
                    }
                    resolver.resolve(file).first { it !is PreviewContent.Loading && it !is PreviewContent.DownloadProgress }
                }
            }
        } catch (failure: Exception) {
            throw IOException("Audio source unavailable", failure)
        }
        val (source, uri) = when (content) {
            is PreviewContent.LocalMedia -> FileDataSource() to Uri.fromFile(File(content.path))
            is PreviewContent.StreamedMedia -> {
                val factory = if (content.parts.isNotEmpty()) {
                    sources.createParted(content.parts, content.encrypted, content.chatId)
                } else sources.create(content.remoteFileId)
                factory.createDataSource() to Uri.parse("telegram://stream")
            }
            else -> throw IOException("Audio must be downloaded before playback")
        }
        delegate = source
        listeners.forEach(source::addTransferListener)
        return source.open(dataSpec.withUri(uri))
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        delegate?.read(buffer, offset, length) ?: throw IOException("Audio source closed")

    override fun getUri(): Uri? = delegate?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = delegate?.responseHeaders.orEmpty()
    override fun close() {
        val source = delegate
        delegate = null
        source?.close()
    }

    companion object {
        fun uri(id: String): Uri = Uri.Builder().scheme("teledrive-audio")
            .authority("track").appendPath(id).build()
    }
}
