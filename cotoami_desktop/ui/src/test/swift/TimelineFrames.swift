import AppKit
import ScreenCaptureKit
import CoreMedia

// Capture only the dedicated test window. Persist 8x8 tile fingerprints,
// never image buffers. Use the display clock, not callback arrival time.
final class Frames: NSObject, SCStreamOutput, SCStreamDelegate {
    let output: FileHandle
    let width: Int
    let height: Int
    let msPerTick: Double
    let epoch: Double
    private var previousEpoch: Double?
    private(set) var uncertainty = 0.0
    var frames = 0
    var calibrated = 0

    init(_ file: FileHandle, _ w: Int, _ h: Int) {
        output = file
        width = w
        height = h
        var info = mach_timebase_info_data_t()
        mach_timebase_info(&info)
        msPerTick = Double(info.numer) / Double(info.denom) / 1e6
        epoch = Date().timeIntervalSince1970 * 1000 - Double(mach_absolute_time()) * msPerTick
    }
    func stream(_ stream: SCStream, didStopWithError error: Error) {
        print(error)
        exit(2)
    }
    func stream(_ stream: SCStream, didOutputSampleBuffer sample: CMSampleBuffer,
                of type: SCStreamOutputType) {
        guard let attachments = CMSampleBufferGetSampleAttachmentsArray(sample, createIfNecessary: false)
                as? [[SCStreamFrameInfo: Any]], let info = attachments.first,
              let status = info[.status] as? Int, status == SCFrameStatus.complete.rawValue,
              let time = info[.displayTime] as? UInt64, let image = sample.imageBuffer else { return }
        CVPixelBufferLockBaseAddress(image, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(image, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(image),
              CVPixelBufferGetWidth(image) == width, CVPixelBufferGetHeight(image) == height else { return }
        let pixels = base.assumingMemoryBound(to: UInt32.self)
        let stride = CVPixelBufferGetBytesPerRow(image) / 4
        let mark = pixels[16 * stride + 148]
        if mark & 255 > 195 && (mark >> 8) & 255 < 90 && (mark >> 16) & 255 > 195 {
            calibrated += 1
        }
        // Date.now() follows the wall clock, but displayTime is monotonic.
        // Bracket each conversion and reject abrupt clock steps offline.
        let before = Double(mach_absolute_time()) * msPerTick
        let wall = Date().timeIntervalSince1970 * 1000
        let after = Double(mach_absolute_time()) * msPerTick
        let offset = wall - (before + after) / 2
        uncertainty = max(uncertainty, after - before, abs(offset - (previousEpoch ?? epoch)))
        previousEpoch = offset
        var stamp = offset + Double(time) * msPerTick
        var hashes = [UInt32](repeating: 2166136261, count: (width/8)*(height/8))
        for y in 0..<(height/8 * 8) {
            for x in 0..<(width/8) {
                let k = (y/8)*(width/8)+x
                for i in 0..<8 {
                    hashes[k] = (hashes[k] ^ pixels[y*stride+x*8+i]) &* 16777619
                }
            }
        }
        output.write(Data(bytes: &stamp, count: 8))
        hashes.withUnsafeBytes { output.write(Data($0)) }
        frames += 1
    }
}

@main
struct Capture {
    static func main() async throws {
        _ = NSApplication.shared
        let args = CommandLine.arguments
        guard args.count == 4, let pid = Int32(args[1]), let id = Int(args[2]),
              let app = NSRunningApplication(processIdentifier: pid),
              app.bundleIdentifier == "app.cotoami.webviewchecks",
              app.bundleURL?.lastPathComponent == "Readiness Checks \(id).app",
              CGPreflightScreenCaptureAccess() else { exit(1) }
        let path = args[3]
        let available = try await SCShareableContent.excludingDesktopWindows(true, onScreenWindowsOnly: true)
        guard let window = available.windows.first(where: {
            $0.owningApplication?.processID == pid && $0.windowLayer == 0 && $0.frame.width > 500
        }) else { exit(3) }
        let filter = SCContentFilter(desktopIndependentWindow: window)
        let config = SCStreamConfiguration()
        config.width = Int(window.frame.width)
        config.height = Int(window.frame.height)
        config.showsCursor = false
        config.ignoreShadowsSingleWindow = true
        config.pixelFormat = kCVPixelFormatType_32BGRA
        config.minimumFrameInterval = CMTime(value: 1, timescale: 120)
        config.queueDepth = 6
        let file = try FileHandle(forWritingTo: URL(fileURLWithPath: path))
        let sink = Frames(file, config.width, config.height)
        let stream = SCStream(filter: filter, configuration: config, delegate: sink)
        let queue = DispatchQueue(label: "timeline.frames")
        try stream.addStreamOutput(sink, type: .screen, sampleHandlerQueue: queue)
        try await stream.startCapture()
        for _ in 0..<1020 {
            try await Task.sleep(for: .milliseconds(500))
            if FileManager.default.fileExists(atPath: path + ".stop") { break }
        }
        try await stream.stopCapture()
        queue.sync {}
        try file.close()
        print(config.width, config.height, sink.frames, sink.calibrated, sink.uncertainty,
              Date().timeIntervalSince1970 * 1000 - Double(mach_absolute_time()) * sink.msPerTick - sink.epoch)
    }
}
