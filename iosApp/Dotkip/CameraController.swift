import AVFoundation
import UIKit
import DotkipKit

final class CameraController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    private let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "app.dotkip.camera", qos: .userInitiated)
    private lazy var preview = AVCaptureVideoPreviewLayer(session: session)
    private let receiver: ScanReceiver
    private var stopped = false
    private var configured = false
    private var desiredTorch = false
    private var camera: AVCaptureDevice?

    init(_ receiver: ScanReceiver) {
        self.receiver = receiver
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { nil }

    override func viewDidLoad() {
        super.viewDidLoad()
        preview.videoGravity = .resizeAspectFill
        view.layer.addSublayer(preview)
        let center = NotificationCenter.default
        center.addObserver(self, selector: #selector(pause), name: UIApplication.willResignActiveNotification, object: nil)
        center.addObserver(self, selector: #selector(resume), name: UIApplication.didBecomeActiveNotification, object: nil)
        center.addObserver(self, selector: #selector(interrupted), name: AVCaptureSession.runtimeErrorNotification, object: session)
        center.addObserver(self, selector: #selector(interrupted), name: AVCaptureSession.wasInterruptedNotification, object: session)
        DispatchQueue.main.async { [weak self] in self?.resume() }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        preview.frame = view.bounds
        guard let orientation = view.window?.windowScene?.interfaceOrientation,
              let connection = preview.connection else { return }
        let angle: CGFloat
        switch orientation {
        case .landscapeLeft: angle = 180
        case .landscapeRight: angle = 0
        case .portraitUpsideDown: angle = 270
        default: angle = 90
        }
        if connection.isVideoRotationAngleSupported(angle) { connection.videoRotationAngle = angle }
    }

    @objc private func interrupted() {
        DispatchQueue.main.async { [weak self] in
            guard let self, !self.stopped, UIApplication.shared.applicationState == .active else { return }
            self.stop()
            self.receiver.unavailable(denied: false)
        }
    }

    @objc private func resume() {
        guard !stopped, UIApplication.shared.applicationState == .active else { return }
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .denied, .restricted:
            stop()
            receiver.unavailable(denied: true)
            return
        case .notDetermined:
            guard AVCaptureDevice.default(for: .video) != nil else { interrupted(); return }
            AVCaptureDevice.requestAccess(for: .video) { [weak self] _ in
                DispatchQueue.main.async { self?.resume() }
            }
            return
        case .authorized: break
        @unknown default: interrupted(); return
        }
        queue.async { [self] in
            if !configured {
                guard configure() else { interrupted(); return }
                configured = true
            }
            if !session.isRunning { session.startRunning() }
            guard session.isRunning else { interrupted(); return }
            let hasTorch = camera?.isTorchAvailable == true && camera?.isTorchModeSupported(.on) == true
            DispatchQueue.main.async {
                if !self.stopped { self.receiver.torchAvailable(enabled: hasTorch); self.view.setNeedsLayout() }
            }
        }
    }

    private func configure() -> Bool {
        session.beginConfiguration()
        defer { session.commitConfiguration() }
        guard let device = AVCaptureDevice.default(for: .video),
              let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) else { return false }
        session.addInput(input)
        camera = device
        let output = AVCaptureMetadataOutput()
        guard session.canAddOutput(output) else { return false }
        session.addOutput(output)
        guard output.availableMetadataObjectTypes.contains(.qr) else { return false }
        output.setMetadataObjectsDelegate(self, queue: .main)
        output.metadataObjectTypes = [.qr]
        return true
    }

    func toggle(_ enabled: Bool) {
        queue.async { [self] in
            guard enabled != desiredTorch, session.isRunning else { return }
            desiredTorch = enabled
            applyTorch()
        }
    }

    private func applyTorch() {
        guard let device = camera, device.hasTorch, session.isRunning else { return }
        let mode: AVCaptureDevice.TorchMode = desiredTorch ? .on : .off
        do {
            try device.lockForConfiguration()
            defer { device.unlockForConfiguration() }
            if device.isTorchAvailable && device.isTorchModeSupported(mode) {
                device.torchMode = mode
                return
            }
        } catch { /* A configuration lock can fail during an interruption. */ }
        desiredTorch = false
        DispatchQueue.main.async { [weak self] in
            guard let self, !self.stopped else { return }
            self.receiver.torchAvailable(enabled: false)
        }
    }

    @objc private func pause() {
        queue.async { [self] in
            if desiredTorch {
                desiredTorch = false
                applyTorch()
            }
            if session.isRunning { session.stopRunning() }
        }
    }

    func stop() {
        guard !stopped else { return }
        stopped = true
        NotificationCenter.default.removeObserver(self)
        pause()
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject],
                        from connection: AVCaptureConnection) {
        guard !stopped, !objects.isEmpty, UIApplication.shared.applicationState == .active else { return }
        let values = objects.map { ($0 as? AVMetadataMachineReadableCodeObject)?.stringValue ?? "" }
        stop()
        receiver.detected(values: values)
    }
}
