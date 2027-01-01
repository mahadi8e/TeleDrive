package com.drdisagree.teledrive.presentation.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.preview_media_edit
import com.drdisagree.teledrive.resources.preview_media_edit_failed
import com.drdisagree.teledrive.resources.preview_media_save_copy
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private data class PhotoChanges(
    val rotation: Int = 0,
    val flip: Boolean = false,
    val crop: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f
)

private data class VideoSource(val durationMs: Long, val poster: Bitmap?)

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MediaEditorDialog(
    file: DriveFile,
    onDismiss: () -> Unit,
    onSave: suspend (File) -> Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = file.localPath?.let(::File) ?: return
    val video = file.category == FileCategory.VIDEO
    val photoResult by produceState<Result<Bitmap?>?>(null, source, video) {
        if (!video) value = withContext(Dispatchers.IO) { runCatching { readPhoto(source, 1024) } }
    }
    val clipResult by produceState<Result<VideoSource>?>(null, source, video) {
        if (video) value = withContext(Dispatchers.IO) { runCatching { readVideo(source) } }
    }
    val photo = photoResult?.getOrNull()
    val clip = clipResult?.getOrNull()
    val prepared = if (video) clipResult != null else photoResult != null
    var changes by remember(source) { mutableStateOf(PhotoChanges()) }
    var previous by remember(source) { mutableStateOf<PhotoChanges?>(null) }
    fun update(next: PhotoChanges) { previous = changes; changes = next }
    var trim by remember(source, clip?.durationMs) {
        mutableStateOf(0f..((clip?.durationMs ?: 0L) / 1000f))
    }
    var mute by remember(source) { mutableStateOf(false) }
    var saving by remember(source) { mutableStateOf(false) }
    var failed by remember(source) { mutableStateOf(false) }
    val original = if (video) clip?.poster else photo
    val preview by produceState<Bitmap?>(null, original, changes) {
        value = withContext(Dispatchers.Default) {
            original?.let { runCatching { transformPhoto(it, changes) }.getOrNull() }
        }
    }
    val usable = if (video) (clip?.durationMs ?: 0L) > 0 else photo != null
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(Res.string.preview_media_edit)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(176.dp), contentAlignment = Alignment.Center) {
                    preview?.let {
                        Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(176.dp))
                    } ?: if (!prepared) Text("Preparing preview…") else if (!usable) Text(stringResource(Res.string.preview_media_edit_failed)) else Text("Video")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(enabled = !saving, onClick = { update(changes.copy(rotation = (changes.rotation + 90) % 360)) }) { Text("Rotate") }
                    if (!video) TextButton(enabled = !saving, onClick = { update(changes.copy(flip = !changes.flip)) }) { Text("Flip") }
                    TextButton(enabled = !saving, onClick = {
                        update(PhotoChanges())
                        trim = 0f..((clip?.durationMs ?: 0L) / 1000f)
                        mute = false
                    }) { Text("Reset") }
                }
                if (!video) TextButton(enabled = !saving && previous != null, onClick = {
                    previous?.let { changes = it; previous = null }
                }) { Text("Undo") }
                EditorSlider("Crop", changes.crop, 0.5f..1f, !saving) { update(changes.copy(crop = it)) }
                if (video) {
                    val duration = (clip?.durationMs ?: 0L) / 1000f
                    if (duration > 0f) {
                        Text("Trim  ${"%.1f".format(trim.start)}s – ${"%.1f".format(trim.endInclusive)}s")
                        RangeSlider(
                            value = trim,
                            onValueChange = { trim = it },
                            valueRange = 0f..duration,
                            enabled = !saving
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mute audio", Modifier.weight(1f))
                        Switch(checked = mute, onCheckedChange = { mute = it }, enabled = !saving)
                    }
                } else {
                    EditorSlider("Brightness", changes.brightness, -0.5f..0.5f, !saving) { update(changes.copy(brightness = it)) }
                    EditorSlider("Contrast", changes.contrast, 0.5f..1.5f, !saving) { update(changes.copy(contrast = it)) }
                    EditorSlider("Saturation", changes.saturation, 0f..2f, !saving) { update(changes.copy(saturation = it)) }
                    Row {
                        TextButton(enabled = !saving, onClick = { update(changes.copy(saturation = 0f)) }) { Text("B&W") }
                        TextButton(enabled = !saving, onClick = { update(changes.copy(saturation = 1.35f, contrast = 1.1f)) }) { Text("Vivid") }
                    }
                }
                if (saving) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(8.dp))
                if (failed) Text(stringResource(Res.string.preview_media_edit_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = usable && !saving && (!video || (trim.endInclusive * 1000).toLong() > (trim.start * 1000).toLong()),
                onClick = {
                    saving = true
                    failed = false
                    scope.launch {
                        var output: File? = null
                        var registered = false
                        try {
                            val dir = File(context.filesDir, "imports").apply { mkdirs() }
                            val target = withContext(Dispatchers.IO) {
                                File.createTempFile("edited-", if (video) ".mp4" else ".png", dir)
                            }
                            output = target
                            if (video) {
                                target.delete()
                                exportVideo(context, source, target, changes, trim, mute)
                            } else withContext(Dispatchers.IO) {
                                val bitmap = readPhoto(source, 4096) ?: error("Image unavailable")
                                val edited = transformPhoto(bitmap, changes)
                                try {
                                    target.outputStream().use { check(edited.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                                } finally {
                                    if (edited !== bitmap) edited.recycle()
                                    bitmap.recycle()
                                }
                            }
                            check(target.isFile && target.length() > 0)
                            withContext(NonCancellable) { registered = onSave(target) }
                            if (registered) onDismiss() else failed = true
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            if (!registered) output?.delete()
                            saving = false
                        }
                    }
                }
            ) { Text(stringResource(Res.string.preview_media_save_copy)) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } }
    )
}

@Composable
private fun EditorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Slider(value = value, onValueChange = onChange, valueRange = range, enabled = enabled)
}

private fun readPhoto(file: File, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val image = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull() ?: return image
    if (exif.rotationDegrees == 0 && !exif.isFlipped) return image
    val matrix = Matrix().apply {
        if (exif.isFlipped) postScale(-1f, 1f)
        postRotate(exif.rotationDegrees.toFloat())
    }
    val oriented = Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true)
    if (oriented !== image) image.recycle()
    return oriented
}

private fun transformPhoto(source: Bitmap, changes: PhotoChanges): Bitmap {
    val width = (source.width * changes.crop).toInt().coerceAtLeast(1)
    val height = (source.height * changes.crop).toInt().coerceAtLeast(1)
    val matrix = Matrix().apply {
        if (changes.flip) postScale(-1f, 1f)
        postRotate(changes.rotation.toFloat())
    }
    val rotated = Bitmap.createBitmap(source, (source.width - width) / 2, (source.height - height) / 2, width, height, matrix, true)
    if (changes.brightness == 0f && changes.contrast == 1f && changes.saturation == 1f) return rotated
    val shift = changes.brightness * 255f + (1f - changes.contrast) * 128f
    val contrast = changes.contrast
    val colors = ColorMatrix().apply {
        setSaturation(changes.saturation)
        postConcat(ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, shift,
            0f, contrast, 0f, 0f, shift,
            0f, 0f, contrast, 0f, shift,
            0f, 0f, 0f, 1f, 0f
        )))
    }
    val result = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
    Canvas(result).drawBitmap(rotated, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(colors) })
    if (rotated !== source) rotated.recycle()
    return result
}

private fun readVideo(file: File): VideoSource {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val poster = if (Build.VERSION.SDK_INT >= 27) {
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.coerceAtLeast(1) ?: 480
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.coerceAtLeast(1) ?: 480
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (w, h) = if (rotation % 180 != 0) height to width else width to height
            val scale = 480f / maxOf(w, h)
            retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        } else retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        return VideoSource(duration, poster)
    } finally {
        retriever.release()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private suspend fun exportVideo(
    context: Context, source: File, output: File, changes: PhotoChanges,
    trim: ClosedFloatingPointRange<Float>, mute: Boolean
) = withContext(Dispatchers.Main.immediate) {
    suspendCancellableCoroutine<Unit> { continuation ->
        val item = MediaItem.Builder().setUri(Uri.fromFile(source))
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs((trim.start * 1000).toLong())
                .setEndPositionMs((trim.endInclusive * 1000).toLong())
                .build())
            .build()
        val effects = mutableListOf<Effect>()
        if (changes.crop < 1f) effects += Crop(-changes.crop, changes.crop, -changes.crop, changes.crop)
        if (changes.rotation != 0) effects += ScaleAndRotateTransformation.Builder().setRotationDegrees(-changes.rotation.toFloat()).build()
        val edited = EditedMediaItem.Builder(item).setRemoveAudio(mute).setEffects(Effects(emptyList(), effects)).build()
        val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                if (continuation.isActive) continuation.resume(Unit)
            }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                if (continuation.isActive) continuation.resumeWithException(exportException)
            }
        }).build()
        continuation.invokeOnCancellation {
            // Transformer is confined to its application (main) thread.
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) transformer.cancel()
            else android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel() }
        }
        if (continuation.isActive) transformer.start(edited, output.absolutePath)
    }
}
