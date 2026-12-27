import AVFoundation
import CoreVideo
import Foundation
import UIKit

enum TimelapseEncoderError: LocalizedError {
    case notEnoughFrames
    case writerFailed(String)

    var errorDescription: String? {
        switch self {
        case .notEnoughFrames: return "Servono almeno 2 fotogrammi validi per creare il timelapse"
        case .writerFailed(let reason): return "Errore creazione video: \(reason)"
        }
    }
}

enum TimelapseEncoder {
    /// Crea un MP4 dalle immagini scattate, come VideoTimelapseEncoder su Android.
    static func encode(
        frameFiles: [URL],
        outputFile: URL,
        fps: Int,
        onProgress: @escaping @Sendable (Int) -> Void
    ) async throws {
        let validFrames = frameFiles.filter { UIImage(contentsOfFile: $0.path) != nil }
        guard validFrames.count >= 2 else { throw TimelapseEncoderError.notEnoughFrames }

        let firstSize = UIImage(contentsOfFile: validFrames[0].path)?.size ?? CGSize(width: 1280, height: 720)
        let (width, height) = videoSize(source: firstSize)
        let safeFps = max(1, min(fps, 60))

        if FileManager.default.fileExists(atPath: outputFile.path) {
            try? FileManager.default.removeItem(at: outputFile)
        }
        let writer = try AVAssetWriter(outputURL: outputFile, fileType: .mp4)
        let settings: [String: Any] = [
            AVVideoCodecKey: AVVideoCodecType.h264,
            AVVideoWidthKey: width,
            AVVideoHeightKey: height,
            AVVideoCompressionPropertiesKey: [
                AVVideoAverageBitRateKey: 3_000_000,
                AVVideoMaxKeyFrameIntervalKey: safeFps,
            ],
        ]
        let input = AVAssetWriterInput(mediaType: .video, outputSettings: settings)
        input.expectsMediaDataInRealTime = false
        let attributes: [String: Any] = [
            kCVPixelBufferPixelFormatTypeKey as String: Int(kCVPixelFormatType_32ARGB),
            kCVPixelBufferWidthKey as String: width,
            kCVPixelBufferHeightKey as String: height,
        ]
        let adaptor = AVAssetWriterInputPixelBufferAdaptor(
            assetWriterInput: input,
            sourcePixelBufferAttributes: attributes
        )
        guard writer.canAdd(input) else {
            throw TimelapseEncoderError.writerFailed("input non valido")
        }
        writer.add(input)
        guard writer.startWriting() else {
            throw TimelapseEncoderError.writerFailed(writer.error?.localizedDescription ?? "avvio scrittura")
        }
        writer.startSession(atSourceTime: .zero)

        let colorSpace = CGColorSpaceCreateDeviceRGB()
        for (index, file) in validFrames.enumerated() {
            while !input.isReadyForMoreMediaData {
                try Task.checkCancellation()
                try await Task.sleep(nanoseconds: 10_000_000)
            }
            try Task.checkCancellation()
            guard let pool = adaptor.pixelBufferPool else {
                throw TimelapseEncoderError.writerFailed("pixel buffer pool assente")
            }
            var bufferOut: CVPixelBuffer?
            CVPixelBufferPoolCreatePixelBuffer(nil, pool, &bufferOut)
            guard let buffer = bufferOut else {
                throw TimelapseEncoderError.writerFailed("pixel buffer non creato")
            }

            CVPixelBufferLockBaseAddress(buffer, [])
            if let base = CVPixelBufferGetBaseAddress(buffer),
               let ctx = CGContext(
                data: base,
                width: width,
                height: height,
                bitsPerComponent: 8,
                bytesPerRow: CVPixelBufferGetBytesPerRow(buffer),
                space: colorSpace,
                bitmapInfo: CGImageAlphaInfo.noneSkipFirst.rawValue
               ) {
                ctx.setFillColor(UIColor.black.cgColor)
                ctx.fill(CGRect(x: 0, y: 0, width: width, height: height))
                if let image = UIImage(contentsOfFile: file.path),
                   let cg = image.cgImage {
                    let scale = min(CGFloat(width) / CGFloat(cg.width), CGFloat(height) / CGFloat(cg.height))
                    let drawW = CGFloat(cg.width) * scale
                    let drawH = CGFloat(cg.height) * scale
                    let rect = CGRect(x: (CGFloat(width) - drawW) / 2, y: (CGFloat(height) - drawH) / 2, width: drawW, height: drawH)
                    ctx.interpolationQuality = .high
                    ctx.draw(cg, in: rect)
                }
            }
            CVPixelBufferUnlockBaseAddress(buffer, [])

            let time = CMTime(value: CMTimeValue(index), timescale: CMTimeScale(safeFps))
            if !adaptor.append(buffer, withPresentationTime: time) {
                throw TimelapseEncoderError.writerFailed(writer.error?.localizedDescription ?? "scrittura fotogramma")
            }
            let percent = min(99, Int((Double(index + 1) * 100.0 / Double(validFrames.count)).rounded()))
            onProgress(percent)
        }

        input.markAsFinished()
        await writer.finishWriting()
        if writer.status != .completed {
            throw TimelapseEncoderError.writerFailed(writer.error?.localizedDescription ?? "scrittura non completata")
        }
        onProgress(100)
    }

    private static func videoSize(source: CGSize) -> (Int, Int) {
        let maxW: CGFloat = 1280
        let maxH: CGFloat = 720
        let scale = min(1, min(maxW / max(1, source.width), maxH / max(1, source.height)))
        let rawW = max(320, Int((source.width * scale).rounded()))
        let rawH = max(240, Int((source.height * scale).rounded()))
        let alignedW = max(320, (rawW / 16) * 16)
        let alignedH = max(240, (rawH / 16) * 16)
        return (alignedW, alignedH)
    }
}
