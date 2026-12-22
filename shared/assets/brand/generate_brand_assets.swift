import Foundation
import CoreGraphics
import ImageIO
import UniformTypeIdentifiers

struct RGB {
    let r: CGFloat
    let g: CGFloat
    let b: CGFloat
    init(_ hex: UInt32) {
        self.r = CGFloat((hex >> 16) & 0xFF) / 255.0
        self.g = CGFloat((hex >> 8) & 0xFF) / 255.0
        self.b = CGFloat(hex & 0xFF) / 255.0
    }
}

func renderIcon(size: Int, bg: RGB, fg: RGB, roundMask: Bool, outputPath: String) throws {
    let colorSpace = CGColorSpace(name: CGColorSpace.sRGB)!
    let bitmapInfo = CGImageAlphaInfo.noneSkipLast.rawValue
    guard let ctx = CGContext(
        data: nil,
        width: size,
        height: size,
        bitsPerComponent: 8,
        bytesPerRow: size * 4,
        space: colorSpace,
        bitmapInfo: bitmapInfo
    ) else {
        fatalError("Failed to create CGContext")
    }

    let s = CGFloat(size)
    // CoreGraphics origin is bottom-left; flip vertically so coordinates match 1024x1024 SVG
    ctx.translateBy(x: 0, y: s)
    ctx.scaleBy(x: 1, y: -1)

    if roundMask {
        ctx.setFillColor(red: 1, green: 1, blue: 1, alpha: 1)
        // For opaque PNG fallback on round icon, clip to circle over neutral or fill full bg
        ctx.addEllipse(in: CGRect(x: 0, y: 0, width: s, height: s))
        ctx.clip()
    }

    ctx.setFillColor(red: bg.r, green: bg.g, blue: bg.b, alpha: 1.0)
    ctx.fill(CGRect(x: 0, y: 0, width: s, height: s))

    let scale = s / 1024.0
    let strokeW = 44.0 * scale

    ctx.setStrokeColor(red: fg.r, green: fg.g, blue: fg.b, alpha: 1.0)
    ctx.setLineWidth(strokeW)
    ctx.setLineCap(.round)
    ctx.setLineJoin(.round)

    // Paper frame: x=304..720, y=216..808, rx=44
    let rect = CGRect(x: 304 * scale, y: 216 * scale, width: 416 * scale, height: 592 * scale)
    let corner = 44.0 * scale
    let path = CGPath(roundedRect: rect, cornerWidth: corner, cornerHeight: corner, transform: nil)
    ctx.addPath(path)
    ctx.strokePath()

    // Upper balance line
    ctx.move(to: CGPoint(x: 392 * scale, y: 452 * scale))
    ctx.addLine(to: CGPoint(x: 632 * scale, y: 452 * scale))
    ctx.strokePath()

    // Lower shorter balance line (留白)
    ctx.move(to: CGPoint(x: 392 * scale, y: 572 * scale))
    ctx.addLine(to: CGPoint(x: 544 * scale, y: 572 * scale))
    ctx.strokePath()

    guard let image = ctx.makeImage() else { fatalError("Failed to make CGImage") }
    let url = URL(fileURLWithPath: outputPath)
    try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
    guard let dest = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil) else {
        fatalError("Failed to create image destination at \(outputPath)")
    }
    CGImageDestinationAddImage(dest, image, nil)
    if !CGImageDestinationFinalize(dest) {
        fatalError("Failed to finalize PNG at \(outputPath)")
    }
}

let root = FileManager.default.currentDirectoryPath
let releaseBg = RGB(0x234735)
let releaseFg = RGB(0xF8F7F0)
let debugBg = RGB(0x171816)
let debugFg = RGB(0xD6BB87)

// Shared 1024x1024 masters
try renderIcon(size: 1024, bg: releaseBg, fg: releaseFg, roundMask: false, outputPath: "\(root)/shared/assets/brand/app-icon-release.png")
try renderIcon(size: 1024, bg: debugBg, fg: debugFg, roundMask: false, outputPath: "\(root)/shared/assets/brand/app-icon-debug.png")

// iOS AppIcon & AppIconDebug
try renderIcon(size: 1024, bg: releaseBg, fg: releaseFg, roundMask: false, outputPath: "\(root)/ios/Balance/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png")
try renderIcon(size: 1024, bg: debugBg, fg: debugFg, roundMask: false, outputPath: "\(root)/ios/Balance/Assets.xcassets/AppIconDebug.appiconset/AppIcon-1024.png")

// Android Legacy Mipmaps (mdpi..xxxhdpi)
let densities: [(String, Int)] = [
    ("mdpi", 48),
    ("hdpi", 72),
    ("xhdpi", 96),
    ("xxhdpi", 144),
    ("xxxhdpi", 192)
]

for (density, px) in densities {
    let mainDir = "\(root)/android/app/src/main/res/mipmap-\(density)"
    try renderIcon(size: px, bg: releaseBg, fg: releaseFg, roundMask: false, outputPath: "\(mainDir)/ic_launcher.png")
    try renderIcon(size: px, bg: releaseBg, fg: releaseFg, roundMask: true, outputPath: "\(mainDir)/ic_launcher_round.png")

    let debugDir = "\(root)/android/app/src/debug/res/mipmap-\(density)"
    try renderIcon(size: px, bg: debugBg, fg: debugFg, roundMask: false, outputPath: "\(debugDir)/ic_launcher.png")
    try renderIcon(size: px, bg: debugBg, fg: debugFg, roundMask: true, outputPath: "\(debugDir)/ic_launcher_round.png")
}

print("Generated brand assets successfully.")
