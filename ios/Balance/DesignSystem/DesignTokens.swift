import SwiftUI

enum DesignTokens {
    enum Colors {
        static let background = Color(hex: 0xF8F7F3)
        static let paper = Color(hex: 0xFFFDF8)
        static let primaryText = Color(hex: 0x252521)
        static let secondaryText = Color(hex: 0x76766F)
        static let divider = Color(hex: 0xDEDCD4)
        static let accent = Color(hex: 0x28513D)
        static let income = Color(hex: 0x347456)
        static let expense = Color(hex: 0xB45449)
        static let selection = Color(hex: 0xDFE9DF)
    }

    enum Spacing {
        static let xs: CGFloat = 4
        static let sm: CGFloat = 8
        static let md: CGFloat = 12
        static let lg: CGFloat = 16
        static let pageHorizontal: CGFloat = 20
        static let xl: CGFloat = 24
        static let xxl: CGFloat = 32
    }

    enum Radius {
        static let sm: CGFloat = 8
        static let md: CGFloat = 10
        static let lg: CGFloat = 12
    }

    enum IconSize {
        static let sm: CGFloat = 16
        static let md: CGFloat = 20
        static let lg: CGFloat = 24
    }

    enum AnimationDuration {
        static let fast: Double = 0.12
        static let normal: Double = 0.18
        static let slow: Double = 0.24
    }

    enum Typography {
        static let brandTitle = Font.system(size: 22, weight: .semibold, design: .serif)
        static let brandSubtitle = Font.system(size: 9, weight: .medium, design: .default)
        static let heroAmount = Font.system(size: 36, weight: .semibold, design: .default).monospacedDigit()
        static let heroSymbol = Font.system(size: 22, weight: .medium, design: .default)
        static let heroDecimal = Font.system(size: 24, weight: .semibold, design: .default).monospacedDigit()
        static let sectionTitle = Font.system(size: 16, weight: .medium, design: .default)
        static let overviewSub = Font.system(size: 13.5, weight: .regular, design: .default).monospacedDigit()
        static let body = Font.system(size: 14, weight: .regular, design: .default)
        static let bodyAmount = Font.system(size: 14, weight: .medium, design: .default).monospacedDigit()
        static let caption = Font.system(size: 12, weight: .regular, design: .default)
        static let captionAmount = Font.system(size: 12, weight: .medium, design: .default).monospacedDigit()
        static let calendarDay = Font.system(size: 15, weight: .regular, design: .default).monospacedDigit()
        static let calendarAmount = Font.system(size: 10.5, weight: .medium, design: .default).monospacedDigit()
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }
}

struct ReceiptDashedDivider: View {
    var color: Color = DesignTokens.Colors.divider

    var body: some View {
        GeometryReader { geometry in
            Path { path in
                path.move(to: CGPoint(x: 0, y: 0.5))
                path.addLine(to: CGPoint(x: geometry.size.width, y: 0.5))
            }
            .stroke(color, style: StrokeStyle(lineWidth: 1, dash: [4, 3]))
        }
        .frame(height: 1)
        .accessibilityHidden(true)
    }
}

struct ReceiptSerratedEdge: View {
    var fillColor: Color = DesignTokens.Colors.paper
    var strokeColor: Color = DesignTokens.Colors.divider.opacity(0.6)
    var toothWidth: CGFloat = 10
    var toothHeight: CGFloat = 5

    var body: some View {
        GeometryReader { geometry in
            let width = geometry.size.width
            let count = max(1, Int(width / toothWidth))
            let step = width / CGFloat(count)

            Path { path in
                path.move(to: .zero)
                for i in 0..<count {
                    let xMid = CGFloat(i) * step + step * 0.5
                    let xEnd = CGFloat(i + 1) * step
                    path.addLine(to: CGPoint(x: xMid, y: toothHeight))
                    path.addLine(to: CGPoint(x: xEnd, y: 0))
                }
                path.closeSubpath()
            }
            .fill(fillColor)
            .overlay(
                Path { path in
                    path.move(to: .zero)
                    for i in 0..<count {
                        let xMid = CGFloat(i) * step + step * 0.5
                        let xEnd = CGFloat(i + 1) * step
                        path.addLine(to: CGPoint(x: xMid, y: toothHeight))
                        path.addLine(to: CGPoint(x: xEnd, y: 0))
                    }
                }
                .stroke(strokeColor, lineWidth: 0.75)
            )
        }
        .frame(height: toothHeight)
        .accessibilityHidden(true)
    }
}

struct CategoryIconView: View {
    let iconKey: String
    var size: CGFloat = 16
    var color: Color = DesignTokens.Colors.primaryText

    var body: some View {
        Image(systemName: Self.sfSymbolName(for: iconKey))
            .font(.system(size: size, weight: .regular))
            .foregroundStyle(color)
            .frame(width: size + 8, height: size + 8)
    }

    static let allCategoryIconKeys: [String] = [
        "food", "coffee", "transport", "shopping",
        "daily", "clothing", "beauty", "entertainment",
        "education", "medical", "housing", "communication",
        "gift", "travel", "salary", "bonus",
        "investment", "reimbursement", "other"
    ]

    static func sfSymbolName(for key: String) -> String {
        switch key {
        case "food": return "fork.knife"
        case "coffee": return "cup.and.saucer"
        case "transport": return "tram"
        case "shopping": return "bag"
        case "daily": return "basket"
        case "clothing": return "tshirt"
        case "beauty": return "sparkles"
        case "entertainment": return "ticket"
        case "education": return "book"
        case "medical": return "cross.case"
        case "housing": return "house"
        case "communication": return "antenna.radiowaves.left.and.right"
        case "gift": return "gift"
        case "travel": return "airplane"
        case "salary": return "banknote"
        case "bonus": return "star"
        case "investment": return "chart.line.uptrend.xyaxis"
        case "reimbursement": return "doc.text"
        case "wechat": return "message"
        case "alipay": return "qrcode"
        case "bankCard": return "creditcard"
        case "cash": return "banknote"
        case "wallet": return "wallet.pass"
        case "transfer": return "arrow.left.arrow.right"
        default: return "square.grid.2x2"
        }
    }
}
