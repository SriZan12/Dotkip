// Run from the repository root with Swift on macOS. Draw the launcher mark at Play sizes.
import AppKit
import ImageIO

let directory = URL(fileURLWithPath: "build/deployment/store/google-play", isDirectory: true)
try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
let teal = NSColor(srgbRed: 0, green: 110/255, blue: 96/255, alpha: 1)
let mint = NSColor(srgbRed: 150/255, green: 243/255, blue: 196/255, alpha: 1)
let ink = NSColor(srgbRed: 14/255, green: 36/255, blue: 33/255, alpha: 1)
func export(_ name: String, _ width: Int, _ height: Int, alpha: Bool, draw: (CGContext) -> Void) {
    let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
                            space: CGColorSpace(name: CGColorSpace.sRGB)!,
                            bitmapInfo: (alpha ? CGImageAlphaInfo.premultipliedLast : .noneSkipLast).rawValue)!
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(cgContext: context, flipped: false)
    draw(context)
    NSGraphicsContext.restoreGraphicsState()
    let url = directory.appendingPathComponent(name + ".png")
    let writer = CGImageDestinationCreateWithURL(url as CFURL, "public.png" as CFString, 1, nil)!
    CGImageDestinationAddImage(writer, context.makeImage()!, nil)
    precondition(CGImageDestinationFinalize(writer))
}
func mark(_ context: CGContext, x: CGFloat, y: CGFloat, size: CGFloat, radius: CGFloat) {
    context.saveGState()
    context.translateBy(x: x, y: y)
    context.scaleBy(x: size / 40, y: size / 40)
    context.setFillColor(teal.cgColor)
    context.addPath(CGPath(roundedRect: CGRect(x: 0, y: 0, width: 40, height: 40),
                           cornerWidth: radius, cornerHeight: radius, transform: nil))
    context.fillPath()
    context.setFillColor(CGColor.white)
    for (left, bottom) in [(8,22), (22,22), (8,8)] {
        context.addPath(CGPath(roundedRect: CGRect(x: left, y: bottom, width: 10, height: 10),
                               cornerWidth: 3, cornerHeight: 3, transform: nil))
        context.fillPath()
    }
    context.setFillColor(mint.cgColor)
    context.fillEllipse(in: CGRect(x: 22, y: 8, width: 10, height: 10))
    context.restoreGState()
}
export("icon", 512, 512, alpha: true) { mark($0, x: 0, y: 0, size: 512, radius: 0) }
export("feature", 1024, 500, alpha: false) { context in
    context.setFillColor(NSColor(srgbRed: 0.936, green: 0.979, blue: 0.96, alpha: 1).cgColor)
    context.fill(CGRect(x: 0, y: 0, width: 1024, height: 500))
    mark(context, x: 114, y: 133, size: 234, radius: 9)
    func line(_ text: String, _ size: CGFloat, _ weight: NSFont.Weight, _ color: NSColor, _ y: CGFloat) {
        let style: [NSAttributedString.Key: Any] = [.font: NSFont.systemFont(ofSize: size, weight: weight),
                                                    .foregroundColor: color, .kern: -size * 0.025]
        (text as NSString).draw(at: NSPoint(x: 407, y: y), withAttributes: style)
    }
    line("Dotkip", 104, .bold, ink, 221)
    line("Create and scan QR codes offline.", 32, .medium, teal, 171)
}
