import AppKit
import Foundation

let artwork = try JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[1]))) as! [String: Any]
let shapes = artwork["shapes"] as! [Any]
let size = 1024
let context = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: size*4,
    space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
func color(_ hex: String) -> CGColor {
    let n = UInt32(hex.dropFirst(), radix: 16)!
    return CGColor(red: CGFloat((n >> 16)&255)/255, green: CGFloat((n >> 8)&255)/255, blue: CGFloat(n&255)/255, alpha: 1)
}
context.setFillColor(color(artwork["background"] as! String))
context.fill(CGRect(x: 0,y: 0,width: size,height: size))
context.translateBy(x: 0,y: CGFloat(size))
context.scaleBy(x: CGFloat(size)/108,y: -CGFloat(size)/108)
context.setLineCap(.round)
context.setLineJoin(.round)
for raw in shapes {
    let shape = raw as! [Any]
    let points = shape[0] as! [[Double]]
    context.beginPath()
    context.move(to: CGPoint(x: points[0][0],y: points[0][1]))
    for p in points.dropFirst() { context.addLine(to: CGPoint(x: p[0],y: p[1])) }
    context.setStrokeColor(color(shape[1] as! String))
    context.setLineWidth(shape[2] as! Double)
    context.strokePath()
}
let image = context.makeImage()!
let png = NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:])!
try png.write(to: URL(fileURLWithPath: CommandLine.arguments[2]))
