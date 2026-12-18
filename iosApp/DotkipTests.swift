import XCTest
import CoreImage.CIFilterBuiltins
import UIKit
@testable import Dotkip

final class DotkipTests: XCTestCase {
    func testInterruptedExportCleanupIsScoped() throws {
        let manager = FileManager.default
        let root = manager.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try manager.createDirectory(at: root, withIntermediateDirectories: true)
        defer { try? manager.removeItem(at: root) }
        func fixture(_ name: String) throws -> URL {
            let folder = root.appendingPathComponent(name)
            try manager.createDirectory(at: folder, withIntermediateDirectories: false)
            try Data([1]).write(to: folder.appendingPathComponent("Dotkip.png"))
            return folder
        }
        let interrupted = try fixture(UUID().uuidString)
        let other = try fixture("Other")
        let mixed = try fixture(UUID().uuidString)
        try Data([2]).write(to: mixed.appendingPathComponent("other.png"))
        let alias = root.appendingPathComponent(UUID().uuidString)
        try manager.createSymbolicLink(at: alias, withDestinationURL: other)

        Host.removeInterruptedExports(in: root)
        XCTAssertFalse(manager.fileExists(atPath: interrupted.path))
        for folder in [other, mixed, alias] {
            XCTAssertEqual(try Data(contentsOf: folder.appendingPathComponent("Dotkip.png")), Data([1]))
        }
    }

    func testRepeatedImportsRecoverAfterUnreadableFiles() throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".png")
        defer { try? FileManager.default.removeItem(at: file) }
        let context = CIContext()
        let filter = CIFilter.qrCodeGenerator()
        for i in 0..<24 {
            try autoreleasepool {
                if i.isMultiple(of: 6) {
                    try Data([0, 1, 2]).write(to: file)
                    XCTAssertThrowsError(try ImageReader.read(file))
                }
                let payload = "Cycle " + String(i)
                filter.message = Data(payload.utf8)
                let scaled = try XCTUnwrap(filter.outputImage).transformed(by: CGAffineTransform(scaleX: 12, y: 12))
                let code = try XCTUnwrap(context.createCGImage(scaled, from: scaled.extent))
                let png = try XCTUnwrap(UIImage(cgImage: code).pngData())
                try png.write(to: file)
                XCTAssertEqual(try ImageReader.read(file), [payload])
            }
        }
    }

    func testImageReader() throws {
        let payload = "https://example.org/scan?p=42"
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(payload.utf8)
        let code = try XCTUnwrap(filter.outputImage)
        let image = UIImage(cgImage: try XCTUnwrap(CIContext().createCGImage(code, from: code.extent)))
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("test-qr.png")
        defer { try? FileManager.default.removeItem(at: file) }
        for position in [0, 1, 2] {
            let png = UIGraphicsImageRenderer(size: CGSize(width: 480, height: 480)).pngData { c in
                UIColor.white.setFill()
                c.fill(CGRect(x: 0, y: 0, width: 480, height: 480))
                if position == 2 { return }
                c.cgContext.translateBy(x: 240, y: 240)
                c.cgContext.rotate(by: CGFloat(position) * .pi / 2)
                c.cgContext.interpolationQuality = .none
                image.draw(in: CGRect(x: -190, y: -190, width: 380, height: 380))
            }
            try png.write(to: file)
            XCTAssertEqual(try ImageReader.read(file), position == 2 ? [] : [payload])
        }
    }
}
