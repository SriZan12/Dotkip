import AVFoundation
import XCTest

final class DotkipUITests: XCTestCase {
    func testLandscapeKeepsPreviewBesideDraft() throws {
        let device = XCUIDevice.shared
        let app = XCUIApplication()
        defer { device.orientation = .portrait }
        device.orientation = .portrait
        app.launch()
        let input = app.textViews.firstMatch
        XCTAssertTrue(input.waitForExistence(timeout: 12))
        input.tap()
        input.typeText("Rotate me")
        app.staticTexts["Your text"].firstMatch.tap()
        let preview = app.descendants(matching: .any)["QR code preview"].firstMatch
        XCTAssertTrue(preview.waitForExistence(timeout: 5))
        device.orientation = .landscapeLeft
        let horizontal = NSPredicate { _, _ in app.frame.width > app.frame.height }
        let turn = XCTNSPredicateExpectation(predicate: horizontal, object: app)
        let rotated = XCTWaiter.wait(for: [turn], timeout: 5)
        try XCTSkipIf(rotated != .completed, "This simulator did not rotate its display")
        XCTAssertEqual(input.value as? String, "Rotate me")
        XCTAssertTrue(preview.exists)
        XCTAssertGreaterThanOrEqual(preview.frame.minX, input.frame.maxX)
        XCTAssertEqual(preview.frame.width, preview.frame.height, accuracy: 1)
        for name in ["Save PNG", "Share"] {
            XCTAssertTrue(app.buttons[name].isHittable)
            XCTAssertTrue(app.buttons[name].isEnabled)
        }
    }

    func testInvalidLinkRemovesPreviewAndDisablesExport() {
        let app = XCUIApplication()
        app.launch()
        let link = app.buttons["Link"]
        XCTAssertTrue(link.waitForExistence(timeout: 12))
        link.tap()
        let input = app.textViews.firstMatch
        XCTAssertTrue(input.waitForExistence(timeout: 5))
        input.tap()
        input.typeText("https://example.com/")
        let preview = app.descendants(matching: .any)["QR code preview"].firstMatch
        XCTAssertTrue(preview.waitForExistence(timeout: 5))
        input.typeText("%")
        app.staticTexts["Create QR code"].firstMatch.tap()
        let error = app.staticTexts["Enter a valid http:// or https:// address without login details."].firstMatch
        XCTAssertTrue(error.waitForExistence(timeout: 5))
        XCTAssertTrue(preview.waitForNonExistence(timeout: 5))
        if !app.buttons["Save PNG"].exists { app.swipeUp() }
        for name in ["Save PNG", "Share"] {
            XCTAssertTrue(app.buttons[name].waitForExistence(timeout: 5))
            XCTAssertFalse(app.buttons[name].isEnabled)
        }
    }

    func testScannerWithoutCamera() throws {
        try XCTSkipIf(AVCaptureDevice.default(for: .video) != nil, "Requires a simulator without a camera")
        let app = XCUIApplication()
        app.launch()
        let scan = app.buttons["Scan"]
        XCTAssertTrue(scan.waitForExistence(timeout: 12))
        scan.tap()
        let unavailable = app.staticTexts["Camera unavailable. Try again or choose an image."].firstMatch
        XCTAssertTrue(unavailable.waitForExistence(timeout: 6))
        app.buttons["Try again"].tap()
        XCTAssertTrue(unavailable.waitForExistence(timeout: 6))
        XCTAssertTrue(app.buttons["Choose image"].isEnabled)
        XCTAssertFalse(app.switches["Turn on flashlight"].exists)
        XCTAssertFalse(app.buttons["Open Settings"].exists)
    }

    func testCreateAndScan() {
        let app = XCUIApplication()
        app.launch()
        let input = app.descendants(matching: .any).matching(NSPredicate(format: "elementType == %d OR elementType == %d",
            XCUIElement.ElementType.textView.rawValue, XCUIElement.ElementType.textField.rawValue)).firstMatch
        XCTAssertTrue(input.waitForExistence(timeout: 12))
        guard input.exists else { return }
        input.tap()
        input.typeText("Hello Dotkip")
        XCTAssertTrue(app.descendants(matching: .any)["QR code preview"].waitForExistence(timeout: 5))
        app.staticTexts["Create QR code"].firstMatch.tap()
        XCTAssertTrue(app.keyboards.firstMatch.waitForNonExistence(timeout: 4))
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = "Generated"
        shot.lifetime = .keepAlways
        add(shot)
        let scan = app.buttons["Scan"]
        scan.tap()
        XCTAssertTrue(app.buttons["Choose image"].waitForExistence(timeout: 6))
    }

    func testCancellingFileImportAllowsPickingAgain() {
        let app = XCUIApplication()
        app.launch()
        let scan = app.buttons["Scan"]
        XCTAssertTrue(scan.waitForExistence(timeout: 12))
        scan.tap()
        let choose = app.buttons["Choose image"]
        XCTAssertTrue(choose.waitForExistence(timeout: 6))
        choose.tap()
        let files = app.buttons["Browse Files"]
        XCTAssertTrue(files.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Photo Library"].exists)
        files.tap()
        let cancel = app.buttons["Cancel"].firstMatch
        XCTAssertTrue(cancel.waitForExistence(timeout: 8))
        cancel.tap()
        XCTAssertTrue(choose.waitForExistence(timeout: 5))
        XCTAssertTrue(choose.isEnabled)
        choose.tap()
        XCTAssertTrue(files.waitForExistence(timeout: 5))
    }
}

extension DotkipUITests {
    func testPrivacyPolicy() {
        let app = XCUIApplication()
        XCUIDevice.shared.orientation = .portrait
        app.launch()
        XCTAssertTrue(app.buttons["Text"].waitForExistence(timeout: 12))
        let privacy = app.buttons["Privacy policy"]
        if !privacy.isHittable { app.swipeUp() }
        XCTAssertTrue(privacy.waitForExistence(timeout: 4))
        privacy.tap()
        let dismiss = app.buttons["Close"]
        XCTAssertTrue(dismiss.waitForExistence(timeout: 5))
        app.swipeUp()
        dismiss.tap()
        XCTAssertTrue(dismiss.waitForNonExistence(timeout: 4))
    }

    func testStoreScreens() {
        let app = XCUIApplication()
        XCUIDevice.shared.orientation = .portrait
        app.launch()
        XCTAssertTrue(app.buttons["Text"].waitForExistence(timeout: 12))
        func enter(_ value: String, index: Int = 0) {
            let field = app.textViews.element(boundBy: index)
            field.tap()
            field.typeText(value)
            app.staticTexts["Create QR code"].firstMatch.tap()
            XCTAssertTrue(app.keyboards.firstMatch.waitForNonExistence(timeout: 4))
        }
        func record(_ name: String) {
            let preview = app.descendants(matching: .any)["QR code preview"].firstMatch
            XCTAssertTrue(preview.waitForExistence(timeout: 6))
            XCTAssertTrue(app.buttons["Share"].isEnabled)
            Thread.sleep(forTimeInterval: 0.7)
            let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
            picture.name = name
            picture.lifetime = .keepAlways
            add(picture)
        }
        enter("Welcome to the studio")
        record("text")
        app.buttons["Link"].tap()
        enter("https://example.com/menu")
        record("link")
        app.buttons["Wi-Fi"].tap()
        enter("Studio Guest")
        app.buttons["Show password"].tap()
        enter("StudioDemo42", index: 1)
        app.buttons["Hide password"].tap()
        record("wifi")
    }
}
