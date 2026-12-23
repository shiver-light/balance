package date.shiverlight.balance.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.LocalBalanceColors
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.designsystem.ReceiptSerratedEdge
import date.shiverlight.balance.domain.ReceiptDisplayModel
import date.shiverlight.balance.domain.ReceiptDisplayModelBuilder
import date.shiverlight.balance.domain.ReceiptExportBackground
import date.shiverlight.balance.domain.ReceiptExportNaming
import date.shiverlight.balance.domain.ReceiptExportState
import date.shiverlight.balance.domain.ReceiptInteractionState
import date.shiverlight.balance.domain.ReceiptPaperStyle
import date.shiverlight.balance.domain.ReceiptPrivacyMode
import date.shiverlight.balance.domain.ReceiptPrivacyOptions
import date.shiverlight.balance.domain.ReceiptSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class ReceiptPalette(
    val paperBackground: Color,
    val primaryInk: Color,
    val secondaryInk: Color,
    val dashedLine: Color
) {
    companion object {
        fun from(style: ReceiptPaperStyle): ReceiptPalette = ReceiptPalette(
            paperBackground = Color(style.paperHex),
            primaryInk = Color(style.textHex),
            secondaryInk = Color(style.secondaryTextHex),
            dashedLine = Color(style.dividerHex)
        )
    }
}

object ReceiptTheme {
    val previewBackground = Color(0xFFE9E6DF)
    val paperBackground = Color(0xFFFFFDF7)
    val primaryInk = Color(0xFF292824)
    val secondaryInk = Color(0xFF77736B)
    val dashedLine = Color(0xFFAAA69D)
}

/**
 * Pure, self-contained thermal-paper receipt composable (zero DB/navigation/toolbar dependencies).
 */
@Composable
fun ReceiptLayout(
    model: ReceiptDisplayModel,
    paperStyle: ReceiptPaperStyle = ReceiptPaperStyle.ORIGINAL,
    includeShadow: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = remember(paperStyle) { ReceiptPalette.from(paperStyle) }
    val baseModifier = modifier
        .widthIn(max = 380.dp)
        .fillMaxWidth()
    val decoratedModifier = if (includeShadow) {
        baseModifier.shadow(elevation = 3.dp, ambientColor = Color.Black.copy(alpha = 0.08f))
    } else {
        baseModifier
    }

    Column(modifier = decoratedModifier) {
        ReceiptSerratedTopEdge(fillColor = palette.paperBackground)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.paperBackground)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "余 白",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 3.sp,
                    color = palette.primaryInk
                )
                Text(
                    text = "B A L A N C E",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 3.sp,
                    color = palette.secondaryInk
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = model.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    color = palette.primaryInk,
                    textAlign = TextAlign.Center
                )
                model.subtitle?.let { sub ->
                    Text(
                        text = sub,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 2.sp,
                        color = palette.secondaryInk
                    )
                }
                Text(
                    text = model.dateRangeText,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = palette.secondaryInk
                )
                model.spanNote?.let { note ->
                    Text(text = note, fontSize = 10.sp, color = palette.secondaryInk)
                }
                model.sceneLabel?.let { scene ->
                    Text(
                        text = scene,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.primaryInk,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            if (model.emptyStateMessage != null) {
                ReceiptDashedDivider(color = palette.dashedLine)
                Text(
                    text = model.emptyStateMessage,
                    fontSize = 13.sp,
                    color = palette.secondaryInk,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                if (model.breakdownRows.isNotEmpty()) {
                    ReceiptDashedDivider(color = palette.dashedLine)
                    model.breakdownHeader?.let { hdr ->
                        Text(
                            text = hdr,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.sp,
                            color = palette.secondaryInk,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        model.breakdownRows.forEach { row ->
                            ReceiptKeyValueRow(left = row.leftText, right = row.rightText, isBold = false, ink = palette.primaryInk)
                        }
                    }
                }

                if (model.totalExpenseText != null || model.totalIncomeText != null || model.balanceText != null) {
                    ReceiptDashedDivider(color = palette.dashedLine)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        model.totalExpenseText?.let { ReceiptKeyValueRow("EXPENSE", it, isBold = true, ink = palette.primaryInk) }
                        model.totalIncomeText?.let { ReceiptKeyValueRow("INCOME", it, isBold = false, ink = palette.primaryInk) }
                        model.balanceText?.let { ReceiptKeyValueRow("BALANCE", it, isBold = true, ink = palette.primaryInk) }
                    }
                }

                if (model.metaRows.isNotEmpty()) {
                    ReceiptDashedDivider(color = palette.dashedLine)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        model.metaRows.forEach { row ->
                            ReceiptKeyValueRow(row.leftText, row.rightText, isBold = false, ink = palette.primaryInk)
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
            ) {
                if (model.barcodeBars.isNotEmpty()) {
                    ReceiptDecorativeBarcode(bars = model.barcodeBars, ink = palette.primaryInk)
                }
                Text(
                    text = model.receiptCode,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    color = palette.secondaryInk
                )
                Text(
                    text = model.footerText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.8.sp,
                    color = palette.primaryInk
                )
            }
        }

        ReceiptSerratedEdge(fillColor = palette.paperBackground, strokeColor = palette.dashedLine.copy(alpha = 0.45f))
    }
}

@Composable
private fun ReceiptKeyValueRow(left: String, right: String, isBold: Boolean, ink: Color) {
    val weight = if (isBold) FontWeight.SemiBold else FontWeight.Normal
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = left,
            fontSize = 13.sp,
            fontWeight = weight,
            color = ink,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = right,
            fontSize = 13.sp,
            fontWeight = weight,
            style = TextStyle(fontFeatureSettings = "tnum"),
            color = ink,
            maxLines = 1
        )
    }
}

@Composable
private fun ReceiptSerratedTopEdge(fillColor: Color) {
    Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
        val toothW = 10.dp.toPx()
        val count = max(1, (size.width / toothW).toInt())
        val step = size.width / count
        val h = size.height
        val path = Path().apply {
            moveTo(0f, h)
            for (i in 0 until count) {
                lineTo(i * step + step * 0.5f, 0f)
                lineTo((i + 1) * step, h)
            }
            close()
        }
        drawPath(path = path, color = fillColor)
    }
}

@Composable
private fun ReceiptDecorativeBarcode(bars: List<Float>, ink: Color) {
    val totalUnits = bars.sum() + max(0, bars.size - 1) * 1.5f
    Canvas(
        modifier = Modifier
            .width(148.dp)
            .height(28.dp)
            .semantics { invisibleToUser() }
    ) {
        if (totalUnits <= 0f) return@Canvas
        val scale = size.width / totalUnits
        var x = 0f
        bars.forEachIndexed { idx, w ->
            val barW = w * scale
            drawRect(
                color = if (idx % 2 == 0) ink else ink.copy(alpha = 0.85f),
                topLeft = Offset(x, 0f),
                size = Size(barW, size.height)
            )
            x += barW + 1.5f * scale
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptPreviewDialog(
    snapshot: ReceiptSnapshot,
    defaultPrivacyMode: ReceiptPrivacyMode = ReceiptPrivacyMode.EXPENSE_ONLY,
    printAnimationEnabled: Boolean = true,
    tearEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    onPaperStyleChange: (ReceiptPaperStyle) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val outerBgColor = if (LocalBalanceColors.current.isDark) DesignTokens.Colors.background else ReceiptTheme.previewBackground

    var options by remember(defaultPrivacyMode) { mutableStateOf(ReceiptPrivacyOptions(mode = defaultPrivacyMode)) }
    var paperStyle by remember { mutableStateOf(ReceiptPreferences.loadPaperStyle(context)) }
    var exportBackground by remember { mutableStateOf(ReceiptPreferences.loadExportBackground(context)) }

    var interactionState by remember { mutableStateOf(ReceiptInteractionState.IDLE) }
    var hasPlayedPrint by remember { mutableStateOf(false) }
    val printProgress = remember { Animatable(1f) }
    val bgAlpha = remember { Animatable(1f) }
    val toolbarAlpha = remember { Animatable(1f) }
    var tearOffsetX by remember { mutableFloatStateOf(0f) }

    var exportState by remember { mutableStateOf<ReceiptExportState>(ReceiptExportState.Idle) }
    var exportGeneration by remember { mutableIntStateOf(0) }
    var cachedKey by remember { mutableStateOf<String?>(null) }
    var cachedPages by remember { mutableStateOf<List<ReceiptRenderedPage>?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }

    val model = remember(snapshot, options) {
        ReceiptDisplayModelBuilder.build(snapshot, options)
    }
    val palette = remember(paperStyle) { ReceiptPalette.from(paperStyle) }

    val reduceMotion = remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) {
            false
        }
    }

    fun showToast(msg: String) {
        toastMessage = msg
        scope.launch {
            delay(2400L)
            if (toastMessage == msg) toastMessage = null
        }
    }

    fun skipPrintAnimation() {
        if (interactionState != ReceiptInteractionState.PRINTING) return
        scope.launch {
            printProgress.snapTo(1f)
            bgAlpha.snapTo(1f)
            toolbarAlpha.snapTo(1f)
            interactionState = ReceiptInteractionState.READY
        }
    }

    fun invalidateCache(stricter: Boolean) {
        cachedPages = null
        cachedKey = null
        if (stricter) {
            exportGeneration += 1
            if (exportState.isBusy) exportState = ReceiptExportState.Idle
        }
    }

    // Play print animation once on initial entry
    LaunchedEffect(Unit) {
        if (!hasPlayedPrint) {
            hasPlayedPrint = true
            if (reduceMotion || !printAnimationEnabled) {
                interactionState = ReceiptInteractionState.READY
                printProgress.snapTo(1f)
                bgAlpha.snapTo(1f)
                toolbarAlpha.snapTo(1f)
            } else {
                interactionState = ReceiptInteractionState.PRINTING
                printProgress.snapTo(0f)
                bgAlpha.snapTo(0f)
                toolbarAlpha.snapTo(0f)
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                launch { bgAlpha.animateTo(1f, tween(150)) }
                printProgress.animateTo(1f, tween(780, easing = FastOutSlowInEasing))
                delay(100L)
                if (interactionState == ReceiptInteractionState.PRINTING) {
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    interactionState = ReceiptInteractionState.READY
                    toolbarAlpha.animateTo(1f, tween(150))
                }
            }
        }
    }

    // Stop animation cleanly on background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && interactionState == ReceiptInteractionState.PRINTING) {
                skipPrintAnimation()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exportGeneration += 1
        }
    }

    suspend fun ensureRenderedPages(
        frozenModel: ReceiptDisplayModel,
        frozenStyle: ReceiptPaperStyle,
        frozenBg: ReceiptExportBackground,
        key: String
    ): List<ReceiptRenderedPage> {
        if (cachedKey == key && cachedPages != null) return cachedPages!!
        val pages = withContext(Dispatchers.Default) {
            ReceiptBitmapRenderer.renderPNGPages(
                model = frozenModel,
                snapshot = snapshot,
                paperStyle = frozenStyle,
                background = frozenBg
            )
        }
        cachedKey = key
        cachedPages = pages
        return pages
    }

    fun executeSave() {
        if (exportState.isBusy || model.emptyStateMessage != null) return
        skipPrintAnimation()
        val frozenModel = model
        val frozenStyle = paperStyle
        val frozenBg = exportBackground
        val frozenKey = ReceiptExportNaming.cacheKey(snapshot, options, frozenStyle, frozenBg)
        val gen = exportGeneration
        exportState = ReceiptExportState.Rendering

        scope.launch {
            val pages = ensureRenderedPages(frozenModel, frozenStyle, frozenBg, frozenKey)
            if (gen != exportGeneration) {
                exportState = ReceiptExportState.Idle
                return@launch
            }
            exportState = ReceiptExportState.Saving
            val result = ReceiptPhotoSaver.saveToGallery(context, pages)
            if (gen != exportGeneration) {
                exportState = ReceiptExportState.Idle
                return@launch
            }
            when (result) {
                is ReceiptSaveResult.Success -> {
                    exportState = ReceiptExportState.Idle
                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    showToast("已保存至相册")
                }
                is ReceiptSaveResult.Failure -> {
                    exportState = ReceiptExportState.Failed(result.message)
                    showToast(result.message)
                }
            }
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            executeSave()
        } else {
            val msg = "未获得存储写入权限，请在系统设置中授权。"
            exportState = ReceiptExportState.Failed(msg)
            showToast(msg)
        }
    }

    fun triggerSave() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        executeSave()
    }

    fun triggerShare() {
        if (exportState.isBusy || model.emptyStateMessage != null) return
        skipPrintAnimation()
        val frozenModel = model
        val frozenStyle = paperStyle
        val frozenBg = exportBackground
        val frozenKey = ReceiptExportNaming.cacheKey(snapshot, options, frozenStyle, frozenBg)
        val gen = exportGeneration
        exportState = ReceiptExportState.Rendering

        scope.launch {
            val pages = ensureRenderedPages(frozenModel, frozenStyle, frozenBg, frozenKey)
            if (gen != exportGeneration) {
                exportState = ReceiptExportState.Idle
                return@launch
            }
            exportState = ReceiptExportState.Sharing
            val intent = ReceiptShareHelper.createShareIntent(context, pages)
            if (gen != exportGeneration) {
                exportState = ReceiptExportState.Idle
                return@launch
            }
            exportState = ReceiptExportState.Idle
            if (intent != null) {
                context.startActivity(Intent.createChooser(intent, "分享生活小票"))
            } else {
                showToast("准备分享文件失败，请重试。")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(outerBgColor.copy(alpha = bgAlpha.value))
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(interactionState) {
                    detectTapGestures { skipPrintAnimation() }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("返回", color = DesignTokens.Colors.primaryText)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(snapshot.receiptType.navTitle, style = DesignTokens.Typography.sectionTitle)
                    Spacer(modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(56.dp))
                }

                // Thin Printer Exit Slot (hidden after tear-off)
                if (interactionState != ReceiptInteractionState.DETACHED) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 396.dp)
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3A3833).copy(alpha = 0.85f))
                        )
                        Box(
                            modifier = Modifier
                                .widthIn(max = 386.dp)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(Color.Black.copy(alpha = 0.10f))
                        )
                    }
                }

                // Scrollable Receipt Content
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState, enabled = interactionState != ReceiptInteractionState.PRINTING && interactionState != ReceiptInteractionState.TEARING)
                        .padding(horizontal = DesignTokens.Spacing.xl, vertical = DesignTokens.Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (tearEnabled && (interactionState == ReceiptInteractionState.READY || interactionState == ReceiptInteractionState.TEARING)) {
                        var stripWidthPx by remember { mutableFloatStateOf(1f) }
                        val progress = (abs(tearOffsetX) / (stripWidthPx * 0.6f)).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .widthIn(max = 380.dp)
                                .fillMaxWidth()
                                .height(24.dp)
                                .onSizeChanged { stripWidthPx = max(1, it.width).toFloat() }
                                .pointerInput(interactionState) {
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            if (interactionState == ReceiptInteractionState.READY) {
                                                interactionState = ReceiptInteractionState.TEARING
                                            }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            tearOffsetX += dragAmount
                                        },
                                        onDragEnd = {
                                            if (abs(tearOffsetX) >= stripWidthPx * 0.6f) {
                                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                tearOffsetX = 0f
                                                interactionState = ReceiptInteractionState.DETACHED
                                            } else {
                                                tearOffsetX = 0f
                                                interactionState = ReceiptInteractionState.READY
                                            }
                                        },
                                        onDragCancel = {
                                            tearOffsetX = 0f
                                            interactionState = ReceiptInteractionState.READY
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            ReceiptDashedDivider(color = palette.dashedLine.copy(alpha = 0.85f))
                            Box(
                                modifier = Modifier
                                    .align(if (tearOffsetX >= 0f) Alignment.CenterStart else Alignment.CenterEnd)
                                    .fillMaxWidth(progress)
                                    .height(6.dp)
                                    .background(ReceiptTheme.previewBackground.copy(alpha = 0.9f))
                            )
                        }
                    }

                    val animatedTearOffset by animateFloatAsState(
                        targetValue = tearOffsetX,
                        animationSpec = tween(120),
                        label = "tear_offset"
                    )
                    val tiltDeg = ((animatedTearOffset / 900f) * 2.5f).coerceIn(-2.5f, 2.5f)
                    val slideY = if (interactionState == ReceiptInteractionState.PRINTING) {
                        -(1f - printProgress.value) * 650f
                    } else 0f

                    Box(
                        modifier = Modifier
                            .clipToBounds()
                            .graphicsLayer {
                                translationX = animatedTearOffset * 0.12f
                                translationY = slideY
                                rotationZ = tiltDeg
                            }
                    ) {
                        ReceiptLayout(
                            model = model,
                            paperStyle = paperStyle,
                            includeShadow = true
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }

                // Bottom Action Bar: 外观 | 隐私 | 保存图片 | 分享
                HorizontalDivider(color = DesignTokens.Colors.divider, thickness = 0.75.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(toolbarAlpha.value)
                        .background(DesignTokens.Colors.paper)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showAppearanceSheet = true },
                        enabled = !exportState.isBusy
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Description, contentDescription = "外观", modifier = Modifier.size(20.dp), tint = DesignTokens.Colors.primaryText)
                            Text("外观", fontSize = 11.sp, color = DesignTokens.Colors.primaryText)
                        }
                    }
                    TextButton(
                        onClick = { showPrivacySheet = true },
                        enabled = !exportState.isBusy
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.VisibilityOff, contentDescription = "隐私", modifier = Modifier.size(20.dp), tint = DesignTokens.Colors.primaryText)
                            Text("隐私", fontSize = 11.sp, color = DesignTokens.Colors.primaryText)
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Button(
                        onClick = { triggerSave() },
                        enabled = !exportState.isBusy && model.emptyStateMessage == null,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DesignTokens.Colors.accent,
                            contentColor = DesignTokens.Colors.onAccent
                        )
                    ) {
                        if (exportState is ReceiptExportState.Saving || exportState is ReceiptExportState.Rendering) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DesignTokens.Colors.onAccent)
                        } else {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("保存图片", fontSize = 14.sp)
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    TextButton(
                        onClick = { triggerShare() },
                        enabled = !exportState.isBusy && model.emptyStateMessage == null
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.Share, contentDescription = "分享", modifier = Modifier.size(20.dp), tint = DesignTokens.Colors.primaryText)
                            Text("分享", fontSize = 11.sp, color = DesignTokens.Colors.primaryText)
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            ) {
                Text(
                    text = toastMessage.orEmpty(),
                    fontSize = 13.sp,
                    color = Color.White,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xEB292824))
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }
    }

    if (showAppearanceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAppearanceSheet = false },
            containerColor = DesignTokens.Colors.paper
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("纸张样式", style = DesignTokens.Typography.sectionTitle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReceiptPaperStyle.entries.forEach { style ->
                        val selected = paperStyle == style
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    paperStyle = style
                                    onPaperStyleChange(style)
                                    invalidateCache(stricter = false)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(style.paperHex))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.divider,
                                        shape = RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.width(28.dp).height(3.dp).background(Color(style.textHex)))
                                    Box(Modifier.width(34.dp).height(1.5.dp).background(Color(style.dividerHex)))
                                    Box(Modifier.width(22.dp).height(2.dp).background(Color(style.secondaryTextHex)))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = style.displayName,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText
                            )
                        }
                    }
                }

                Text("导出背景", style = DesignTokens.Typography.sectionTitle)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReceiptExportBackground.entries.forEachIndexed { idx, bg ->
                        SegmentedButton(
                            selected = exportBackground == bg,
                            onClick = {
                                exportBackground = bg
                                ReceiptPreferences.saveExportBackground(context, bg)
                                invalidateCache(stricter = false)
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, ReceiptExportBackground.entries.size)
                        ) {
                            Text(bg.displayName)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showPrivacySheet) {
        AlertDialog(
            onDismissRequest = { showPrivacySheet = false },
            containerColor = DesignTokens.Colors.paper,
            title = { Text("隐私设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReceiptPrivacyMode.entries.forEach { mode ->
                        val selected = options.mode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val stricter = mode.strictnessRank > options.mode.strictnessRank
                                    options = options.copy(mode = mode)
                                    invalidateCache(stricter = stricter)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) DesignTokens.Colors.accent else DesignTokens.Colors.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Text("✓", color = DesignTokens.Colors.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    HorizontalDivider(color = DesignTokens.Colors.divider)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("隐藏场景名称", modifier = Modifier.weight(1f))
                        Switch(
                            checked = options.hideSceneName,
                            onCheckedChange = {
                                val stricter = it && !options.hideSceneName
                                options = options.copy(hideSceneName = it)
                                invalidateCache(stricter = stricter)
                            }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("隐藏自定义分类名称", modifier = Modifier.weight(1f))
                        Switch(
                            checked = options.hideCustomCategoryNames,
                            onCheckedChange = {
                                val stricter = it && !options.hideCustomCategoryNames
                                options = options.copy(hideCustomCategoryNames = it)
                                invalidateCache(stricter = stricter)
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacySheet = false }) {
                    Text("完成", color = DesignTokens.Colors.accent)
                }
            }
        )
    }
}
