import XCTest

final class SlovoUITests: XCTestCase {
    struct Book: Decodable {
        struct Gap: Decodable { let answers: [String] }
        struct Lesson: Decodable { let title: String; let items: [[String]]; let gap: Gap? }
        let units: [Lesson]
    }

    func book(_ name: String) throws -> Book {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: name, withExtension: "json"))
        return try JSONDecoder().decode(Book.self, from: Data(contentsOf: url))
    }

    @MainActor
    private func capture(_ name: String) {
        let shot = XCUIScreen.main.screenshot()
        let a = XCTAttachment(screenshot: shot)
        a.name = name
        a.lifetime = .keepAlways
        add(a)
        if let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first {
            try? shot.pngRepresentation.write(to: dir.appendingPathComponent(name + ".png"))
        }
    }

    @MainActor
    func testReviewChoices() throws {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments += ["-AppleLanguages","(zh-Hans)","-AppleLocale","zh_CN"]
        app.launch()
        addTeardownBlock { @MainActor in self.capture("last-review") }
        let open = app.buttons["review-options"].firstMatch
        XCTAssertTrue(open.waitForExistence(timeout: 55))
        XCTAssertTrue(open.isHittable)
        XCTAssertGreaterThanOrEqual(open.frame.height, 44)
        open.tap()
        let wrong = app.buttons["meaning-other"].firstMatch
        XCTAssertTrue(wrong.waitForExistence(timeout: 8))
        capture("42-options")
        wrong.tap()
        XCTAssertTrue(app.staticTexts["meaning-retry"].firstMatch.waitForExistence(timeout: 6))
        capture("43-review-retry")
        app.buttons["meaning-right"].firstMatch.tap()
        let later = app.buttons["稍后再练"].firstMatch
        XCTAssertTrue(later.waitForExistence(timeout: 6))
        later.tap()
        XCTAssertTrue(open.waitForExistence(timeout: 6))
        XCTAssertFalse(app.staticTexts["meaning-retry"].firstMatch.exists)
        XCTAssertFalse(app.buttons["meaning-other"].firstMatch.exists)
        capture("44-next-card")
    }

    @MainActor
    func testDailyAudio() throws {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments += ["-AppleLanguages","(zh-Hans)","-AppleLocale","zh_CN"]
        app.launch()
        addTeardownBlock { @MainActor in self.capture("last-daily") }
        XCTAssertTrue(app.buttons["open-course"].firstMatch.waitForExistence(timeout: 55))
        let daily = app.descendants(matching: .any)["daily-open"].firstMatch
        for _ in 0..<5 {
            if daily.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(daily.isHittable)
        daily.tap()
        let first = app.staticTexts["Как пройти к вокзалу?"].firstMatch
        XCTAssertTrue(first.waitForExistence(timeout: 10))
        capture("39-phrases")
        let listen = app.buttons["朗读 Как пройти к вокзалу?"].firstMatch
        XCTAssertTrue(listen.isHittable)
        listen.tap()
        capture("39-listening")
        let mask = app.buttons["daily-mask"].firstMatch
        XCTAssertTrue(mask.isHittable)
        XCTAssertGreaterThanOrEqual(mask.frame.height, 44)
        XCTAssertEqual(mask.label, "遮住译文")
        mask.tap()
        XCTAssertFalse(app.staticTexts["去火车站怎么走？"].firstMatch.exists)
        let reveal = app.buttons["answer-Как пройти к вокзалу?"].firstMatch
        XCTAssertTrue(reveal.isHittable)
        XCTAssertEqual(reveal.label, "看中文")
        reveal.tap()
        XCTAssertTrue(app.staticTexts["去火车站怎么走？"].firstMatch.waitForExistence(timeout: 5))
        capture("40-recall")
        let field = app.textFields["daily-search"].firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.tap()
        field.typeText("123456\n")
        XCTAssertTrue(app.staticTexts["没有找到这句话"].firstMatch.waitForExistence(timeout: 5))
        app.buttons["查看全部场景"].firstMatch.tap()
        XCTAssertTrue(first.waitForExistence(timeout: 5))
        capture("41-find-phrase")
    }

    @MainActor
    private func enterCourse(_ app: XCUIApplication, _ open: XCUIElement) throws {
        for _ in 0..<4 {
            if open.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(open.isHittable, "Course must be reachable from this device")
        open.tap()
    }

    @MainActor
    func testAllLessons() throws {
        continueAfterFailure = false
        addTeardownBlock { @MainActor in self.capture("last-state") }
        let lessons = try book("course-desk").units + book("trail-lessons").units
        XCTAssertEqual(lessons.count, 36)
        let app = XCUIApplication()
        app.launchArguments += ["-AppleLanguages","(zh-Hans)","-AppleLocale","zh_CN"]
        app.launch()
        let open = app.buttons["open-course"].firstMatch
        XCTAssertTrue(open.waitForExistence(timeout: 55), "Desk did not open")
        let viewport = app.windows.firstMatch.frame
        if viewport.width >= 720 && viewport.height > viewport.width {
            XCTAssertTrue(app.buttons["stage-0"].firstMatch.waitForExistence(timeout: 15))
        }
        capture("00-desk")
        try enterCourse(app, open)
        let resume = app.buttons["resume-course"].firstMatch
        XCTAssertTrue(resume.waitForExistence(timeout: 20))
        capture("00-course")
        var total = 0
        for (n, lesson) in lessons.enumerated() {
            let level = String(format: "%02d", n+1)
            let count = lesson.items.count + (lesson.gap == nil ? 0 : 1)
            XCTAssertTrue(resume.waitForExistence(timeout: 10))
            XCTAssertTrue(resume.label.contains(lesson.title), "Expected \(lesson.title)")
            resume.tap()
            for i in 0..<count {
                let expected = i == 3 ? try XCTUnwrap(lesson.gap?.answers.first) : lesson.items[i][i == 1 ? 0 : 1]
                let id = n*10 + i
                let choice = app.buttons["choice-\(id)-\(expected)"].firstMatch
                XCTAssertTrue(choice.exists || choice.waitForExistence(timeout: 14), "Choice not shown for \(level).\(i)")
                if i == 0 {
                    if n == 0 {
                        let rec = app.staticTexts["round-review"].firstMatch
                        XCTAssertTrue(rec.waitForExistence(timeout: 8))
                        XCTAssertLessThan(rec.frame.minY, app.windows.firstMatch.frame.height)
                    }
                    capture("level-\(level)")
                    if n == 0 {
                        app.buttons["choice-0-\(lesson.items[1][1])"].firstMatch.tap()
                        XCTAssertTrue(app.staticTexts["try-again"].firstMatch.waitForExistence(timeout: 5))
                        capture("01-retry")
                    }
                }
                if n == 12 && i == 3 { capture("13-gap") }
                if n == 0 && i == 2 {
                    app.buttons["看原文"].firstMatch.tap()
                    capture("01-listen")
                }
                choice.tap()
                let next = app.buttons["advance-\(id)"].firstMatch
                XCTAssertTrue(next.exists || next.waitForExistence(timeout: 10))
                if n == 35 && i == 3 { capture("36-feedback") }
                next.tap()
                if next.exists && next.isHittable && next.exists {
                    capture("retry-advance-\(id)")
                    next.tap()
                }
                total += 1
            }
            let score = app.staticTexts["score"].firstMatch
            XCTAssertTrue(score.exists || score.waitForExistence(timeout: 12))
            XCTAssertTrue(score.label.contains("\(n == 0 ? count-1 : count) / \(count)"), "Unexpected \(score.label)")
            if n == 0 || n == 35 { capture("score-\(level)") }
            print("LEVEL \(n+1) \(lesson.title) \(count) PASS")
            app.buttons["back-catalog"].firstMatch.tap()
        }
        XCTAssertEqual(total,132)
        XCTAssertTrue(resume.waitForExistence(timeout: 12))
        XCTAssertTrue(resume.label.contains("重温"))
        capture("37-complete")
        app.terminate()
        app.launch()
        XCTAssertTrue(open.waitForExistence(timeout: 45))
        capture("38-reopened")
        try enterCourse(app, open)
        XCTAssertTrue(resume.waitForExistence(timeout: 15))
        XCTAssertTrue(resume.label.contains("重温"))
        print("PASS 36 levels / 132 questions / relaunch")
    }
}
