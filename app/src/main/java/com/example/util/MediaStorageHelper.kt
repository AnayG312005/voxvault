package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.model.DiagramNode
import com.example.model.Flowchart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class CopiedMediaFile(
    val absolutePath: String,
    val fileName: String,
    val mimeType: String,
    val byteSize: Long
)

object MediaStorageHelper {
    private const val MEDIA_DIR = "voxvault_media"
    private const val DIAGRAM_DIR = "diagrams"

    suspend fun copyUriToPrivateVault(context: Context, uri: Uri): CopiedMediaFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        var fileName = "item_${System.currentTimeMillis()}"
        var byteSize = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) fileName = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) byteSize = cursor.getLong(sizeIdx)
            }
        }

        val dir = File(context.filesDir, MEDIA_DIR).apply { mkdirs() }
        val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").take(10)
        val safeName = if (ext.isNotEmpty()) "${UUID.randomUUID()}.$ext" else "${UUID.randomUUID()}"
        val destFile = File(dir, safeName)

        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to read selected file.")

        CopiedMediaFile(
            absolutePath = destFile.absolutePath,
            fileName = fileName,
            mimeType = mimeType,
            byteSize = if (byteSize > 0L) byteSize else destFile.length()
        )
    }

    suspend fun decodeSampledBitmap(path: String, maxDim: Int = 1024): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun decodeSampledBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun deleteLocalFile(path: String) {
        try {
            val file = File(path)
            if (file.exists()) file.delete()
        } catch (_: Exception) {
        }
    }

    suspend fun exportFlowchartToShareUri(context: Context, flowchart: Flowchart): Uri = withContext(Dispatchers.IO) {
        val width = 1440
        val byLevel = flowchart.nodes.groupBy { it.level.toInt() }.toSortedMap()
        val maxLevels = (byLevel.size).coerceAtLeast(1)
        val height = (280 + maxLevels * 220).coerceAtLeast(900)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#0B1120"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(flowchart.title, width / 2f, 110f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("VOXVAULT  •  ${flowchart.diagramType.replace('_', ' ')}", width / 2f, 155f, subPaint)

        val positions = mutableMapOf<String, Pair<Float, Float>>()
        val nodeBoxW = 280f
        val nodeBoxH = 92f

        byLevel.entries.forEachIndexed { rowIdx, (_, nodes) ->
            val y = 260f + rowIdx * 210f
            val spacing = width.toFloat() / (nodes.size + 1)
            nodes.forEachIndexed { colIdx, node ->
                val x = spacing * (colIdx + 1)
                positions[node.id] = x to y
            }
        }

        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            strokeWidth = 4f
            alpha = 180
        }
        flowchart.edges.forEach { edge ->
            val start = positions[edge.from]
            val end = positions[edge.to]
            if (start != null && end != null) {
                canvas.drawLine(start.first, start.second + nodeBoxH / 2f, end.first, end.second - nodeBoxH / 2f, edgePaint)
            }
        }

        val rootFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D2E3B") }
        val nodeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#18243D") }
        val strokeCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22D3EE")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val strokeViolet = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#818CF8")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 26f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        flowchart.nodes.forEach { node: DiagramNode ->
            val pos = positions[node.id] ?: return@forEach
            val rect = RectF(pos.first - nodeBoxW / 2f, pos.second - nodeBoxH / 2f, pos.first + nodeBoxW / 2f, pos.second + nodeBoxH / 2f)
            val isRoot = node.level == 0L
            canvas.drawRoundRect(rect, 24f, 24f, if (isRoot) rootFill else nodeFill)
            canvas.drawRoundRect(rect, 24f, 24f, if (isRoot) strokeCyan else strokeViolet)
            val clipped = if (node.label.length > 22) node.label.take(20) + "…" else node.label
            canvas.drawText(clipped, pos.first, pos.second + 9f, textPaint)
        }

        val dir = File(context.cacheDir, DIAGRAM_DIR).apply { mkdirs() }
        val outFile = File(dir, "voxvault_${flowchart.id.ifBlank { "diagram" }}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()

        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    fun buildShareImageIntent(uri: Uri, title: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
