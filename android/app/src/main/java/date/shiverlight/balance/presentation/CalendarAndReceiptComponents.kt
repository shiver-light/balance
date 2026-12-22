package date.shiverlight.balance.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import date.shiverlight.balance.designsystem.CategoryIcon
import date.shiverlight.balance.designsystem.DesignTokens
import date.shiverlight.balance.designsystem.LunarCalendarHelper
import date.shiverlight.balance.designsystem.ReceiptDashedDivider
import date.shiverlight.balance.designsystem.ReceiptSerratedEdge
import date.shiverlight.balance.domain.AmountParser
import date.shiverlight.balance.domain.CalendarDisplayMode
import date.shiverlight.balance.domain.CategoryRecord
import date.shiverlight.balance.domain.DailySummary
import date.shiverlight.balance.domain.DateHelper
import date.shiverlight.balance.domain.LedgerScene
import date.shiverlight.balance.domain.TransactionRecord
import date.shiverlight.balance.domain.TransactionType
import kotlin.math.roundToInt

@Composable
fun CalendarGrid(
    year: Int,
    month: Int,
    selectedDateKey: String,
    todayDateKey: String,
    displayMode: CalendarDisplayMode,
    dailySummaries: Map<String, DailySummary>,
    showLunarCalendar: Boolean = false,
    hapticsEnabled: Boolean = true,
    onSelectDay: (Int) -> Unit,
    onLongPressDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")
    val cells = DateHelper.calendarGridDays(year, month)
    val rows = cells.chunked(7)
    val haptics = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEach { label ->
                Text(
                    text = label,
                    style = DesignTokens.Typography.caption,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp)
                )
            }
        }

        rows.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                        )
                    } else {
                        val key = DateHelper.makeDateKey(year, month, day)
                        CalendarDayCell(
                            day = day,
                            dateKey = key,
                            isSelected = key == selectedDateKey,
                            isToday = key == todayDateKey,
                            displayMode = displayMode,
                            summary = dailySummaries[key],
                            showLunarCalendar = showLunarCalendar,
                            onClick = { onSelectDay(day) },
                            onLongClick = {
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onLongPressDay(day)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CalendarDayCell(
    day: Int,
    dateKey: String,
    isSelected: Boolean,
    isToday: Boolean,
    displayMode: CalendarDisplayMode,
    summary: DailySummary?,
    showLunarCalendar: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val income = summary?.incomeCents ?: 0L
    val expense = summary?.expenseCents ?: 0L
    val hasAnyRecord = income > 0L || expense > 0L

    val dayColor = when {
        isSelected -> DesignTokens.Colors.accent
        hasAnyRecord || isToday -> DesignTokens.Colors.primaryText
        else -> DesignTokens.Colors.secondaryText.copy(alpha = 0.75f)
    }

    val a11yDescription = buildString {
        append("${day}日")
        if (isToday) append("，今天")
        if (expense > 0L) append("，支出 ${AmountParser.formatCompact(expense)}")
        if (income > 0L) append("，收入 ${AmountParser.formatCompact(income)}")
        if (expense == 0L && income == 0L) append("，无记录")
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(DesignTokens.Radius.sm))
            .background(if (isSelected) DesignTokens.Colors.selection else Color.Transparent)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(top = 4.dp, start = 1.dp, end = 1.dp)
    ) {
        Text(
            text = day.toString(),
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = dayColor,
            style = DesignTokens.Typography.calendarDay
        )

        Box(
            modifier = Modifier
                .padding(top = 1.dp, bottom = 1.dp)
                .width(10.dp)
                .height(1.5.dp)
                .background(if (isToday) DesignTokens.Colors.accent else Color.Transparent)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.height(26.dp)
        ) {
            if (!hasAnyRecord) {
                if (showLunarCalendar) {
                    val lunar = LunarCalendarHelper.shortLabel(dateKey)
                    if (lunar.isNotEmpty()) {
                        Text(
                            text = lunar,
                            fontSize = 9.5.sp,
                            color = if (isSelected) DesignTokens.Colors.accent.copy(alpha = 0.85f) else DesignTokens.Colors.tertiaryText,
                            maxLines = 1
                        )
                    }
                }
            } else {
                when (displayMode) {
                CalendarDisplayMode.BOTH -> {
                    if (expense > 0L) {
                        CompactCellAmount(
                            AmountParser.formatCalendarCell(-expense, includeSign = true),
                            DesignTokens.Colors.expense
                        )
                    }
                    if (income > 0L) {
                        CompactCellAmount(
                            AmountParser.formatCalendarCell(income, includeSign = true),
                            DesignTokens.Colors.income
                        )
                    }
                }
                CalendarDisplayMode.BALANCE -> {
                    if (hasAnyRecord) {
                        val bal = income - expense
                        val color = if (bal >= 0L) DesignTokens.Colors.income else DesignTokens.Colors.expense
                        CompactCellAmount(AmountParser.formatCalendarCell(bal, includeSign = true), color)
                    }
                }
                CalendarDisplayMode.INCOME -> {
                    if (income > 0L) {
                        CompactCellAmount(
                            AmountParser.formatCalendarCell(income, includeSign = true),
                            DesignTokens.Colors.income
                        )
                    }
                }
                CalendarDisplayMode.EXPENSE -> {
                    if (expense > 0L) {
                        CompactCellAmount(
                            AmountParser.formatCalendarCell(-expense, includeSign = true),
                            DesignTokens.Colors.expense
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun CompactCellAmount(text: String, color: Color) {
    val fontSize = if (text.length > 6) 9.sp else 10.5.sp
    Text(
        text = text,
        color = color,
        fontSize = fontSize,
        lineHeight = 12.sp,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        style = DesignTokens.Typography.calendarAmount
    )
}

@Composable
fun DailyReceiptCard(
    dateKey: String,
    summary: DailySummary,
    transactions: List<TransactionRecord>,
    categoriesById: Map<String, CategoryRecord>,
    scenesById: Map<String, LedgerScene> = emptyMap(),
    accountsById: Map<String, date.shiverlight.balance.domain.AccountRecord> = emptyMap(),
    showSerratedEdge: Boolean = true,
    isMultiSelect: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    onTapTransaction: (TransactionRecord) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onLongPressTransaction: ((TransactionRecord) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DesignTokens.Colors.paper)
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = DateHelper.formatDotDate(dateKey),
                    style = DesignTokens.Typography.sectionTitle
                )
                Spacer(modifier = Modifier.width(DesignTokens.Spacing.sm))
                Text(
                    text = DateHelper.weekdayFullChinese(dateKey),
                    style = DesignTokens.Typography.caption
                )
                Spacer(modifier = Modifier.weight(1f))
                if (summary.incomeCents > 0L) {
                    Text(
                        text = "+${AmountParser.formatCompact(summary.incomeCents)}",
                        style = DesignTokens.Typography.captionAmount,
                        color = DesignTokens.Colors.income
                    )
                    Spacer(modifier = Modifier.width(DesignTokens.Spacing.sm))
                }
                if (summary.expenseCents > 0L) {
                    Text(
                        text = "-${AmountParser.formatCompact(summary.expenseCents)}",
                        style = DesignTokens.Typography.captionAmount,
                        color = DesignTokens.Colors.expense
                    )
                }
            }

            Spacer(modifier = Modifier.height(DesignTokens.Spacing.xs))

            if (transactions.isEmpty()) {
                Text(
                    text = "这一天，还没有记录。",
                    style = DesignTokens.Typography.body,
                    color = DesignTokens.Colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = DesignTokens.Spacing.xl)
                )
            } else {
                transactions.forEachIndexed { index, tx ->
                    val cat = categoriesById[tx.categoryId]
                    val scene = tx.sceneId?.let { scenesById[it] }
                    val isSelected = tx.id in selectedIds
                    SwipeToDeleteReceiptRow(
                        enabled = !isMultiSelect,
                        onDelete = { onDeleteTransaction(tx.id) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isMultiSelect) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isSelected) DesignTokens.Colors.accent else DesignTokens.Colors.tertiaryText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            val accName = accountsById[tx.accountId]?.name
                            TransactionRow(
                                transaction = tx,
                                categoryName = if (tx.type == TransactionType.TRANSFER) "转账" else (cat?.name ?: "其他"),
                                categoryIcon = if (tx.type == TransactionType.TRANSFER) "transfer" else (cat?.icon ?: "other"),
                                sceneName = scene?.name,
                                timeText = DateHelper.formatTime(tx.dateEpochMillis, tx.occurredTimeZoneId),
                                accountName = accName,
                                onClick = { onTapTransaction(tx) },
                                onLongClick = { onLongPressTransaction?.invoke(tx) }
                            )
                        }
                    }
                    if (index < transactions.lastIndex) {
                        ReceiptDashedDivider()
                    }
                }
            }
        }

        if (showSerratedEdge) {
            ReceiptSerratedEdge()
        }
    }
}

@Composable
private fun SwipeToDeleteReceiptRow(
    enabled: Boolean = true,
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    val maxRevealPx = 160f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(64.dp)
                .fillMaxHeight()
                .background(DesignTokens.Colors.expense)
                .clickable {
                    offsetX = 0f
                    onDelete()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "删除",
                style = DesignTokens.Typography.caption,
                color = DesignTokens.Colors.onAccent
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(if (enabled) offsetX.roundToInt() else 0, 0) }
                .background(DesignTokens.Colors.paper)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            offsetX = (offsetX + dragAmount).coerceIn(-maxRevealPx, 0f)
                        },
                        onDragEnd = {
                            offsetX = if (offsetX < -maxRevealPx * 0.5f) -maxRevealPx else 0f
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(
    transaction: TransactionRecord,
    categoryName: String,
    categoryIcon: String,
    sceneName: String?,
    timeText: String? = null,
    accountName: String? = null,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = DesignTokens.Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIcon(
            iconKey = categoryIcon,
            contentDescription = categoryName,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(DesignTokens.Spacing.md))

        Column(modifier = Modifier.weight(1f)) {
            val hasRemark = !transaction.remark.isNullOrEmpty()
            val hasScene = !sceneName.isNullOrEmpty()
            Text(
                text = if (hasRemark) transaction.remark!! else categoryName,
                style = DesignTokens.Typography.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitleText = listOfNotNull(
                if (hasRemark) categoryName else null,
                if (hasScene) sceneName else null,
                timeText?.takeIf { it.isNotEmpty() },
                accountName?.takeIf { it.isNotEmpty() }
            ).takeIf { it.isNotEmpty() }?.joinToString(" · ")
            if (subtitleText != null || !transaction.type.isOrdinaryStatIncluded) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (subtitleText != null) {
                        Text(
                            text = subtitleText,
                            style = DesignTokens.Typography.caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!transaction.type.isOrdinaryStatIncluded) {
                        Text(
                            text = transaction.type.displayName,
                            fontSize = 10.sp,
                            color = DesignTokens.Colors.secondaryText,
                            modifier = Modifier
                                .border(0.75.dp, DesignTokens.Colors.divider, RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        val (amountText, amountColor) = when (transaction.type) {
            TransactionType.INCOME -> "+${AmountParser.formatCompact(transaction.amount)}" to DesignTokens.Colors.income
            TransactionType.EXPENSE -> "-${AmountParser.formatCompact(transaction.amount)}" to DesignTokens.Colors.expense
            TransactionType.REIMBURSEMENT, TransactionType.REIMBURSEMENT_RECORD, TransactionType.TRANSFER ->
                AmountParser.formatCompact(transaction.amount) to DesignTokens.Colors.secondaryText
        }
        Text(
            text = amountText,
            style = DesignTokens.Typography.bodyAmount,
            color = amountColor,
            maxLines = 1
        )
    }
}
