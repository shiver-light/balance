package date.shiverlight.balance.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object DesignTokens {
    object Colors {
        val background: Color @Composable get() = LocalBalanceColors.current.background
        val paper: Color @Composable get() = LocalBalanceColors.current.surface
        val surface: Color @Composable get() = LocalBalanceColors.current.surface
        val elevatedSurface: Color @Composable get() = LocalBalanceColors.current.elevatedSurface
        val primaryText: Color @Composable get() = LocalBalanceColors.current.primaryText
        val secondaryText: Color @Composable get() = LocalBalanceColors.current.secondaryText
        val tertiaryText: Color @Composable get() = LocalBalanceColors.current.tertiaryText
        val divider: Color @Composable get() = LocalBalanceColors.current.divider
        val accent: Color @Composable get() = LocalBalanceColors.current.accent
        val onAccent: Color @Composable get() = LocalBalanceColors.current.onAccent
        val income: Color @Composable get() = LocalBalanceColors.current.income
        val expense: Color @Composable get() = LocalBalanceColors.current.expense
        val selection: Color @Composable get() = LocalBalanceColors.current.selection
        val selectedText: Color @Composable get() = LocalBalanceColors.current.selectedText
        val destructive: Color @Composable get() = LocalBalanceColors.current.destructive
        val disabled: Color @Composable get() = LocalBalanceColors.current.disabled
        val keyboardBackground: Color @Composable get() = LocalBalanceColors.current.keyboardBackground
        val keyboardKey: Color @Composable get() = LocalBalanceColors.current.keyboardKey
        val chartPrimary: Color @Composable get() = LocalBalanceColors.current.chartPrimary
        val chartSecondary: Color @Composable get() = LocalBalanceColors.current.chartSecondary
    }

    object Spacing {
        val xs = 4.dp
        val sm = 8.dp
        val md = 12.dp
        val lg = 16.dp
        val pageHorizontal = 20.dp
        val xl = 24.dp
        val xxl = 32.dp
    }

    object Radius {
        val sm = 8.dp
        val md = 10.dp
        val lg = 12.dp
    }

    object IconSize {
        val sm = 16.dp
        val md = 20.dp
        val lg = 24.dp
    }

    object AnimationDuration {
        const val fast = 120
        const val normal = 180
        const val slow = 240
    }

    object Typography {
        val brandTitle: TextStyle
            @Composable get() = TextStyle(
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Serif,
                color = Colors.primaryText
            )
        val brandSubtitle: TextStyle
            @Composable get() = TextStyle(
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 3.sp,
                color = Colors.secondaryText
            )
        val heroAmount: TextStyle
            @Composable get() = TextStyle(
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = Colors.primaryText
            )
        val heroSymbol: TextStyle
            @Composable get() = TextStyle(
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                color = Colors.primaryText
            )
        val heroDecimal: TextStyle
            @Composable get() = TextStyle(
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = Colors.primaryText
            )
        val sectionTitle: TextStyle
            @Composable get() = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Colors.primaryText
            )
        val overviewSub: TextStyle
            @Composable get() = TextStyle(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Normal,
                fontFeatureSettings = "tnum"
            )
        val body: TextStyle
            @Composable get() = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Colors.primaryText
            )
        val bodyAmount: TextStyle
            @Composable get() = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
                color = Colors.primaryText
            )
        val caption: TextStyle
            @Composable get() = TextStyle(
                fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            color = Colors.secondaryText
        )
        val captionAmount = TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum"
        )
        val calendarDay = TextStyle(
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            fontFeatureSettings = "tnum"
        )
        val calendarAmount = TextStyle(
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum"
        )
    }
}

@Composable
fun ReceiptDashedDivider(
    modifier: Modifier = Modifier,
    color: Color = DesignTokens.Colors.divider
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .clearAndSetSemantics {}
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )
    }
}

@Composable
fun ReceiptSerratedEdge(
    modifier: Modifier = Modifier,
    fillColor: Color = DesignTokens.Colors.paper,
    strokeColor: Color = DesignTokens.Colors.divider.copy(alpha = 0.6f)
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(5.dp)
            .clearAndSetSemantics {}
    ) {
        val toothWidth = 10.dp.toPx()
        val count = kotlin.math.max(1, (size.width / toothWidth).toInt())
        val step = size.width / count
        val h = size.height

        val fillPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            for (i in 0 until count) {
                lineTo(i * step + step * 0.5f, h)
                lineTo((i + 1) * step, 0f)
            }
            close()
        }
        drawPath(path = fillPath, color = fillColor)

        val strokePath = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f)
            for (i in 0 until count) {
                lineTo(i * step + step * 0.5f, h)
                lineTo((i + 1) * step, 0f)
            }
        }
        drawPath(
            path = strokePath,
            color = strokeColor,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.75.dp.toPx())
        )
    }
}

@Composable
fun CategoryIcon(
    iconKey: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = DesignTokens.Colors.primaryText,
    size: Dp = 18.dp
) {
    Icon(
        imageVector = categoryVector(iconKey),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
    )
}

val allCategoryIconKeys = listOf(
    "food", "coffee", "transport", "shopping",
    "daily", "clothing", "beauty", "entertainment",
    "education", "medical", "housing", "communication",
    "gift", "travel", "salary", "bonus",
    "investment", "reimbursement", "other",
    "wechat", "alipay", "bankCard", "cash", "wallet", "transfer"
)

fun categoryVector(key: String): ImageVector = when (key) {
    "food" -> Icons.Outlined.Restaurant
    "coffee" -> Icons.Outlined.LocalCafe
    "transport" -> Icons.Outlined.DirectionsTransit
    "shopping" -> Icons.Outlined.ShoppingBag
    "daily" -> Icons.Outlined.ShoppingBasket
    "clothing" -> Icons.Outlined.Checkroom
    "beauty" -> Icons.Outlined.AutoAwesome
    "entertainment" -> Icons.Outlined.ConfirmationNumber
    "education" -> Icons.Outlined.Book
    "medical" -> Icons.Outlined.LocalHospital
    "housing" -> Icons.Outlined.Home
    "communication" -> Icons.Outlined.PhoneAndroid
    "gift" -> Icons.Outlined.CardGiftcard
    "travel" -> Icons.Outlined.AirplanemodeActive
    "salary" -> Icons.Outlined.AccountBalanceWallet
    "bonus" -> Icons.Outlined.StarOutline
    "investment" -> Icons.AutoMirrored.Outlined.TrendingUp
    "reimbursement" -> Icons.Outlined.Description
    "wechat", "alipay", "wallet" -> Icons.Outlined.AccountBalanceWallet
    "bankCard" -> Icons.Outlined.ConfirmationNumber
    "cash" -> Icons.Outlined.AccountBalanceWallet
    "transfer" -> Icons.Outlined.GridView
    else -> Icons.Outlined.GridView
}
