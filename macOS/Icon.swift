import AppKit

let source = NSImage(contentsOfFile: "build/icon.svg")!
for size in [16, 32, 128, 256, 512] {
    for scale in [1, 2] {
        let width = size * scale
        let rep = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: width, pixelsHigh: width, bitsPerSample: 8,
                                   samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB,
                                   bytesPerRow: 0, bitsPerPixel: 0)!
        NSGraphicsContext.saveGraphicsState()
        NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
        source.draw(in: NSRect(x: 0, y: 0, width: width, height: width))
        NSGraphicsContext.restoreGraphicsState()
        let path = "build/AppIcon.iconset/icon_\(size)x\(size)\(scale == 2 ? "@2x" : "").png"
        try rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: path))
    }
}

// Encode PNG representations directly so packaging also works without a GUI session.
func chunk(_ key: String, _ data: Data) -> Data {
    var length = UInt32(data.count + 8).bigEndian
    return Data(key.utf8) + withUnsafeBytes(of: &length) { Data($0) } + data
}
var entries = Data()
for (key, size, suffix) in [("icp4",16,""), ("icp5",32,""), ("ic07",128,""), ("ic08",256,""), ("ic09",512,""),
                            ("ic11",16,"@2x"), ("ic12",32,"@2x"), ("ic13",128,"@2x"), ("ic14",256,"@2x"), ("ic10",512,"@2x")] {
    let url = URL(fileURLWithPath: "build/AppIcon.iconset/icon_\(size)x\(size)\(suffix).png")
    entries += chunk(key, try Data(contentsOf: url))
}
let destination = URL(fileURLWithPath: CommandLine.arguments[1])
try chunk("icns", entries).write(to: destination, options: .atomic)
precondition(NSImage(contentsOf: destination) != nil)
