import XCTest

/// Opens every screen of every role from the saved answers of the real server and keeps a picture of each.
/// Run it with scripts/ios-shots.sh; it reads and writes nothing on the platform.
final class ShotsTests: XCTestCase {
    override func setUp() { continueAfterFailure = true }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name; shot.lifetime = .keepAlways
        add(shot)
    }

    /// How much of the garden's part of the screen is green.
    private func greenShare() -> Double {
        guard let whole = XCUIScreen.main.screenshot().image.cgImage, let cut = whole.cropping(to: CGRect(x: 0, y: whole.height / 4, width: whole.width, height: whole.height * 2 / 5)) else { return 0 }
        let side = 60; var points = [UInt8](repeating: 0, count: side * side * 4)
        guard let context = CGContext(data: &points, width: side, height: side, bitsPerComponent: 8, bytesPerRow: side * 4, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return 0 }
        context.draw(cut, in: CGRect(x: 0, y: 0, width: side, height: side))
        let green = stride(from: 0, to: points.count, by: 4).filter { Int(points[$0 + 1]) > Int(points[$0]) + 12 && Int(points[$0 + 1]) > Int(points[$0 + 2]) + 12 }.count
        return Double(green) / Double(side * side)
    }

    private func walk(_ role: String, limit: Int = 60) throws {
        let folder = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "screens", withExtension: nil), "the saved answers are not in the test bundle")
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_SCREENS": folder.path, "NASHIE_ROLE": role]
        app.launch()
        let next = app.buttons["next"]
        XCTAssertTrue(next.waitForExistence(timeout: 20), "\(role): the first screen did not open")
        let count = Int(next.label.split(separator: "/").last ?? "") ?? 0
        XCTAssertGreaterThan(count, 0, "\(role): no saved screens")
        for number in 1...max(1, min(count, limit)) {
            Thread.sleep(forTimeInterval: number == 1 ? 1.8 : 1.1)
            // The garden in three dimensions takes the simulator some seconds to draw; one that never comes is said, not hidden.
            if app.descendants(matching: .any)["garden3d"].exists || app.descendants(matching: .any)["garden3d-drawn"].exists {
                let drawn = app.descendants(matching: .any)["garden3d-drawn"].waitForExistence(timeout: 90)
                XCTAssertTrue(drawn, "\(role) \(number): the 3D garden was not drawn")
                Thread.sleep(forTimeInterval: 3)
                XCTAssertGreaterThan(greenShare(), 0.08, "\(role) \(number): the 3D garden says it is drawn, and the sky is empty")
            }
            XCTAssertFalse(app.buttons["حاول مرّة أخرى"].exists, "\(role) \(number): a failure screen")
            keep(String(format: "%@-%02d", role, number))
            if number < min(count, limit) { next.tap() }
        }
    }

    func testStudent() throws { try walk("student") }
    func testStudentGirl() throws { try walk("student-girl", limit: 4) }
    func testParent() throws { try walk("parent", limit: 14) }
    func testTeacher() throws { try walk("teacher") }
    func testSupervisor() throws { try walk("supervisor") }
    func testAdmin() throws { try walk("admin") }

    func testSignIn() {
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_DOOR": "1"]
        app.launch()
        XCTAssertTrue(app.staticTexts["الدخول إلى حسابك"].waitForExistence(timeout: 20))
        Thread.sleep(forTimeInterval: 1)
        keep("door-signin")
    }
}
