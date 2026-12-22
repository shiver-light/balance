package date.shiverlight.balance.presentation

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import date.shiverlight.balance.domain.ReceiptDisplayModel
import date.shiverlight.balance.domain.ReceiptExportBackground
import date.shiverlight.balance.domain.ReceiptExportNaming
import date.shiverlight.balance.domain.ReceiptExportPlanner
import date.shiverlight.balance.domain.ReceiptPaperStyle
import date.shiverlight.balance.domain.ReceiptSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class ReceiptRenderedPage(
    val fileName: String,
    val pngBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int
)

object ReceiptPreferences {
    private const val PREF_NAME = "balance_receipt_prefs"
    private const val KEY_PAPER_STYLE = "paper_style"
    private const val KEY_EXPORT_BG = "export_background"

    fun loadPaperStyle(context: Context): ReceiptPaperStyle {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PAPER_STYLE, null) ?: return ReceiptPaperStyle.ORIGINAL
        return ReceiptPaperStyle.entries.firstOrNull { it.name == raw } ?: ReceiptPaperStyle.ORIGINAL
    }

    fun savePaperStyle(context: Context, style: ReceiptPaperStyle) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PAPER_STYLE, style.name)
            .apply()
    }

    fun loadExportBackground(context: Context): ReceiptExportBackground {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_EXPORT_BG, null) ?: return ReceiptExportBackground.WITH_BACKGROUND
        return ReceiptExportBackground.entries.firstOrNull { it.name == raw } ?: ReceiptExportBackground.WITH_BACKGROUND
    }

    fun saveExportBackground(context: Context, bg: ReceiptExportBackground) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EXPORT_BG, bg.name)
            .apply()
    }
}

/**
 * Pure offscreen Canvas/Bitmap renderer that consumes ReceiptDisplayModel directly,
 * independent of screen size, scroll state, or Activity windows.
 */
object ReceiptBitmapRenderer {
    private const val PREVIEW_BG_COLOR = 0xFFE9E6DF.toInt()

    fun renderPNGPages(
        model: ReceiptDisplayModel,
        snapshot: ReceiptSnapshot,
        paperStyle: ReceiptPaperStyle,
        background: ReceiptExportBackground,
        maxPixelBudget: Int = ReceiptExportPlanner.MAX_PIXEL_BUDGET,
        maxSingleHeightPx: Int = ReceiptExportPlanner.MAX_SINGLE_HEIGHT_PX
    ): List<ReceiptRenderedPage> {
        val hasBg = background == ReceiptExportBackground.WITH_BACKGROUND
        val plan = ReceiptExportPlanner.planExport(
            model = model,
            hasBackground = hasBg,
            maxPixelBudget = maxPixelBudget,
            maxSingleHeightPx = maxSingleHeightPx
        )

        return plan.pages.mapIndexedNotNull { index, pageModel ->
            val bitmap = renderSinglePageBitmap(
                model = pageModel,
                paperStyle = paperStyle,
                hasBackground = hasBg,
                targetWidthPx = plan.targetWidthPx,
                scale = plan.scaleFactor
            )
            try {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                val bytes = out.toByteArray()
                val fileName = ReceiptExportNaming.sanitizedFileName(
                    snapshot = snapshot,
                    pageIndex = index,
                    totalPages = plan.pages.size
                )
                ReceiptRenderedPage(
                    fileName = fileName,
                    pngBytes = bytes,
                    widthPx = bitmap.width,
                    heightPx = bitmap.height
                )
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun renderSinglePageBitmap(
        model: ReceiptDisplayModel,
        paperStyle: ReceiptPaperStyle,
        hasBackground: Boolean,
        targetWidthPx: Int,
        scale: Float
    ): Bitmap {
        fun dp(v: Float): Float = v * scale

        val outerPadH = if (hasBackground) dp(20f) else 0f
        val outerPadV = if (hasBackground) dp(24f) else 0f
        val paperLeft = outerPadH
        val paperWidth = targetWidthPx - outerPadH * 2f
        val contentPadH = dp(22f)
        val contentWidth = (paperWidth - contentPadH * 2f).roundToInt().coerceAtLeast(100)
        val toothHeight = dp(5f)

        val primaryColor = paperStyle.textHex.toInt()
        val secondaryColor = paperStyle.secondaryTextHex.toInt()
        val dividerColor = paperStyle.dividerHex.toInt()
        val paperColor = paperStyle.paperHex.toInt()

        val brandCnPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = dp(22f)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        val brandEnPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = dp(9f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.30f
            textAlign = Paint.Align.CENTER
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = dp(17f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = dp(10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.18f
            textAlign = Paint.Align.CENTER
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = dp(11f)
            fontFeatureSettings = "tnum"
            textAlign = Paint.Align.CENTER
        }
        val scenePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = dp(11f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val headerLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = dp(10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.10f
        }
        val rowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = dp(13f)
            fontFeatureSettings = "tnum"
        }
        val rowBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = dp(13f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = dp(10f)
            fontFeatureSettings = "tnum"
            letterSpacing = 0.15f
            textAlign = Paint.Align.CENTER
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = dp(10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.18f
            textAlign = Paint.Align.CENTER
        }

        // Measure dynamic content height
        val titleLayout = StaticLayout.Builder.obtain(model.title, 0, model.title.length, titlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()

        var innerH = dp(14f) + dp(30f) + dp(4f) + dp(14f) + dp(12f) + titleLayout.height + dp(6f)
        if (model.subtitle != null) innerH += dp(16f)
        innerH += dp(16f)
        if (model.spanNote != null) innerH += dp(15f)
        if (model.sceneLabel != null) innerH += dp(18f)
        innerH += dp(12f)

        val emptyLayout = model.emptyStateMessage?.let { msg ->
            StaticLayout.Builder.obtain(msg, 0, msg.length, datePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
        }

        data class MeasuredRow(val leftLayout: StaticLayout, val rightText: String, val bold: Boolean, val stackVertical: Boolean)

        fun measureRow(left: String, right: String, bold: Boolean): MeasuredRow {
            val paint = if (bold) rowBoldPaint else rowPaint
            val rightW = paint.measureText(right)
            val gap = dp(10f)
            val availLeft = (contentWidth - rightW - gap).roundToInt()
            val stack = availLeft < dp(90f)
            val leftWidth = if (stack) contentWidth else availLeft
            val layout = StaticLayout.Builder.obtain(left, 0, left.length, paint, leftWidth).build()
            return MeasuredRow(layout, right, bold, stack)
        }

        val measuredBreakdown = mutableListOf<MeasuredRow>()
        val measuredTotals = mutableListOf<MeasuredRow>()
        val measuredMeta = mutableListOf<MeasuredRow>()

        if (emptyLayout != null) {
            innerH += dp(16f) + emptyLayout.height + dp(36f)
        } else {
            if (model.breakdownRows.isNotEmpty()) {
                innerH += dp(14f)
                if (model.breakdownHeader != null) innerH += dp(18f)
                model.breakdownRows.forEach { row ->
                    val m = measureRow(row.leftText, row.rightText, bold = false)
                    measuredBreakdown.add(m)
                    innerH += m.leftLayout.height + (if (m.stackVertical) dp(20f) else 0f) + dp(7f)
                }
                innerH += dp(8f)
            }

            val totalPairs = listOfNotNull(
                model.totalExpenseText?.let { "EXPENSE" to (it to true) },
                model.totalIncomeText?.let { "INCOME" to (it to false) },
                model.balanceText?.let { "BALANCE" to (it to true) }
            )
            if (totalPairs.isNotEmpty()) {
                innerH += dp(14f)
                totalPairs.forEach { (k, pair) ->
                    val m = measureRow(k, pair.first, bold = pair.second)
                    measuredTotals.add(m)
                    innerH += m.leftLayout.height + (if (m.stackVertical) dp(20f) else 0f) + dp(6f)
                }
                innerH += dp(8f)
            }

            if (model.metaRows.isNotEmpty()) {
                innerH += dp(14f)
                model.metaRows.forEach { row ->
                    val m = measureRow(row.leftText, row.rightText, bold = false)
                    measuredMeta.add(m)
                    innerH += m.leftLayout.height + (if (m.stackVertical) dp(20f) else 0f) + dp(6f)
                }
                innerH += dp(8f)
            }
        }

        if (model.barcodeBars.isNotEmpty()) {
            innerH += dp(36f)
        }
        innerH += dp(18f) + dp(18f) + dp(16f)

        val totalBitmapHeight = ceil(outerPadV * 2f + toothHeight * 2f + innerH).toInt().coerceAtLeast(100)
        val bitmap = Bitmap.createBitmap(targetWidthPx, totalBitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (hasBackground) {
            canvas.drawColor(PREVIEW_BG_COLOR)
        }

        val paperTop = outerPadV + toothHeight
        val paperBottom = paperTop + innerH

        // Subtle shadow only when background is enabled
        if (hasBackground) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x10000000
                style = Paint.Style.FILL
            }
            canvas.drawRect(
                paperLeft + dp(2f),
                paperTop + dp(4f),
                paperLeft + paperWidth + dp(2f),
                paperBottom + dp(4f),
                shadowPaint
            )
        }

        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paperColor
            style = Paint.Style.FILL
        }

        // Top serrated edge
        val toothW = dp(10f)
        val toothCount = max(1, (paperWidth / toothW).toInt())
        val step = paperWidth / toothCount
        val topSerrated = Path().apply {
            moveTo(paperLeft, paperTop)
            for (i in 0 until toothCount) {
                lineTo(paperLeft + i * step + step * 0.5f, paperTop - toothHeight)
                lineTo(paperLeft + (i + 1) * step, paperTop)
            }
            close()
        }
        canvas.drawPath(topSerrated, paperPaint)

        // Main paper body
        canvas.drawRect(paperLeft, paperTop, paperLeft + paperWidth, paperBottom, paperPaint)

        // Bottom serrated edge
        val bottomSerrated = Path().apply {
            moveTo(paperLeft, paperBottom)
            for (i in 0 until toothCount) {
                lineTo(paperLeft + i * step + step * 0.5f, paperBottom + toothHeight)
                lineTo(paperLeft + (i + 1) * step, paperBottom)
            }
            close()
        }
        canvas.drawPath(bottomSerrated, paperPaint)

        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            strokeWidth = dp(0.9f)
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(3f)), 0f)
        }

        fun drawDashedDivider(y: Float) {
            canvas.drawLine(paperLeft + contentPadH, y, paperLeft + paperWidth - contentPadH, y, dashPaint)
        }

        val centerX = paperLeft + paperWidth / 2f
        var y = paperTop + dp(18f)

        // Brand
        y += dp(20f)
        canvas.drawText("余 白", centerX, y, brandCnPaint)
        y += dp(13f)
        canvas.drawText("B A L A N C E", centerX, y, brandEnPaint)
        y += dp(16f)

        // Title
        canvas.save()
        canvas.translate(paperLeft + contentPadH, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + dp(6f)

        model.subtitle?.let { sub ->
            y += dp(11f)
            canvas.drawText(sub, centerX, y, subtitlePaint)
            y += dp(5f)
        }
        y += dp(12f)
        canvas.drawText(model.dateRangeText, centerX, y, datePaint)
        y += dp(4f)

        model.spanNote?.let { note ->
            y += dp(12f)
            canvas.drawText(note, centerX, y, datePaint)
            y += dp(3f)
        }
        model.sceneLabel?.let { scene ->
            y += dp(14f)
            canvas.drawText(scene, centerX, y, scenePaint)
            y += dp(4f)
        }
        y += dp(10f)

        fun drawMeasuredRow(m: MeasuredRow) {
            val paint = if (m.bold) rowBoldPaint else rowPaint
            canvas.save()
            canvas.translate(paperLeft + contentPadH, y)
            m.leftLayout.draw(canvas)
            canvas.restore()

            val rightX = paperLeft + paperWidth - contentPadH - paint.measureText(m.rightText)
            if (m.stackVertical) {
                y += m.leftLayout.height + dp(15f)
                canvas.drawText(m.rightText, rightX, y, paint)
                y += dp(5f)
            } else {
                val baseline = y - paint.ascent()
                canvas.drawText(m.rightText, rightX, baseline, paint)
                y += m.leftLayout.height
            }
        }

        if (emptyLayout != null) {
            drawDashedDivider(y)
            y += dp(20f)
            canvas.save()
            canvas.translate(paperLeft + contentPadH, y)
            emptyLayout.draw(canvas)
            canvas.restore()
            y += emptyLayout.height + dp(24f)
        } else {
            if (measuredBreakdown.isNotEmpty()) {
                drawDashedDivider(y)
                y += dp(14f)
                model.breakdownHeader?.let { hdr ->
                    y += dp(10f)
                    canvas.drawText(hdr, paperLeft + contentPadH, y, headerLabelPaint)
                    y += dp(8f)
                }
                measuredBreakdown.forEach { m ->
                    drawMeasuredRow(m)
                    y += dp(7f)
                }
                y += dp(6f)
            }

            if (measuredTotals.isNotEmpty()) {
                drawDashedDivider(y)
                y += dp(14f)
                measuredTotals.forEach { m ->
                    drawMeasuredRow(m)
                    y += dp(6f)
                }
                y += dp(6f)
            }

            if (measuredMeta.isNotEmpty()) {
                drawDashedDivider(y)
                y += dp(14f)
                measuredMeta.forEach { m ->
                    drawMeasuredRow(m)
                    y += dp(6f)
                }
                y += dp(6f)
            }
        }

        if (model.barcodeBars.isNotEmpty()) {
            y += dp(6f)
            val bars = model.barcodeBars
            val totalUnits = bars.sum() + max(0, bars.size - 1) * 1.5f
            val barcodeW = dp(148f)
            val barcodeH = dp(28f)
            val unitScale = if (totalUnits > 0f) barcodeW / totalUnits else 1f
            var bx = centerX - barcodeW / 2f
            val barPaint = Paint().apply { style = Paint.Style.FILL }
            bars.forEachIndexed { idx, w ->
                barPaint.color = primaryColor
                barPaint.alpha = if (idx % 2 == 0) 255 else 217
                val bw = w * unitScale
                canvas.drawRect(bx, y, bx + bw, y + barcodeH, barPaint)
                bx += bw + 1.5f * unitScale
            }
            y += barcodeH + dp(10f)
        }

        y += dp(10f)
        canvas.drawText(model.receiptCode, centerX, y, codePaint)
        y += dp(16f)
        canvas.drawText(model.footerText, centerX, y, footerPaint)

        return bitmap
    }
}

sealed interface ReceiptSaveResult {
    data object Success : ReceiptSaveResult
    data class Failure(val message: String) : ReceiptSaveResult
}

object ReceiptPhotoSaver {
    suspend fun saveToGallery(context: Context, pages: List<ReceiptRenderedPage>): ReceiptSaveResult =
        withContext(Dispatchers.IO) {
            if (pages.isEmpty()) return@withContext ReceiptSaveResult.Failure("小票图片生成失败，请重试。")
            val resolver = context.contentResolver
            try {
                for (page in pages) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, page.fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Balance")
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }
                    val uri: Uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext ReceiptSaveResult.Failure("无法创建相册文件。")
                    try {
                        resolver.openOutputStream(uri)?.use { stream ->
                            stream.write(page.pngBytes)
                            stream.flush()
                        } ?: return@withContext ReceiptSaveResult.Failure("写入相册失败。")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                            resolver.update(uri, done, null, null)
                        }
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }
                }
                ReceiptSaveResult.Success
            } catch (e: SecurityException) {
                ReceiptSaveResult.Failure("未获得相册写入权限，请在系统设置中授权。")
            } catch (e: Exception) {
                ReceiptSaveResult.Failure("保存失败：${e.localizedMessage ?: "未知错误"}")
            }
        }
}

object ReceiptShareHelper {
    private const val SHARE_DIR = "receipt_share"

    fun cleanupStaleFiles(context: Context, maxAgeMillis: Long = 3_600_000L) {
        val dir = File(context.cacheDir, SHARE_DIR)
        if (!dir.exists()) return
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    suspend fun createShareIntent(context: Context, pages: List<ReceiptRenderedPage>): Intent? =
        withContext(Dispatchers.IO) {
            if (pages.isEmpty()) return@withContext null
            cleanupStaleFiles(context)
            val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
            val suffix = UUID.randomUUID().toString().take(8)
            val authority = "${context.packageName}.fileprovider"

            val uris = ArrayList<Uri>(pages.size)
            for (page in pages) {
                val base = page.fileName.removeSuffix(".png")
                val file = File(dir, "${base}_$suffix.png")
                FileOutputStream(file).use { it.write(page.pngBytes) }
                uris.add(FileProvider.getUriForFile(context, authority, file))
            }

            if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/png"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
}
