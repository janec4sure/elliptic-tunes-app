import UIKit
import Metal
import QuartzCore
import Shared

// Render the track in extended linear sRGB so sounding notes can use EDR headroom.
private struct TrackVertex {
    var position: SIMD4<Float>
    var color: SIMD4<Float>
}

private final class TrackRenderer {
    let device: MTLDevice
    let queue: MTLCommandQueue
    let pipeline: MTLRenderPipelineState

    init?() {
        guard let device = MTLCreateSystemDefaultDevice(), let queue = device.makeCommandQueue() else { return nil }
        let shader = """
        #include <metal_stdlib>
        using namespace metal;
        struct Vertex { float4 position; float4 color; };
        struct Output { float4 position [[position]]; float4 color; };
        vertex Output trackVertex(const device Vertex *vertices [[buffer(0)]], uint id [[vertex_id]]) {
            Output out;
            out.position = vertices[id].position;
            out.color = vertices[id].color;
            return out;
        }
        fragment float4 trackFragment(Output in [[stage_in]]) { return in.color; }
        """
        do {
            let library = try device.makeLibrary(source: shader, options: nil)
            let descriptor = MTLRenderPipelineDescriptor()
            descriptor.vertexFunction = library.makeFunction(name: "trackVertex")
            descriptor.fragmentFunction = library.makeFunction(name: "trackFragment")
            descriptor.colorAttachments[0].pixelFormat = .rgba16Float
            self.pipeline = try device.makeRenderPipelineState(descriptor: descriptor)
            self.device = device
            self.queue = queue
        } catch {
            return nil
        }
    }
}

private final class MetalTrackView: UIView {
    override class var layerClass: AnyClass { CAMetalLayer.self }
    private var metal: CAMetalLayer { layer as! CAMetalLayer }
    private let renderer: TrackRenderer
    private var notes: [HighlightNote] = []

    init(renderer: TrackRenderer) {
        self.renderer = renderer
        super.init(frame: .zero)
        isOpaque = true
        isUserInteractionEnabled = false
        accessibilityElementsHidden = true
        metal.device = renderer.device
        metal.pixelFormat = .rgba16Float
        metal.colorspace = CGColorSpace(name: CGColorSpace.extendedLinearSRGB)
        metal.wantsExtendedDynamicRangeContent = true
        metal.framebufferOnly = true
        NotificationCenter.default.addObserver(self, selector: #selector(screenBrightnessChanged),
            name: UIScreen.brightnessDidChangeNotification, object: nil)
    }
    deinit { NotificationCenter.default.removeObserver(self) }
    @objc private func screenBrightnessChanged() { render() }
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func setNotes(_ notes: [HighlightNote]) {
        guard !self.notes.elementsEqual(notes, by: { $0.isEqual($1) }) else { return }
        self.notes = notes
        render()
    }
    override func didMoveToWindow() {
        super.didMoveToWindow()
        render()
    }
    override func layoutSubviews() {
        super.layoutSubviews()
        render()
    }
    private func render() {
        guard let screen = window?.screen, bounds.width > 0, bounds.height > 0, !notes.isEmpty else { return }
        let scale = screen.scale
        metal.drawableSize = CGSize(width: bounds.width * scale, height: bounds.height * scale)
        let gain = HighlightBrightness.shared.gainFor(headroom: Float(screen.currentEDRHeadroom))
        func linear(_ value: UInt32) -> Float {
            let v = Float(value) / 255
            return v <= 0.04045 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4)
        }
        var vertices: [TrackVertex] = []
        vertices.reserveCapacity(notes.count * 6)
        for note in notes {
            let useSdrGlow = note.glow && gain <= 1.01
            let rgb = UInt32(bitPattern: useSdrGlow ? note.sdrRgb : note.rgb)
            let boost: Float = note.glow && !useSdrGlow ? gain : 1
            let color = SIMD4<Float>(linear((rgb >> 16) & 255) * boost,
                linear((rgb >> 8) & 255) * boost, linear(rgb & 255) * boost, 1)
            func vertex(_ x: Float, _ y: Float) -> TrackVertex {
                TrackVertex(position: SIMD4<Float>(x * 2 - 1, 1 - y * 2, 0, 1), color: color)
            }
            let a = vertex(note.left, note.top), b = vertex(note.right, note.top)
            let c = vertex(note.left, note.bottom), d = vertex(note.right, note.bottom)
            vertices.append(contentsOf: [a, c, b, b, c, d])
        }
        guard let buffer = vertices.withUnsafeBufferPointer({ ptr -> MTLBuffer? in
            guard let base = ptr.baseAddress else { return nil }
            return renderer.device.makeBuffer(bytes: base, length: ptr.count * MemoryLayout<TrackVertex>.stride, options: .storageModeShared)
        }), let drawable = metal.nextDrawable(), let command = renderer.queue.makeCommandBuffer() else { return }
        let pass = MTLRenderPassDescriptor()
        pass.colorAttachments[0].texture = drawable.texture
        pass.colorAttachments[0].loadAction = .clear
        pass.colorAttachments[0].storeAction = .store
        pass.colorAttachments[0].clearColor = MTLClearColorMake(0, 0, 0, 1)
        guard let encoder = command.makeRenderCommandEncoder(descriptor: pass) else { return }
        encoder.setRenderPipelineState(renderer.pipeline)
        encoder.setVertexBuffer(buffer, offset: 0, index: 0)
        encoder.drawPrimitives(type: .triangle, vertexStart: 0, vertexCount: vertices.count)
        encoder.endEncoding()
        command.present(drawable)
        command.commit()
    }
}

final class MetalHdrDriver: NSObject, HdrOverlayDriver {
    private lazy var renderer = TrackRenderer()
    func available() -> Bool {
        UIScreen.main.potentialEDRHeadroom > 1.01 && renderer != nil
    }
    func createView() -> UIView {
        guard let renderer = renderer else { return UIView() }
        return MetalTrackView(renderer: renderer)
    }
    func update(view: UIView, notes: [HighlightNote]) {
        (view as? MetalTrackView)?.setNotes(notes)
    }
}
