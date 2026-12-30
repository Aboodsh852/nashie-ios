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
        var green = 0
        for at in stride(from: 0, to: points.count, by: 4) {
            let red = Int(points[at]), leaf = Int(points[at + 1]), blue = Int(points[at + 2])
            if leaf > red + 12 && leaf > blue + 12 { green += 1 }
        }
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
            let listen = app.buttons.matching(NSPredicate(format: "label IN {'استمع', 'استمعي'}")).firstMatch, dock = app.buttons["tab-mushaf"]
            if listen.exists && dock.exists { XCTAssertLessThan(listen.frame.maxY, dock.frame.minY + 1, "\(role) \(number): the mushaf's tools are behind the dock") }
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

    /// The three pages before the door, turned as they are the first time; then the door.
    func testWelcome() {
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_WELCOME": "1"]
        app.launch()
        let next = app.buttons["welcome-next"]
        XCTAssertTrue(next.waitForExistence(timeout: 20), "the welcome did not open")
        for page in 1...3 { Thread.sleep(forTimeInterval: 1.4); keep("welcome-\(page)"); next.tap() }
        XCTAssertTrue(app.staticTexts["الدخول إلى حسابك"].waitForExistence(timeout: 10), "the door did not come after the welcome")
    }

    /// The screens the app makes by itself, from the same saved answers: each is pictured under its own name.
    private func more(_ role: String, large: Bool = false) throws {
        let folder = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "screens", withExtension: nil), "the saved answers are not in the test bundle")
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_SCREENS": folder.path, "NASHIE_ROLE": role, "NASHIE_MORE": "1"]
        if large { app.launchArguments = ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityL"] }
        app.launch()
        let next = app.buttons["next"]
        XCTAssertTrue(next.waitForExistence(timeout: 20), "\(role): the first screen did not open")
        let count = Int(next.label.split(separator: "/").last ?? "") ?? 0
        XCTAssertGreaterThan(count, 0, "\(role): no screens of its own")
        for number in 1...max(1, count) {
            let name = next.value as? String ?? "\(number)"
            if name == "found" { XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS 'صفحة ٣٠٠' OR label CONTAINS 'صفحة ٥٠٢'")).firstMatch.waitForExistence(timeout: 30), "\(role): the verse was not found") }
            Thread.sleep(forTimeInterval: number == 1 || name.hasPrefix("harvest") ? 2.8 : 1.8)
            XCTAssertFalse(app.staticTexts["no harvest"].exists, "\(role): no harvest was read from the saved screens")
            keep("\(role)-new-\(large ? "large-" : "")\(name)")
            if number < count { next.tap() }
        }
    }
    func testNewStudent() throws { try more("student") }
    func testNewStudentGirl() throws { try more("student-girl") }
    func testNewParent() throws { try more("parent") }
    func testNewTeacher() throws { try more("teacher") }
    func testNewStudentLargeLetters() throws { try more("student", large: true) }

    /* ——— In use, not only in pictures ——— */
    /// The app from its door, with its own network code; the answers and what is sent stay inside it.
    private func enter(_ role: String, refusedFirst: Bool = false) throws -> XCUIApplication {
        let folder = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "screens", withExtension: nil))
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_SCREENS": folder.path, "NASHIE_ROLE": role, "NASHIE_USE": "1"]
        app.launch()
        let number = app.textFields["number"], password = app.secureTextFields["password"]
        XCTAssertTrue(number.waitForExistence(timeout: 25), "the door did not open")
        signIn(app, refusedFirst ? "wrong" : "studio")
        if refusedFirst {
            XCTAssertTrue(app.staticTexts["الرقم أو كلمة المرور غير صحيحة."].waitForExistence(timeout: 10), "a wrong password is not said")
            XCTAssertEqual(number.value as? String, "260001"); keep("use-0-refused-" + role)
            fill(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 8) + "studio", into: password)
            app.buttons["دخول"].tap()
        }
        return app
    }
    private func signIn(_ app: XCUIApplication, _ password: String) {
        fill("260001", into: app.textFields["number"])
        fill(password, into: app.secureTextFields["password"])
        app.buttons["دخول"].tap()
    }
    /// A field is written in once it has the keyboard; a touch that came while the screen was still moving is given again.
    private func fill(_ text: String, into field: XCUIElement) {
        for _ in 0..<5 {
            field.tap()
            let until = Date().addingTimeInterval(2)
            while Date() < until {
                if field.value(forKey: "hasKeyboardFocus") as? Bool == true { field.typeText(text); return }
                Thread.sleep(forTimeInterval: 0.1)
            }
        }
        field.typeText(text)
    }
    /// What stands under the dock is «hittable» to the test, and the touch then falls on the dock or beside it: the page is
    /// moved until the button is clear of it, as a hand would do.
    private func bring(_ app: XCUIApplication, _ what: XCUIElement) {
        let dock = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'tab-'")).firstMatch
        for _ in 0..<8 {
            let foot = dock.exists ? dock.frame.minY - 12 : app.frame.maxY - 40
            if what.exists && what.isHittable && what.frame.maxY < foot { return }
            app.swipeUp(velocity: .slow)
        }
    }
    private func wrote(_ app: XCUIApplication, _ what: String, _ timeout: TimeInterval = 20) -> Bool {
        app.descendants(matching: .any).matching(NSPredicate(format: "identifier == 'writes' AND label CONTAINS %@", what)).firstMatch.waitForExistence(timeout: timeout)
    }
    private func said(_ app: XCUIApplication, _ text: String, _ timeout: TimeInterval = 10) -> Bool { app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch.waitForExistence(timeout: timeout) }

    /// A wrong password, the right one, a recitation heard with one word marked, and the mark reaches the server.
    func testTeacherHearsAndTheMarkIsSent() throws {
        let app = try enter("teacher", refusedFirst: true)
        let start = app.buttons["primary"]
        XCTAssertTrue(start.waitForExistence(timeout: 20)); keep("use-1-sitting")
        start.tap()
        let save = app.buttons["سُمّع بلا علامة"]
        XCTAssertTrue(save.waitForExistence(timeout: 20))
        Thread.sleep(forTimeInterval: 3)
        // A line of the recitation, in the lower half of the page.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.62)).tap()
        let marked = app.buttons["احفظ (علامة واحدة)"]
        XCTAssertTrue(marked.waitForExistence(timeout: 6), "the touch marked nothing"); keep("use-2-marked")
        marked.tap()
        XCTAssertTrue(wrote(app, "recite#1"), "the mark did not reach the server")
    }
    /// The network goes, the app says so and keeps the change; it comes back, and the change goes out once.
    func testOfflineIsKeptAndSentOnce() throws {
        let app = try enter("teacher")
        XCTAssertTrue(app.buttons["primary"].waitForExistence(timeout: 20))
        app.buttons["net"].tap()
        let absent = app.buttons["غائب"].firstMatch
        bring(app, absent)
        absent.tap()
        XCTAssertTrue(said(app, "بلا اتصال"), "nothing says the network is gone"); keep("use-3-offline")
        let strip = app.descendants(matching: .any)["offline"].firstMatch, bar = app.buttons["account"].firstMatch
        if strip.exists && bar.exists { XCTAssertLessThanOrEqual(strip.frame.maxY, bar.frame.minY + 1, "the strip covers the greeting") } else { XCTFail("no strip or no bar to measure") }
        XCTAssertFalse(wrote(app, "setAttendance", 2))
        app.buttons["net"].tap()
        XCTAssertTrue(wrote(app, "setAttendance"), "what was done offline was lost")
        Thread.sleep(forTimeInterval: 2)
        let all = app.descendants(matching: .any)["writes"].label
        XCTAssertEqual(all.components(separatedBy: "setAttendance").count - 1, 1, all); keep("use-4-back")
    }
    /// A family asks for a meeting: nothing goes out until it is complete.
    func testParentSendsARequest() throws {
        let app = try enter("parent")
        let row = app.buttons.matching(NSPredicate(format: "label CONTAINS 'احجزوا'")).firstMatch
        let shown = row.waitForExistence(timeout: 20); keep("use-5-home")
        guard shown else { XCTFail("the row is not there; the buttons are: " + app.buttons.allElementsBoundByIndex.prefix(20).map(\.label).joined(separator: " | ")); return }
        bring(app, row)
        row.tap()
        let submit = app.buttons["احجز"]
        XCTAssertTrue(submit.waitForExistence(timeout: 8)); submit.tap()
        XCTAssertFalse(wrote(app, "bookSlot", 2), "an empty request went out")
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'الثلاثاء'")).firstMatch.tap(); keep("use-6-request")
        submit.tap()
        XCTAssertTrue(wrote(app, "bookSlot"), "the request did not reach the server")
    }
    private func sent(_ app: XCUIApplication, _ what: String) -> Int { app.descendants(matching: .any)["writes"].firstMatch.label.components(separatedBy: what).count - 1 }
    private func reachable(_ app: XCUIApplication, _ id: String) -> XCUIElement { app.buttons.matching(identifier: id).allElementsBoundByIndex.first { $0.isHittable } ?? app.buttons[id].firstMatch }

    /// Everyone without a mark is made present at one touch, and it can be taken back; then every plan is approved after one question.
    func testTeacherMarksEveryoneAndTakesItBack() throws {
        let app = try enter("teacher")
        XCTAssertTrue(app.buttons["primary"].waitForExistence(timeout: 20))
        let all = app.buttons["حضر الكلّ"].firstMatch
        bring(app, all)
        all.tap()
        let undo = app.buttons["undo"]
        XCTAssertTrue(undo.waitForExistence(timeout: 8), "the server offers a way back, and it is not shown"); keep("use-7-everyone")
        undo.tap()
        XCTAssertTrue(said(app, "أُعيد الحضور كما كان"), "taking it back is not said")
        Thread.sleep(forTimeInterval: 1)
        XCTAssertEqual(sent(app, "setAttendance"), 2, "one was without a mark: one command to mark him, and one to take it back")
        app.buttons["tab-plan"].tap()
        let approve = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'اعتمد الكلّ'")).firstMatch
        XCTAssertTrue(approve.waitForExistence(timeout: 15)); approve.tap()
        let yes = app.alerts.buttons["اعتمد الكلّ"]
        XCTAssertTrue(yes.waitForExistence(timeout: 6), "nothing was asked before approving all"); keep("use-8-approve")
        XCTAssertEqual(sent(app, "approvePlans"), 0, "approved before the answer")
        yes.tap()
        XCTAssertTrue(wrote(app, "approvePlans"))
        Thread.sleep(forTimeInterval: 2)
        XCTAssertEqual(sent(app, "approvePlans"), 4)
    }
    /// A page is marked, another is found from the index, and signing out forgets the mark.
    func testStudentMarksAndFindsAndLeaves() throws {
        let app = try enter("student")
        let mushaf = app.buttons["tab-mushaf"]
        XCTAssertTrue(mushaf.waitForExistence(timeout: 20)); mushaf.tap()
        let ribbon = app.buttons["bookmark"]
        XCTAssertTrue(ribbon.waitForExistence(timeout: 15)); Thread.sleep(forTimeInterval: 2); ribbon.tap()
        XCTAssertTrue(said(app, "وُضعت العلامة"), "the mark is not said"); keep("use-9-marked-page")
        app.buttons["index"].tap()
        let find = app.buttons["find"]
        XCTAssertTrue(find.waitForExistence(timeout: 8)); find.tap()
        let page = app.buttons.matching(NSPredicate(format: "label CONTAINS 'صفحة ٣٠٠'")).firstMatch
        XCTAssertTrue(page.waitForExistence(timeout: 8)); page.tap(); Thread.sleep(forTimeInterval: 2); keep("use-10-place")
        page.tap()
        XCTAssertTrue(app.buttons.matching(NSPredicate(format: "identifier == 'index' AND label CONTAINS 'الكهف'")).firstMatch.waitForExistence(timeout: 10), "the page found did not open")
        reachable(app, "account").tap()
        let leave = app.buttons["تسجيل الخروج"]
        XCTAssertTrue(app.buttons["phone-remind"].waitForExistence(timeout: 10), "what belongs to the phone is not on the account's page"); keep("use-11-account")
        bring(app, leave)
        leave.tap()
        XCTAssertTrue(app.textFields["number"].waitForExistence(timeout: 15), "signing out did not come back to the door")
        signIn(app, "studio")
        XCTAssertTrue(mushaf.waitForExistence(timeout: 20)); mushaf.tap()
        XCTAssertTrue(app.buttons["index"].waitForExistence(timeout: 15)); app.buttons["index"].tap()
        app.buttons["علاماتي"].tap()
        XCTAssertTrue(said(app, "لا علامات بعد"), "the mark outlived the account")
    }
}
