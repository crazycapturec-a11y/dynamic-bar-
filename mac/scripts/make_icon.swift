// Turns Support/AppIcon.png into a macOS-style icon: crops the artwork's
// middle and clips it to the Big Sur rounded square on a 1024 canvas.
// Usage: swift make_icon.swift <in.png> <out.png>
import AppKit

let args = CommandLine.arguments
guard args.count == 3, let source = NSImage(contentsOfFile: args[1]),
      let cg = source.cgImage(forProposedRect: nil, context: nil, hints: nil) else {
    FileHandle.standardError.write("make_icon: cannot read input\n".data(using: .utf8)!)
    exit(1)
}
let side = min(cg.width, cg.height)
let cropSide = Int(Double(side) * 0.68)
let cropRect = CGRect(x: (cg.width - cropSide) / 2, y: (cg.height - cropSide) / 2, width: cropSide, height: cropSide)
guard let cropped = cg.cropping(to: cropRect) else { exit(1) }

let canvas = 1024
guard let ctx = CGContext(data: nil, width: canvas, height: canvas, bitsPerComponent: 8, bytesPerRow: 0,
                          space: CGColorSpaceCreateDeviceRGB(),
                          bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { exit(1) }
let inset: CGFloat = 100
let body = CGRect(x: inset, y: inset, width: CGFloat(canvas) - inset * 2, height: CGFloat(canvas) - inset * 2)
let radius = body.width * 0.225
ctx.addPath(CGPath(roundedRect: body, cornerWidth: radius, cornerHeight: radius, transform: nil))
ctx.clip()
ctx.interpolationQuality = .high
ctx.draw(cropped, in: body)
guard let out = ctx.makeImage() else { exit(1) }
let rep = NSBitmapImageRep(cgImage: out)
guard let png = rep.representation(using: .png, properties: [:]) else { exit(1) }
try png.write(to: URL(fileURLWithPath: args[2]))
