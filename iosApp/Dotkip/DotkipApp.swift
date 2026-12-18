import SwiftUI
import AVFoundation
import DotkipKit
import PhotosUI
import Vision
import UniformTypeIdentifiers

@main
struct DotkipApp: App {
    init() {
        // A terminated process never receives the share or save sheet's completion.
        // Run once before any window can start a new export.
        Host.removeInterruptedExports(in: FileManager.default.temporaryDirectory)
    }

    var body: some Scene {
        WindowGroup { Root().ignoresSafeArea() }
    }
}

private struct Root: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let host = Host()
        let controller = IosKt.rootController(host: host)
        host.root = controller
        return controller
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

final class Host: NSObject, NativeHost, PHPickerViewControllerDelegate, UIDocumentPickerDelegate {
    weak var root: UIViewController?
    private var selection: ScanReceiver?
    private var export: (URL, FileReceiver)?

    func cameraAuthorized() -> Bool { AVCaptureDevice.authorizationStatus(for: .video) == .authorized }
    func camera(receiver: ScanReceiver) -> UIViewController { CameraController(receiver) }
    func setTorch(camera: UIViewController, enabled: Bool) {
        (camera as? CameraController)?.toggle(enabled)
    }
    func stop(camera: UIViewController) { (camera as? CameraController)?.stop() }

    func doCopy(value: String) {
        UIPasteboard.general.setItems([[UTType.utf8PlainText.identifier: value]], options: [.localOnly: true])
    }

    func settings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
    }

    func open(value: String, receiver: FileReceiver) {
        guard let url = URL(string: value), ["http", "https"].contains(url.scheme?.lowercased()),
              url.user == nil, url.password == nil, url.host != nil else { receiver.failed(); return }
        UIApplication.shared.open(url) { if !$0 { receiver.failed() } }
    }

    func pick(receiver: ScanReceiver) {
        guard let controller = root else { receiver.imageError(); return }
        let menu = UIAlertController(title: nil, message: nil, preferredStyle: .actionSheet)
        menu.addAction(UIAlertAction(title: String(localized: "Photo Library"), style: .default) { [weak self] _ in
            self?.pickPhoto(receiver)
        })
        menu.addAction(UIAlertAction(title: String(localized: "Browse Files"), style: .default) { [weak self] _ in
            self?.pickFile(receiver)
        })
        menu.addAction(UIAlertAction(title: String(localized: "Cancel"), style: .cancel) { _ in
            receiver.cancelled()
        })
        anchor(menu, to: controller)
        controller.present(menu, animated: true)
    }

    private func pickFile(_ receiver: ScanReceiver) {
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.image], asCopy: true)
        picker.allowsMultipleSelection = false
        selection = receiver
        picker.delegate = self
        root?.present(picker, animated: true)
    }

    private func pickPhoto(_ receiver: ScanReceiver) {
        var config = PHPickerConfiguration()
        config.filter = .images
        config.selectionLimit = 1
        let picker = PHPickerViewController(configuration: config)
        selection = receiver
        picker.delegate = self
        root?.present(picker, animated: true)
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let receiver = selection else { return }
        selection = nil
        guard let item = results.first?.itemProvider else { receiver.cancelled(); return }
        item.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { url, _ in
            // The temporary URL is valid only inside this completion handler.
            let values = url.flatMap { try? ImageReader.read($0) }
            DispatchQueue.main.async {
                if let values { receiver.detected(values: values) } else { receiver.imageError() }
            }
        }
    }

    private static let exportName = "Dotkip.png"

    static func removeInterruptedExports(in temporaryDirectory: URL) {
        let manager = FileManager.default
        let keys: Set<URLResourceKey> = [.isDirectoryKey, .isSymbolicLinkKey]
        guard let entries = try? manager.contentsOfDirectory(
            at: temporaryDirectory, includingPropertiesForKeys: Array(keys)
        ) else { return }
        for folder in entries where UUID(uuidString: folder.lastPathComponent) != nil {
            // Only our single-file export folders qualify. Leave other temporary data alone.
            guard let info = try? folder.resourceValues(forKeys: keys),
                  info.isDirectory == true, info.isSymbolicLink == false,
                  let files = try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.isRegularFileKey]),
                  files.count == 1, let file = files.first, file.lastPathComponent == exportName,
                  (try? file.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true
            else { continue }
            try? manager.removeItem(at: folder)
        }
    }

    func send(data: Data, save: Bool, receiver: FileReceiver) {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let file = directory.appendingPathComponent(Self.exportName)
        do {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: file, options: [.atomic, .completeFileProtection])
            if save {
                let picker = UIDocumentPickerViewController(forExporting: [file], asCopy: true)
                picker.delegate = self
                export = (directory, receiver)
                root?.present(picker, animated: true)
            } else {
                share(file, receiver) { try? FileManager.default.removeItem(at: directory) }
            }
        } catch {
            try? FileManager.default.removeItem(at: directory)
            receiver.failed()
        }
    }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        if let receiver = selection {
            selection = nil
            guard let url = urls.first else { receiver.cancelled(); return }
            // asCopy gives us our own temporary file, leaving the user's original intact.
            DispatchQueue.global(qos: .userInitiated).async {
                defer { try? FileManager.default.removeItem(at: url) }
                let values = try? ImageReader.read(url)
                DispatchQueue.main.async {
                    if let values { receiver.detected(values: values) } else { receiver.imageError() }
                }
            }
            return
        }
        if !urls.isEmpty { export?.1.saved() }
        cleanup()
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        let receiver = selection
        selection = nil
        receiver?.cancelled()
        cleanup()
    }

    private func cleanup() {
        if let (directory, _) = export { try? FileManager.default.removeItem(at: directory) }
        export = nil
    }

    func shareText(value: String, receiver: FileReceiver) { share(value, receiver) {} }

    private func anchor(_ sheet: UIViewController, to controller: UIViewController) {
        sheet.popoverPresentationController?.sourceView = controller.view
        sheet.popoverPresentationController?.sourceRect = CGRect(
            x: controller.view.bounds.midX, y: controller.view.bounds.midY, width: 1, height: 1)
    }

    private func share(_ item: Any, _ receiver: FileReceiver, finish: @escaping () -> Void) {
        guard let controller = root else { finish(); receiver.failed(); return }
        let sheet = UIActivityViewController(activityItems: [item], applicationActivities: nil)
        anchor(sheet, to: controller)
        sheet.completionWithItemsHandler = { _, _, _, error in
            finish()
            if error != nil { receiver.failed() }
        }
        controller.present(sheet, animated: true)
    }
}

enum ImageReader {
    static func read(_ url: URL) throws -> [String] {
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true,
                                       kCGImageSourceCreateThumbnailWithTransform: true,
                                       kCGImageSourceThumbnailMaxPixelSize: 3072]
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
        else { throw CocoaError(.fileReadCorruptFile) }
        let request = VNDetectBarcodesRequest()
        request.symbologies = [.qr]
        do {
            try VNImageRequestHandler(cgImage: image).perform([request])
        } catch {
            // Vision can lack an inference context, particularly on the simulator.
            guard let detector = CIDetector(ofType: CIDetectorTypeQRCode, context: nil,
                                            options: [CIDetectorAccuracy: CIDetectorAccuracyHigh])
            else { throw error }
            return detector.features(in: CIImage(cgImage: image))
                .compactMap { $0 as? CIQRCodeFeature }.map { $0.messageString ?? "" }
        }
        return (request.results ?? []).map { $0.payloadStringValue ?? "" }
    }
}
