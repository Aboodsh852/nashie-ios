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

    /// The garden in three dimensions takes the simulator some seconds to draw; one that never comes is said, not hidden.
    private func drawn(_ app: XCUIApplication) {
        XCTAssertTrue(app.descendants(matching: .any)["garden3d-drawn"].waitForExistence(timeout: 90), "the 3D garden was not drawn")
        Thread.sleep(forTimeInterval: 3)
        XCTAssertGreaterThan(greenShare(), 0.08, "the 3D garden says it is drawn, and the sky is empty")
    }

    /// The trees grow one after another, and then the whole garden is one picture: it is that which is pictured.
    private func painted(_ app: XCUIApplication, _ name: String) {
        XCTAssertTrue(app.descendants(matching: .any)["garden-drawn"].waitForExistence(timeout: 45), "\(name): the garden was not painted")
        Thread.sleep(forTimeInterval: 0.6)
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
            if app.descendants(matching: .any)["garden"].exists { painted(app, "\(role) \(number)") }
            let listen = app.buttons.matching(NSPredicate(format: "label IN {'استمع', 'استمعي'}")).firstMatch, dock = app.buttons["tab-mushaf"]
            if listen.exists && dock.exists { XCTAssertLessThan(listen.frame.maxY, dock.frame.minY + 1, "\(role) \(number): the mushaf's tools are behind the dock") }
            XCTAssertFalse(app.buttons["حاول مرّة أخرى"].exists || app.buttons["حاول مرّةً أخرى"].exists, "\(role) \(number): a failure screen")
            keep(String(format: "%@-%02d", role, number))
            if number < min(count, limit) { next.tap() }
        }
    }

    func testStudent() throws { try walk("student") }
    func testStudentGirl() throws { try walk("student-girl", limit: 4) }
    func testParent() throws { try walk("parent", limit: 14) }
    func testTeacher() throws { try walk("teacher") }
    /// His home is the teacher's, and the inner screens are the same by night: once is enough.
    func testSupervisor() throws { try once(); try walk("supervisor") }
    func testAdmin() throws { try walk("admin", limit: XCUIDevice.shared.appearance == .dark ? 12 : 60) }
    /// What a picture by night would tell nothing new of is drawn in the light alone, for the machine is slow.
    private func once() throws { try XCTSkipIf(XCUIDevice.shared.appearance == .dark, "pictured in the light alone") }

    /// The states of the homes that the saved answers do not hold: each is pictured under its own name.
    private func stand(_ role: String) throws {
        let folder = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "screens", withExtension: nil), "the saved answers are not in the test bundle")
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_SCREENS": folder.path, "NASHIE_ROLE": role, "NASHIE_STATES": "1"]
        app.launch()
        let next = app.buttons["next"]
        XCTAssertTrue(next.waitForExistence(timeout: 20), "\(role): the first state did not open")
        let count = Int(next.label.split(separator: "/").last ?? "") ?? 0
        XCTAssertGreaterThan(count, 0, "\(role): no states")
        for number in 1...max(1, count) {
            let name = (next.value as? String ?? "\(number)").replacingOccurrences(of: "@", with: "-")
            Thread.sleep(forTimeInterval: number == 1 ? 2.2 : 1.4)
            // Every home has its one button, but where nothing is open yet: a student not accepted, no halaqa, no answer.
            let bare = ["waiting", "blank"].contains(name) || (role == "teacher" && name == "nobody")
            XCTAssertEqual(app.buttons["primary"].exists, !bare, "\(role) \(name): the one button")
            // What is new in these two is far down the page.
            if name == "crowd" || name == "quests" { pull(app, 420); if name == "crowd" { pull(app, 420) } }
            keep("\(role)-state-\(name)")
            // Before the bar comes, as soon as it has come, and at the foot.
            if name == "portion" || name == "homework" || name == "nine" {
                pull(app, 300); XCTAssertFalse(app.buttons["primary-bar"].exists, "\(role) \(name): the bar came before its time"); keep("\(role)-state-\(name)-scrolled")
                pull(app, 140); XCTAssertTrue(app.buttons["primary-bar"].exists, "\(role) \(name): the bar did not come"); keep("\(role)-state-\(name)-bar")
                pull(app, 400); keep("\(role)-state-\(name)-foot")
            }
            if number < count { next.tap() }
        }
    }
    /// The page is drawn up by so many points, slowly, and stays there.
    private func pull(_ app: XCUIApplication, _ by: CGFloat) {
        let from = app.coordinate(withNormalizedOffset: CGVector(dx: 0.06, dy: 0.8))
        from.press(forDuration: 0.05, thenDragTo: from.withOffset(CGVector(dx: 0, dy: -by)), withVelocity: .slow, thenHoldForDuration: 0.3)
        Thread.sleep(forTimeInterval: 0.5)
    }
    /// The inner screens where the saved answers do not reach: gardens of so many juz, small phones, large letters, no network.
    private func inner(_ role: String) throws {
        let folder = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "screens", withExtension: nil), "the saved answers are not in the test bundle")
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_SCREENS": folder.path, "NASHIE_ROLE": role, "NASHIE_INNER": "1"]
        app.launch()
        let next = app.buttons["next"]
        XCTAssertTrue(next.waitForExistence(timeout: 20), "\(role): the first inner state did not open")
        let count = Int(next.label.split(separator: "/").last ?? "") ?? 0
        XCTAssertGreaterThan(count, 0, "\(role): no inner states")
        for number in 1...max(1, count) {
            let name = next.value as? String ?? "\(number)"
            Thread.sleep(forTimeInterval: number == 1 ? 2 : 1.2)
            if name.hasPrefix("garden") && !name.contains("fail") { painted(app, "\(role) \(name)") }
            if name.contains("offline") { XCTAssertTrue(app.descendants(matching: .any)["offline"].exists, "\(role) \(name): nothing says the network is gone") }
            XCTAssertEqual(app.buttons["حاول مرّةً أخرى"].exists, name.contains("fail"), "\(role) \(name): the way to ask again")
            keep("\(role)-inner-\(name)")
            // The bar takes the name and the button once the page has risen over the sky.
            if name == "application-NSH-1017-small" || name == "file-ten" || name == "garden-4" {
                pull(app, 260); keep("\(role)-inner-\(name)-bar")
                if name.hasPrefix("application") { XCTAssertTrue(app.buttons["primary-bar"].exists, "\(role) \(name): the bar did not come") }
                pull(app, 420); keep("\(role)-inner-\(name)-foot")
            }
            if number < count { next.tap() }
        }
    }
    func testInnerStudent() throws { try inner("student") }
    func testInnerStudentGirl() throws { try once(); try inner("student-girl") }
    func testInnerParent() throws { try once(); try inner("parent") }
    func testInnerTeacher() throws { try once(); try inner("teacher") }
    func testInnerAdmin() throws { try once(); try inner("admin") }

    /// What the sky of every saved screen says, printed for a human eye, and the same word for word as Android's (Tests/low.txt).
    func testTheSkyOfEveryScreen() throws {
        try once()
        let bundle = Bundle(for: Self.self)
        let folder = try XCTUnwrap(bundle.url(forResource: "screens", withExtension: nil)), file = try XCTUnwrap(bundle.url(forResource: "low", withExtension: "txt"), "the table is not in the test bundle")
        func table(_ text: String) -> [String: String] {
            var out: [String: String] = [:]
            for line in text.split(separator: "\n") { let two = String(line).components(separatedBy: " => "); if two.count == 2 { out[two[0]] = two[1] } }
            return out
        }
        let wanted = table(try String(contentsOf: file, encoding: .utf8))
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_SCREENS": folder.path, "NASHIE_ROLE": "student", "NASHIE_TABLE": "1"]
        // The gardens as the artist's own tool lays them, in the same file as Android's.
        let laid: [String] = try String(contentsOf: XCTUnwrap(bundle.url(forResource: "garden", withExtension: "txt"), "the gardens' table is not in the test bundle"), encoding: .utf8).split(separator: "\n").map(String.init)
        app.launchEnvironment["NASHIE_GARDENS"] = laid.filter { $0.hasPrefix("#") }.joined(separator: ";")
        app.launch()
        let gardens = app.staticTexts["table-garden"]
        XCTAssertTrue(gardens.waitForExistence(timeout: 20), "no table of gardens")
        let painted: [String] = gardens.label.split(separator: "\n").map(String.init)
        XCTAssertEqual(painted.count, laid.count, "a picture is missing from one of the two gardens")
        for (own, other) in zip(painted, laid) where !other.hasPrefix("#") {
            let a: [String] = own.split(separator: " ").map(String.init), b: [String] = other.split(separator: " ").map(String.init)
            XCTAssertEqual(a.first, b.first, "another picture in its place: \(own) / \(other)")
            for at in 1..<max(1, min(a.count, b.count)) { XCTAssertEqual(Double(a[at]) ?? -1, Double(b[at]) ?? -2, accuracy: at < 3 ? 0.02 : 0.0002, "\(own) / \(other)") }
        }
        var said: [String: String] = [:]
        for role in ["student", "student-girl", "parent", "teacher", "supervisor", "admin"] {
            let words = app.staticTexts["table-" + role]
            XCTAssertTrue(words.waitForExistence(timeout: 20), "\(role): no table")
            said.merge(table(words.label)) { _, new in new }
        }
        for place in said.keys.sorted() {
            print("SKY", place, "=>", said[place] ?? "")
            XCTAssertEqual(said[place], wanted[place], place)
        }
        XCTAssertEqual(said.count, wanted.count, "a saved answer is missing from one of the two")
    }

    func testStatesStudent() throws { try stand("student") }
    func testStatesStudentGirl() throws { try stand("student-girl") }
    func testStatesParent() throws { try stand("parent") }
    func testStatesTeacher() throws { try stand("teacher") }
    func testStatesAdmin() throws { try stand("admin") }

    func testSignIn() {
        let app = XCUIApplication()
        app.launchEnvironment = ["NASHIE_DOOR": "1"]
        app.launch()
        XCTAssertTrue(app.staticTexts["الدخول إلى حسابك"].waitForExistence(timeout: 20))
        Thread.sleep(forTimeInterval: 1)
        keep("door-signin")
    }

    /// The three pages before the door, turned as they are the first time; then the door.
    func testWelcome() throws {
        try once()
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
        if large { app.launchEnvironment["NASHIE_LARGE"] = "1"; app.launchArguments = ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityL"] }
        app.launch()
        let next = app.buttons["next"]
        XCTAssertTrue(next.waitForExistence(timeout: 20), "\(role): the first screen did not open")
        let count = Int(next.label.split(separator: "/").last ?? "") ?? 0
        XCTAssertGreaterThan(count, 0, "\(role): no screens of its own")
        for number in 1...max(1, count) {
            let name = next.value as? String ?? "\(number)"
            if name == "found" { XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS 'صفحة ٣٠٠' OR label CONTAINS 'صفحة ٥٠٢'")).firstMatch.waitForExistence(timeout: 30), "\(role): the verse was not found") }
            if name.hasPrefix("game-") && !name.contains("end") { XCTAssertTrue(app.descendants(matching: .any)["verse"].waitForExistence(timeout: 20), "\(role) \(name): no question was made") }
            if name.contains("end") && name.hasPrefix("game-") { XCTAssertTrue(app.buttons["challenge-done"].waitForExistence(timeout: 20), "\(role) \(name): the end did not come") }
            // The ring of the draw passes over nine places before it rests.
            var pause: TimeInterval = 1.8
            if name.hasPrefix("draw") { pause = 4 } else if name.hasPrefix("game-") { pause = 1.2 } else if number == 1 || name.hasPrefix("harvest") { pause = 2.8 }
            Thread.sleep(forTimeInterval: pause)
            if name == "walk" { drawn(app) }
            XCTAssertFalse(app.staticTexts["no harvest"].exists, "\(role): no harvest was read from the saved screens")
            keep("\(role)-new-\(large ? "large-" : "")\(name)")
            if number < count { next.tap() }
        }
    }
    func testNewStudent() throws { try more("student") }
    func testNewStudentGirl() throws { try more("student-girl") }
    func testNewParent() throws { try more("parent") }
    func testNewTeacher() throws { try more("teacher") }
    func testNewStudentLargeLetters() throws { try once(); try more("student", large: true) }

    /* ——— In use, not only in pictures ——— */
    /// The app from its door, with its own network code; the answers and what is sent stay inside it.
    private func enter(_ role: String, refusedFirst: Bool = false) throws -> XCUIApplication {
        // What the screens do is the same by day and by night: once is enough, and the machine is slow.
        try XCTSkipIf(XCUIDevice.shared.appearance == .dark, "used in the light alone")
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
        // A word of the recitation in the lower half of the page: on the middle of that line stands the sign of an ayah, which is no word.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.33, dy: 0.62)).tap()
        let marked = app.buttons["سُمّع بعلامةٍ واحدة"]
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
        // The greeting is at the head of the page: it is brought back before it is measured.
        for _ in 0..<3 where !app.buttons["account"].firstMatch.isHittable { app.swipeDown() }
        Thread.sleep(forTimeInterval: 1)
        let strip = app.descendants(matching: .any)["offline"].firstMatch, bar = app.buttons["account"].firstMatch
        if strip.exists && bar.exists { XCTAssertFalse(strip.frame.intersects(bar.frame), "the line covers the way to the account") } else { XCTFail("no line or no bar to measure") }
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
    /// The first question answered touch by touch, in vain and rightly, until the second comes; then the way out.
    func testStudentPlaysTheChallenge() throws {
        let app = try enter("student")
        XCTAssertTrue(app.buttons["primary"].waitForExistence(timeout: 20)); keep("use-12-portion")
        let tile = app.buttons["challenge"].firstMatch
        bring(app, tile)
        tile.tap()
        XCTAssertTrue(app.descendants(matching: .any)["verse"].waitForExistence(timeout: 25), "no question was made"); keep("use-13-question")
        let second = app.descendants(matching: .any).matching(NSPredicate(format: "label == 'السؤال ٢ من ٥'")).firstMatch
        let offers = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'offer-'"))
        // The test does not know the order: it touches what is offered, one after another, and the right one goes to its place.
        var touched = 0
        while !second.exists && touched < 40 {
            let one = offers.element(boundBy: touched % max(1, offers.count))
            if one.exists && one.isHittable { one.tap() }
            touched += 1
            Thread.sleep(forTimeInterval: 0.35)
        }
        XCTAssertTrue(second.waitForExistence(timeout: 8), "the first question was not finished"); keep("use-14-second")
        app.buttons["challenge-close"].tap()
        XCTAssertTrue(app.buttons["challenge"].firstMatch.waitForExistence(timeout: 8), "leaving did not come back to the home")
        XCTAssertFalse(wrote(app, "savePractice", 1), "the challenge sent something")
    }
    /// The garden, its medals and the way back, and then the garden one walks in.
    func testStudentGoesRoundTheGarden() throws {
        let app = try enter("student")
        let garden = app.buttons["tab-garden"]
        XCTAssertTrue(garden.waitForExistence(timeout: 20)); garden.tap()
        let medals = app.buttons["medals-tile"]
        XCTAssertTrue(medals.waitForExistence(timeout: 15)); Thread.sleep(forTimeInterval: 1.5)
        bring(app, medals); medals.tap()
        XCTAssertTrue(app.buttons["back"].waitForExistence(timeout: 10), "a page opened over another has no way back"); Thread.sleep(forTimeInterval: 1); keep("use-17-medals")
        reachable(app, "back").tap()
        Thread.sleep(forTimeInterval: 1.2); keep("use-17-garden-again")
        // Seen once, it is there at once: nothing is painted again.
        XCTAssertTrue(app.descendants(matching: .any)["garden-drawn"].waitForExistence(timeout: 3), "the garden was painted anew")
        XCTAssertFalse(app.buttons["back"].exists, "the way back did not leave the page")
        let walk = app.buttons["row-walk"].firstMatch
        let there = walk.waitForExistence(timeout: 10)
        guard there else { XCTFail("the way into the garden is not there; the buttons are: " + app.buttons.allElementsBoundByIndex.prefix(30).map { $0.identifier + "=" + $0.label }.joined(separator: " | ")); return }
        XCTAssertTrue(walk.label.contains("البستان"), "it is not said what it opens: " + walk.label)
        bring(app, walk); walk.tap()
        drawn(app); keep("use-18-walk")
        reachable(app, "back").tap()
        XCTAssertTrue(medals.waitForExistence(timeout: 10), "leaving the walk did not come back to the garden")
    }
    /// The one button of the page in front, by its own words: the home behind it has a button on its seam too.
    private func onSeam(_ app: XCUIApplication, _ words: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "identifier == 'primary' AND label == %@", words)).firstMatch }
    /// One is drawn and his recitation begins; the timer goes on when its page is closed.
    func testTeacherDrawsAndTimes() throws {
        let app = try enter("teacher")
        XCTAssertTrue(app.buttons["primary"].waitForExistence(timeout: 20))
        let timer = app.buttons["timer"].firstMatch
        bring(app, timer)
        timer.tap()
        XCTAssertTrue(app.buttons["minutes-3"].waitForExistence(timeout: 8), "the timer did not open")
        app.buttons["minutes-3"].tap()
        onSeam(app, "ابدأ").tap()
        XCTAssertTrue(app.buttons["أوقفه قليلاً"].waitForExistence(timeout: 6), "the timer did not begin"); keep("use-15-timer")
        app.buttons["tool-close"].tap()
        XCTAssertTrue(app.buttons.matching(NSPredicate(format: "identifier == 'timer' AND label CONTAINS 'بقي'")).firstMatch.waitForExistence(timeout: 8), "the tile does not say what is left")
        app.buttons["draw"].firstMatch.tap()
        let begin = onSeam(app, "ابدأ معه")
        XCTAssertTrue(begin.waitForExistence(timeout: 12), "nobody was drawn"); Thread.sleep(forTimeInterval: 1); keep("use-16-draw")
        begin.tap()
        XCTAssertTrue(app.buttons["سُمّع بلا علامة"].waitForExistence(timeout: 20), "his recitation did not begin")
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
