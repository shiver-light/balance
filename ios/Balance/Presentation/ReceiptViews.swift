import SwiftUI
import Photos
import UIKit

struct ReceiptTheme {
    static let previewBackground = Color(hex: 0xE9E6DF)

    let paperBackground: Color
    let primaryInk: Color
    let secondaryInk: Color
    let dashedLine: Color

    init(style: ReceiptPaperStyle = .original) {
        self.paperBackground = Color(hex: style.paperHex)
        self.primaryInk = Color(hex: style.textHex)
        self.secondaryInk = Color(hex: style.secondaryTextHex)
        self.dashedLine = Color(hex: style.dividerHex)
    }

    static let paperBackground = Color(hex: ReceiptPaperStyle.original.paperHex)
    static let primaryInk = Color(hex: ReceiptPaperStyle.original.textHex)
    static let secondaryInk = Color(hex: ReceiptPaperStyle.original.secondaryTextHex)
    static let dashedLine = Color(hex: ReceiptPaperStyle.original.dividerHex)
}

/// Pure, self-contained thermal-paper receipt view (zero dependency on database, navigation, or toolbars).
/// Directly reused by ImageRenderer for high-res PNG export.
struct ReceiptLayoutView: View {
    let model: ReceiptDisplayModel
    var paperStyle: ReceiptPaperStyle = .original
    var includeShadow: Bool = true

    private var theme: ReceiptTheme { ReceiptTheme(style: paperStyle) }

    var body: some View {
        VStack(spacing: 0) {
            ReceiptSerratedTopEdge(fillColor: theme.paperBackground)

            VStack(spacing: 14) {
                // Brand header
                VStack(spacing: 3) {
                    Text("余 白")
                        .font(.system(size: 22, weight: .semibold, design: .serif))
                        .tracking(3)
                        .foregroundStyle(theme.primaryInk)
                    Text("B A L A N C E")
                        .font(.system(size: 9, weight: .medium))
                        .tracking(3)
                        .foregroundStyle(theme.secondaryInk)
                }
                .padding(.top, 8)

                // Title & Date Range
                VStack(spacing: 4) {
                    Text(model.title)
                        .font(.system(size: 17, weight: .semibold))
                        .tracking(1.2)
                        .foregroundStyle(theme.primaryInk)
                        .multilineTextAlignment(.center)

                    if let subtitle = model.subtitle {
                        Text(subtitle)
                            .font(.system(size: 10, weight: .medium))
                            .tracking(2)
                            .foregroundStyle(theme.secondaryInk)
                    }

                    Text(model.dateRangeText)
                        .font(.system(size: 11, weight: .regular).monospacedDigit())
                        .foregroundStyle(theme.secondaryInk)

                    if let spanNote = model.spanNote {
                        Text(spanNote)
                            .font(.system(size: 10))
                            .foregroundStyle(theme.secondaryInk)
                    }

                    if let sceneLabel = model.sceneLabel {
                        Text(sceneLabel)
                            .font(.system(size: 11, weight: .medium))
                            .foregroundStyle(theme.primaryInk)
                            .padding(.top, 2)
                    }
                }

                if let emptyMsg = model.emptyStateMessage {
                    ReceiptDashedDivider(color: theme.dashedLine)
                    Text(emptyMsg)
                        .font(.system(size: 13))
                        .foregroundStyle(theme.secondaryInk)
                        .multilineTextAlignment(.center)
                        .padding(.vertical, 24)
                } else {
                    if !model.breakdownRows.isEmpty {
                        ReceiptDashedDivider(color: theme.dashedLine)

                        if let header = model.breakdownHeader {
                            Text(header)
                                .font(.system(size: 10, weight: .medium))
                                .tracking(1)
                                .foregroundStyle(theme.secondaryInk)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }

                        VStack(spacing: 7) {
                            ForEach(model.breakdownRows) { row in
                                receiptKeyValueRow(left: row.leftText, right: row.rightText, isBold: false)
                            }
                        }
                    }

                    if model.totalExpenseText != nil || model.totalIncomeText != nil || model.balanceText != nil {
                        ReceiptDashedDivider(color: theme.dashedLine)

                        VStack(spacing: 6) {
                            if let exp = model.totalExpenseText {
                                receiptKeyValueRow(left: "EXPENSE", right: exp, isBold: true)
                            }
                            if let inc = model.totalIncomeText {
                                receiptKeyValueRow(left: "INCOME", right: inc, isBold: false)
                            }
                            if let bal = model.balanceText {
                                receiptKeyValueRow(left: "BALANCE", right: bal, isBold: true)
                            }
                        }
                    }

                    if !model.metaRows.isEmpty {
                        ReceiptDashedDivider(color: theme.dashedLine)

                        VStack(spacing: 6) {
                            ForEach(model.metaRows) { row in
                                receiptKeyValueRow(left: row.leftText, right: row.rightText, isBold: false)
                            }
                        }
                    }
                }

                // Decorative Barcode & Footer
                VStack(spacing: 6) {
                    if !model.barcodeBars.isEmpty {
                        ReceiptDecorativeBarcodeView(bars: model.barcodeBars, inkColor: theme.primaryInk)
                            .padding(.top, 8)
                            .accessibilityHidden(true)
                    }

                    Text(model.receiptCode)
                        .font(.system(size: 10, weight: .medium).monospacedDigit())
                        .tracking(1.5)
                        .foregroundStyle(theme.secondaryInk)

                    Text(model.footerText)
                        .font(.system(size: 10, weight: .medium))
                        .tracking(1.8)
                        .foregroundStyle(theme.primaryInk)
                        .padding(.top, 2)
                }
                .padding(.bottom, 10)
            }
            .padding(.horizontal, 22)
            .padding(.vertical, 12)
            .background(theme.paperBackground)

            ReceiptSerratedEdge(fillColor: theme.paperBackground, strokeColor: theme.dashedLine.opacity(0.45))
        }
        .shadow(color: includeShadow ? Color.black.opacity(0.06) : .clear, radius: includeShadow ? 8 : 0, x: 0, y: includeShadow ? 3 : 0)
    }

    private func receiptKeyValueRow(left: String, right: String, isBold: Bool) -> some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .firstTextBaseline, spacing: 10) {
                Text(left)
                    .font(.system(size: 13, weight: isBold ? .semibold : .regular))
                    .foregroundStyle(theme.primaryInk)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 8)
                Text(right)
                    .font(.system(size: 13, weight: isBold ? .semibold : .regular).monospacedDigit())
                    .foregroundStyle(theme.primaryInk)
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
            }

            VStack(alignment: .leading, spacing: 2) {
                Text(left)
                    .font(.system(size: 13, weight: isBold ? .semibold : .regular))
                    .foregroundStyle(theme.primaryInk)
                Text(right)
                    .font(.system(size: 13, weight: isBold ? .semibold : .regular).monospacedDigit())
                    .foregroundStyle(theme.primaryInk)
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
    }
}

private struct ReceiptSerratedTopEdge: View {
    var fillColor: Color = ReceiptTheme.paperBackground
    var toothWidth: CGFloat = 10
    var toothHeight: CGFloat = 5

    var body: some View {
        GeometryReader { geometry in
            let width = geometry.size.width
            let count = max(1, Int(width / toothWidth))
            let step = width / CGFloat(count)

            Path { path in
                path.move(to: CGPoint(x: 0, y: toothHeight))
                for i in 0..<count {
                    let xMid = CGFloat(i) * step + step * 0.5
                    let xEnd = CGFloat(i + 1) * step
                    path.addLine(to: CGPoint(x: xMid, y: 0))
                    path.addLine(to: CGPoint(x: xEnd, y: toothHeight))
                }
                path.closeSubpath()
            }
            .fill(fillColor)
        }
        .frame(height: toothHeight)
    }
}

private struct ReceiptDecorativeBarcodeView: View {
    let bars: [Double]
    var inkColor: Color = ReceiptTheme.primaryInk

    var body: some View {
        HStack(spacing: 1.5) {
            ForEach(Array(bars.enumerated()), id: \.offset) { idx, width in
                Rectangle()
                    .fill(idx % 2 == 0 ? inkColor : inkColor.opacity(0.85))
                    .frame(width: width, height: 28)
            }
        }
        .frame(height: 28)
    }
}

// MARK: - Phase 5B High-Res PNG Export, Photo Library & Share

struct ReceiptRenderedPage: Equatable {
    let fileName: String
    let pngData: Data
    let widthPx: Int
    let heightPx: Int
}

enum ReceiptExportRenderer {
    @MainActor
    static func renderPNGPages(
        model: ReceiptDisplayModel,
        snapshot: ReceiptSnapshot,
        paperStyle: ReceiptPaperStyle,
        background: ReceiptExportBackground,
        maxPixelBudget: Int = ReceiptExportPlanner.maxPixelBudget,
        maxSingleHeightPx: Int = ReceiptExportPlanner.maxSingleHeightPx
    ) -> [ReceiptRenderedPage] {
        let hasBg = background == .withBackground
        let plan = ReceiptExportPlanner.planExport(
            model: model,
            hasBackground: hasBg,
            maxPixelBudget: maxPixelBudget,
            maxSingleHeightPx: maxSingleHeightPx
        )

        var pages: [ReceiptRenderedPage] = []
        let logicalWidth = ReceiptExportPlanner.logicalPaperWidthPt

        for (index, pageModel) in plan.pages.enumerated() {
            let content = Group {
                if hasBg {
                    ReceiptLayoutView(model: pageModel, paperStyle: paperStyle, includeShadow: true)
                        .frame(width: logicalWidth - 40)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 24)
                        .background(ReceiptTheme.previewBackground)
                } else {
                    ReceiptLayoutView(model: pageModel, paperStyle: paperStyle, includeShadow: false)
                        .frame(width: logicalWidth)
                        .background(Color.clear)
                }
            }
            .environment(\.colorScheme, .light)

            let renderer = ImageRenderer(content: content)
            renderer.scale = plan.scaleFactor
            renderer.isOpaque = hasBg

            guard let cgImage = renderer.cgImage else { continue }
            let uiImage = UIImage(cgImage: cgImage)
            guard let pngData = uiImage.pngData() else { continue }

            let fileName = ReceiptExportNaming.sanitizedFileName(
                for: snapshot,
                pageIndex: index,
                totalPages: plan.pages.count
            )
            pages.append(ReceiptRenderedPage(
                fileName: fileName,
                pngData: pngData,
                widthPx: cgImage.width,
                heightPx: cgImage.height
            ))
        }
        return pages
    }
}

enum ReceiptSaveError: LocalizedError, Equatable {
    case permissionDenied
    case renderFailed
    case writeFailed(String)

    var errorDescription: String? {
        switch self {
        case .permissionDenied:
            return "未获得相册写入权限，请在系统设置中允许“添加照片”。"
        case .renderFailed:
            return "小票图片生成失败，请重试。"
        case .writeFailed(let msg):
            return "保存失败：\(msg)"
        }
    }
}

enum ReceiptPhotoSaver {
    static func saveToPhotoLibrary(pages: [ReceiptRenderedPage]) async -> Result<Void, ReceiptSaveError> {
        guard !pages.isEmpty else { return .failure(.renderFailed) }

        let status = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        guard status == .authorized || status == .limited else {
            return .failure(.permissionDenied)
        }

        do {
            try await PHPhotoLibrary.shared().performChanges {
                for page in pages {
                    let request = PHAssetCreationRequest.forAsset()
                    request.addResource(with: .photo, data: page.pngData, options: nil)
                }
            }
            return .success(())
        } catch {
            return .failure(.writeFailed(error.localizedDescription))
        }
    }
}

enum ReceiptTempShareStorage {
    static func shareDirectory() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent("receipt_share", isDirectory: true)
    }

    static func cleanupStaleFiles(olderThan interval: TimeInterval = 3600) {
        let dir = shareDirectory()
        guard let urls = try? FileManager.default.contentsOfDirectory(
            at: dir,
            includingPropertiesForKeys: [.creationDateKey],
            options: .skipsHiddenFiles
        ) else { return }
        let cutoff = Date().addingTimeInterval(-interval)
        for url in urls {
            let values = try? url.resourceValues(forKeys: [.creationDateKey])
            if let created = values?.creationDate, created < cutoff {
                try? FileManager.default.removeItem(at: url)
            }
        }
    }

    static func writeShareFiles(pages: [ReceiptRenderedPage]) throws -> [URL] {
        cleanupStaleFiles()
        let dir = shareDirectory()
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let uniqueSuffix = UUID().uuidString.prefix(8)
        return try pages.map { page in
            let stem = (page.fileName as NSString).deletingPathExtension
            let ext = (page.fileName as NSString).pathExtension
            let uniqueName = "\(stem)_\(uniqueSuffix).\(ext)"
            let url = dir.appendingPathComponent(uniqueName)
            try page.pngData.write(to: url, options: .atomic)
            return url
        }
    }
}

private struct ReceiptShareActivitySheet: UIViewControllerRepresentable {
    let items: [URL]
    let onComplete: () -> Void

    func makeUIViewController(context: Context) -> UIActivityViewController {
        let controller = UIActivityViewController(activityItems: items, applicationActivities: nil)
        controller.completionWithItemsHandler = { _, _, _, _ in
            onComplete()
        }
        return controller
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

private struct ReceiptSharePayload: Identifiable {
    let id = UUID()
    let urls: [URL]
}

// MARK: - Preview View (Phase 5B Print Animation, Tear-off, Appearance & Export)

struct ReceiptPreviewView: View {
    let snapshot: ReceiptSnapshot
    var defaultPrivacyMode: ReceiptPrivacyMode = .expenseOnly
    var printAnimationEnabled: Bool = true
    var tearEnabled: Bool = true
    var hapticsEnabled: Bool = true
    var onPaperStyleChange: (ReceiptPaperStyle) -> Void = { _ in }

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.appTheme) private var theme

    @State private var options: ReceiptPrivacyOptions = ReceiptPrivacyOptions()
    @State private var paperStyle: ReceiptPaperStyle = Self.loadPaperStyle()
    @State private var exportBackground: ReceiptExportBackground = Self.loadExportBackground()

    @State private var interactionState: ReceiptInteractionState = .idle
    @State private var printRevealProgress: CGFloat = 1.0
    @State private var backgroundOpacity: Double = 1.0
    @State private var toolbarOpacity: Double = 1.0
    @State private var tearOffsetX: CGFloat = 0
    @State private var hasPlayedPrintAnimation = false
    @State private var printTask: Task<Void, Never>?

    @State private var exportState: ReceiptExportState = .idle
    @State private var exportGeneration: Int = 0
    @State private var cachedPages: [ReceiptRenderedPage]?
    @State private var cachedKey: String?
    @State private var sharePayload: ReceiptSharePayload?
    @State private var toastMessage: String?

    @State private var showAppearanceSheet = false
    @State private var showPrivacySheet = false

    private static let paperStyleKey = "balance_receipt_paper_style"
    private static let exportBackgroundKey = "balance_receipt_export_background"

    private static func loadPaperStyle() -> ReceiptPaperStyle {
        guard let raw = UserDefaults.standard.string(forKey: paperStyleKey),
              let style = ReceiptPaperStyle(rawValue: raw) else {
            return .original
        }
        return style
    }

    private static func loadExportBackground() -> ReceiptExportBackground {
        guard let raw = UserDefaults.standard.string(forKey: exportBackgroundKey),
              let bg = ReceiptExportBackground(rawValue: raw) else {
            return .withBackground
        }
        return bg
    }

    init(
        snapshot: ReceiptSnapshot,
        defaultPrivacyMode: ReceiptPrivacyMode = .expenseOnly,
        printAnimationEnabled: Bool = true,
        tearEnabled: Bool = true,
        hapticsEnabled: Bool = true,
        onPaperStyleChange: @escaping (ReceiptPaperStyle) -> Void = { _ in }
    ) {
        self.onPaperStyleChange = onPaperStyleChange
        self.snapshot = snapshot
        self.defaultPrivacyMode = defaultPrivacyMode
        self.printAnimationEnabled = printAnimationEnabled
        self.tearEnabled = tearEnabled
        self.hapticsEnabled = hapticsEnabled
        _options = State(initialValue: ReceiptPrivacyOptions(mode: defaultPrivacyMode))
    }

    var body: some View {
        let model = ReceiptDisplayModelBuilder.build(from: snapshot, options: options)
        let receiptTheme = ReceiptTheme(style: paperStyle)
        let outerPreviewBg = theme.isDark ? theme.background : ReceiptTheme.previewBackground
        let showPrinterSlot = interactionState != .detached

        NavigationStack {
            ZStack(alignment: .top) {
                outerPreviewBg
                    .opacity(backgroundOpacity)
                    .ignoresSafeArea()
                    .onTapGesture {
                        skipPrintAnimationIfNeeded()
                    }

                VStack(spacing: 0) {
                    // Thin thermal printer exit slot at top (hidden after tear-off)
                    if showPrinterSlot {
                        printerSlotView
                            .padding(.top, 10)
                            .padding(.horizontal, 28)
                            .transition(.opacity)
                    }

                    ScrollView {
                        VStack(spacing: 0) {
                            // Optional tear-off strip (only active in ready/tearing states)
                            if tearEnabled && (interactionState == .ready || interactionState == .tearing) {
                                tearOffStripView(theme: receiptTheme, outerBg: outerPreviewBg)
                                    .frame(maxWidth: 380)
                                    .padding(.horizontal, DesignTokens.Spacing.xl)
                            }

                            receiptAnimatedContainer(model: model)
                                .frame(maxWidth: 380)
                                .padding(.horizontal, DesignTokens.Spacing.xl)
                                .padding(.top, (tearEnabled && (interactionState == .ready || interactionState == .tearing)) ? 0 : 8)
                                .padding(.bottom, DesignTokens.Spacing.xxl)
                                .frame(maxWidth: .infinity)
                        }
                    }
                    .scrollDisabled(interactionState == .printing || interactionState == .tearing)
                    .onTapGesture {
                        skipPrintAnimationIfNeeded()
                    }

                    bottomActionBar(model: model)
                        .opacity(toolbarOpacity)
                }

                if let toastMessage {
                    Text(toastMessage)
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 9)
                        .background(Color(hex: 0x292824).opacity(0.92))
                        .clipShape(Capsule())
                        .padding(.top, 16)
                        .transition(.opacity.combined(with: .move(edge: .top)))
                }
            }
            .navigationTitle(snapshot.receiptType.navTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("返回") {
                        cancelAllWork()
                        dismiss()
                    }
                    .foregroundStyle(theme.primaryText)
                }
            }
            .onAppear {
                startInitialPrintAnimationIfNeeded()
            }
            .onDisappear {
                cancelAllWork()
            }
            .onChange(of: scenePhase) { _, newPhase in
                if newPhase != .active && interactionState == .printing {
                    skipPrintAnimationIfNeeded()
                }
            }
            .onChange(of: paperStyle) { _, newVal in
                onPaperStyleChange(newVal)
                invalidateExportCache(strictnessIncreased: false)
            }
            .onChange(of: exportBackground) { _, newVal in
                UserDefaults.standard.set(newVal.rawValue, forKey: Self.exportBackgroundKey)
                invalidateExportCache(strictnessIncreased: false)
            }
            .onChange(of: options) { oldVal, newVal in
                let stricter = newVal.mode.strictnessRank > oldVal.mode.strictnessRank
                    || (!oldVal.hideSceneName && newVal.hideSceneName)
                    || (!oldVal.hideCustomCategoryNames && newVal.hideCustomCategoryNames)
                invalidateExportCache(strictnessIncreased: stricter)
            }
            .sheet(isPresented: $showAppearanceSheet) {
                appearanceSheet
            }
            .sheet(isPresented: $showPrivacySheet) {
                privacySheet
            }
            .sheet(item: $sharePayload) { payload in
                ReceiptShareActivitySheet(items: payload.urls) {
                    sharePayload = nil
                }
            }
        }
    }

    private var printerSlotView: some View {
        VStack(spacing: 3) {
            Capsule()
                .fill(Color(hex: 0x3A3833).opacity(0.85))
                .frame(maxWidth: 396, maxHeight: 5)
            Rectangle()
                .fill(Color.black.opacity(0.10))
                .frame(maxWidth: 386, maxHeight: 2)
        }
        .accessibilityHidden(true)
    }

    private func tearOffStripView(theme receiptTheme: ReceiptTheme, outerBg: Color) -> some View {
        GeometryReader { geo in
            let width = max(1, geo.size.width)
            let progress = min(1.0, abs(tearOffsetX) / (width * 0.6))
            ZStack {
                Color.clear
                HStack(spacing: 6) {
                    ReceiptDashedDivider(color: receiptTheme.dashedLine.opacity(0.85))
                }
                .overlay(alignment: tearOffsetX >= 0 ? .leading : .trailing) {
                    Rectangle()
                        .fill(outerBg.opacity(0.9))
                        .frame(width: width * progress)
                }
            }
            .frame(height: 22)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 8)
                    .onChanged { value in
                        guard interactionState == .ready || interactionState == .tearing else { return }
                        if abs(value.translation.width) > abs(value.translation.height) {
                            interactionState = .tearing
                            tearOffsetX = value.translation.width
                        }
                    }
                    .onEnded { value in
                        guard interactionState == .tearing else { return }
                        if abs(value.translation.width) >= width * 0.6 {
                            if hapticsEnabled {
                                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                            }
                            withAnimation(.easeOut(duration: 0.22)) {
                                interactionState = .detached
                                tearOffsetX = 0
                            }
                        } else {
                            withAnimation(.spring(response: 0.26, dampingFraction: 0.8)) {
                                tearOffsetX = 0
                                interactionState = .ready
                            }
                        }
                    }
            )
        }
        .frame(height: 22)
    }

    private func receiptAnimatedContainer(model: ReceiptDisplayModel) -> some View {
        let tiltDeg = max(-2.5, min(2.5, Double(tearOffsetX / 320.0) * 2.5))
        return ReceiptLayoutView(model: model, paperStyle: paperStyle, includeShadow: true)
            .offset(x: tearOffsetX * 0.12, y: interactionState == .printing ? -(1.0 - printRevealProgress) * 320.0 : 0)
            .rotationEffect(.degrees(tiltDeg), anchor: .top)
            .mask(
                GeometryReader { geo in
                    Rectangle()
                        .frame(
                            width: geo.size.width + 40,
                            height: interactionState == .printing
                                ? max(1, geo.size.height * printRevealProgress)
                                : geo.size.height + 40
                        )
                        .offset(x: -20, y: 0)
                }
            )
    }

    private func bottomActionBar(model: ReceiptDisplayModel) -> some View {
        VStack(spacing: 0) {
            Divider().background(theme.divider)
            HStack(spacing: 10) {
                Button {
                    showAppearanceSheet = true
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: "doc.plaintext")
                            .font(.system(size: 16))
                        Text("外观")
                            .font(.system(size: 11))
                    }
                    .foregroundStyle(theme.primaryText)
                    .frame(minWidth: 48, minHeight: 44)
                }
                .disabled(exportState.isBusy)

                Button {
                    showPrivacySheet = true
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: "eye.slash")
                            .font(.system(size: 16))
                        Text("隐私")
                            .font(.system(size: 11))
                    }
                    .foregroundStyle(theme.primaryText)
                    .frame(minWidth: 48, minHeight: 44)
                }
                .disabled(exportState.isBusy)

                Spacer(minLength: 4)

                Button {
                    triggerSave(model: model)
                } label: {
                    HStack(spacing: 5) {
                        if case .saving = exportState {
                            ProgressView().tint(theme.onAccent).controlSize(.small)
                        } else if case .rendering = exportState {
                            ProgressView().tint(theme.onAccent).controlSize(.small)
                        } else {
                            Image(systemName: "arrow.down.to.line")
                                .font(.system(size: 14, weight: .medium))
                        }
                        Text("保存图片")
                            .font(.system(size: 14, weight: .medium))
                    }
                    .foregroundStyle(theme.onAccent)
                    .padding(.horizontal, 18)
                    .frame(minHeight: 42)
                    .background(theme.accent)
                    .clipShape(Capsule())
                }
                .disabled(exportState.isBusy || model.emptyStateMessage != nil)
                .opacity((exportState.isBusy || model.emptyStateMessage != nil) ? 0.55 : 1.0)

                Button {
                    triggerShare(model: model)
                } label: {
                    VStack(spacing: 3) {
                        if case .sharing = exportState {
                            ProgressView().controlSize(.small)
                        } else {
                            Image(systemName: "square.and.arrow.up")
                                .font(.system(size: 16))
                        }
                        Text("分享")
                            .font(.system(size: 11))
                    }
                    .foregroundStyle(theme.primaryText)
                    .frame(minWidth: 48, minHeight: 44)
                }
                .disabled(exportState.isBusy || model.emptyStateMessage != nil)
                .opacity((exportState.isBusy || model.emptyStateMessage != nil) ? 0.55 : 1.0)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .background(theme.surface)
        }
    }

    private var appearanceSheet: some View {
        NavigationStack {
            List {
                Section("纸张样式") {
                    HStack(spacing: 12) {
                        ForEach(ReceiptPaperStyle.allCases) { style in
                            let selected = paperStyle == style
                            Button {
                                paperStyle = style
                            } label: {
                                VStack(spacing: 8) {
                                    RoundedRectangle(cornerRadius: 6)
                                        .fill(Color(hex: style.paperHex))
                                        .frame(height: 58)
                                        .overlay(
                                            VStack(spacing: 4) {
                                                RoundedRectangle(cornerRadius: 1)
                                                    .fill(Color(hex: style.textHex))
                                                    .frame(width: 28, height: 3)
                                                RoundedRectangle(cornerRadius: 1)
                                                    .fill(Color(hex: style.dividerHex))
                                                    .frame(width: 34, height: 1.5)
                                                RoundedRectangle(cornerRadius: 1)
                                                    .fill(Color(hex: style.secondaryTextHex))
                                                    .frame(width: 22, height: 2)
                                            }
                                        )
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 6)
                                                .stroke(selected ? theme.accent : theme.divider, lineWidth: selected ? 2 : 1)
                                        )
                                    Text(style.displayName)
                                        .font(.system(size: 13, weight: selected ? .semibold : .regular))
                                        .foregroundStyle(selected ? theme.accent : theme.primaryText)
                                }
                                .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 6)
                }

                Section("导出背景") {
                    Picker("背景样式", selection: $exportBackground) {
                        ForEach(ReceiptExportBackground.allCases) { bg in
                            Text(bg.displayName).tag(bg)
                        }
                    }
                    .pickerStyle(.segmented)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("外观设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showAppearanceSheet = false }
                        .foregroundStyle(theme.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }

    private var privacySheet: some View {
        NavigationStack {
            List {
                Section("隐私模式") {
                    Picker("展示模式", selection: $options.mode) {
                        ForEach(ReceiptPrivacyMode.allCases) { mode in
                            Text(mode.rawValue).tag(mode)
                        }
                    }
                    .pickerStyle(.inline)
                }

                Section("隐藏选项") {
                    Toggle("隐藏场景名称", isOn: $options.hideSceneName)
                        .tint(theme.accent)
                    Toggle("隐藏自定义分类名称", isOn: $options.hideCustomCategoryNames)
                        .tint(theme.accent)
                }
            }
            .scrollContentBackground(.hidden)
            .background(theme.background)
            .navigationTitle("隐私设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("完成") { showPrivacySheet = false }
                        .foregroundStyle(theme.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }

    // MARK: - Animation & Export State Machine

    private func startInitialPrintAnimationIfNeeded() {
        guard !hasPlayedPrintAnimation else { return }
        hasPlayedPrintAnimation = true
        if reduceMotion || !printAnimationEnabled {
            interactionState = .ready
            printRevealProgress = 1.0
            backgroundOpacity = 1.0
            toolbarOpacity = 1.0
            return
        }

        interactionState = .printing
        printRevealProgress = 0.0
        backgroundOpacity = 0.0
        toolbarOpacity = 0.0

        if hapticsEnabled {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
        }

        printTask = Task { @MainActor in
            withAnimation(.easeOut(duration: 0.15)) {
                backgroundOpacity = 1.0
            }
            withAnimation(.easeOut(duration: 0.78)) {
                printRevealProgress = 1.0
            }
            try? await Task.sleep(nanoseconds: 880_000_000)
            guard !Task.isCancelled, interactionState == .printing else { return }
            if hapticsEnabled {
                UIImpactFeedbackGenerator(style: .light).impactOccurred()
            }
            interactionState = .ready
            withAnimation(.easeOut(duration: 0.15)) {
                toolbarOpacity = 1.0
            }
        }
    }

    private func skipPrintAnimationIfNeeded() {
        guard interactionState == .printing else { return }
        printTask?.cancel()
        printTask = nil
        withAnimation(.easeOut(duration: 0.15)) {
            printRevealProgress = 1.0
            backgroundOpacity = 1.0
            toolbarOpacity = 1.0
            interactionState = .ready
        }
    }

    private func cancelAllWork() {
        printTask?.cancel()
        printTask = nil
        exportGeneration += 1
        if interactionState == .printing {
            interactionState = .ready
        }
    }

    private func invalidateExportCache(strictnessIncreased: Bool) {
        cachedPages = nil
        cachedKey = nil
        if strictnessIncreased {
            exportGeneration += 1
            if exportState.isBusy {
                exportState = .idle
            }
        }
    }

    @MainActor
    private func renderIfNeeded(
        frozenModel: ReceiptDisplayModel,
        frozenStyle: ReceiptPaperStyle,
        frozenBg: ReceiptExportBackground,
        key: String
    ) -> [ReceiptRenderedPage] {
        if cachedKey == key, let cachedPages {
            return cachedPages
        }
        let pages = ReceiptExportRenderer.renderPNGPages(
            model: frozenModel,
            snapshot: snapshot,
            paperStyle: frozenStyle,
            background: frozenBg
        )
        cachedPages = pages
        cachedKey = key
        return pages
    }

    private func triggerSave(model: ReceiptDisplayModel) {
        guard !exportState.isBusy, model.emptyStateMessage == nil else { return }
        skipPrintAnimationIfNeeded()

        let frozenStyle = paperStyle
        let frozenBg = exportBackground
        let frozenKey = ReceiptExportNaming.cacheKey(
            snapshot: snapshot,
            options: options,
            paperStyle: frozenStyle,
            background: frozenBg
        )
        let requestGen = exportGeneration
        exportState = .rendering

        Task { @MainActor in
            let pages = renderIfNeeded(
                frozenModel: model,
                frozenStyle: frozenStyle,
                frozenBg: frozenBg,
                key: frozenKey
            )
            guard requestGen == exportGeneration else {
                exportState = .idle
                return
            }
            guard !pages.isEmpty else {
                exportState = .failed(ReceiptSaveError.renderFailed.localizedDescription)
                showToast(ReceiptSaveError.renderFailed.localizedDescription)
                return
            }

            exportState = .saving
            let result = await ReceiptPhotoSaver.saveToPhotoLibrary(pages: pages)
            guard requestGen == exportGeneration else {
                exportState = .idle
                return
            }
            switch result {
            case .success:
                exportState = .idle
                if hapticsEnabled {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                }
                showToast("已保存至相册")
            case .failure(let err):
                exportState = .failed(err.localizedDescription)
                showToast(err.localizedDescription)
            }
        }
    }

    private func triggerShare(model: ReceiptDisplayModel) {
        guard !exportState.isBusy, model.emptyStateMessage == nil else { return }
        skipPrintAnimationIfNeeded()

        let frozenStyle = paperStyle
        let frozenBg = exportBackground
        let frozenKey = ReceiptExportNaming.cacheKey(
            snapshot: snapshot,
            options: options,
            paperStyle: frozenStyle,
            background: frozenBg
        )
        let requestGen = exportGeneration
        exportState = .rendering

        Task { @MainActor in
            let pages = renderIfNeeded(
                frozenModel: model,
                frozenStyle: frozenStyle,
                frozenBg: frozenBg,
                key: frozenKey
            )
            guard requestGen == exportGeneration else {
                exportState = .idle
                return
            }
            do {
                exportState = .sharing
                let urls = try ReceiptTempShareStorage.writeShareFiles(pages: pages)
                guard requestGen == exportGeneration else {
                    exportState = .idle
                    return
                }
                exportState = .idle
                sharePayload = ReceiptSharePayload(urls: urls)
            } catch {
                exportState = .failed("准备分享文件失败，请重试。")
                showToast("准备分享文件失败，请重试。")
            }
        }
    }

    private func showToast(_ message: String) {
        withAnimation(.easeOut(duration: 0.18)) {
            toastMessage = message
        }
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 2_400_000_000)
            withAnimation(.easeIn(duration: 0.18)) {
                if toastMessage == message {
                    toastMessage = nil
                }
            }
        }
    }
}
