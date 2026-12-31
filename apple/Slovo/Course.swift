import SwiftUI

private struct Curriculum: Decodable {
    struct Section: Decodable {
        let title, level, caption: String
    }

    struct Gap: Decodable {
        let prompt, why: String
        let answers: [String]
    }

    struct Unit: Decodable {
        let title: String
        let items: [[String]]
        let gap: Gap?
    }

    let stages: [Section]?
    let units: [Unit]
}

private struct Pitfall: Decodable {
    let group, title, zh, ru, wrong, why: String
}

private struct Prompt: Identifiable {
    let id: Int
    let title, text, audio, note: String
    let options: [String]
    var correct: String { options[0] }
    var listening = false
}

private struct LearningSet {
    let stages: [Curriculum.Section]
    let units: [Curriculum.Unit]
    let pitfalls: [Pitfall]
    let groups: [String]

    init() throws {
        let extra = try Resource.decode(Curriculum.self, "trail-lessons.json")
        let original = try Resource.decode(Curriculum.self, "course-desk.json")
        stages = extra.stages ?? []
        units = original.units + extra.units
        let rows = try Resource.decode([Pitfall].self, "learning-pitfalls.json")
        pitfalls = rows
        groups = rows.reduce(into: [String]()) { all, row in
            if !all.contains(row.group) { all.append(row.group) }
        }
        guard stages.count * 6 == units.count, !units.isEmpty,
              units.allSatisfy({ $0.items.count == 3 && $0.items.allSatisfy { $0.count == 2 } &&
                  ($0.gap?.answers.count ?? 3) == 3 }) else { throw CocoaError(.fileReadCorruptFile) }
    }

    func lesson(_ number: Int) -> [Prompt] {
        let unit = units[number]
        var questions = [Prompt]()
        for i in unit.items.indices {
            let item = unit.items[i]
            let target = i == 1 ? 0 : 1
            let others = unit.items.indices.filter { $0 != i }.map { unit.items[$0][target] }
            let label = ["读俄语，选中文", "看中文，选俄语", "听一句，选意思"][i]
            questions.append(Prompt(id: number * 10 + i, title: label, text: item[1 - target], audio: item[0],
                                    note: item.joined(separator: "\n"), options: [item[target]] + others,
                                    listening: i == 2))
        }
        if let gap = unit.gap {
            questions.append(Prompt(id: number * 10 + 3, title: "选词填空", text: gap.prompt,
                                    audio: gap.prompt.replacingOccurrences(of: "___", with: gap.answers[0]),
                                    note: gap.why, options: gap.answers))
        }
        return questions
    }

    func practice(_ name: String) -> [Prompt] {
        pitfalls.indices.filter { pitfalls[$0].group == name }.map { i in
            let row = pitfalls[i]
            return Prompt(id: 1000 + i, title: row.title, text: row.zh, audio: row.ru,
                          note: row.why, options: [row.ru, row.wrong])
        }
    }
}

private struct Report: Codable {
    var stars: [Int: Int] = [:]
    var solved: Set<Int> = []
    var missed: Set<Int> = []
    var next: [Int: Int] = [:]
    var errors: [Int: Int] = [:]
    var pendingErrors: [Int: Int]?
}

private final class CourseLog: ObservableObject {
    @Published var report: Report {
        didSet {
            if let data = try? JSONEncoder().encode(report) {
                UserDefaults.standard.set(data, forKey: "slovo.course.v1")
            }
        }
    }

    init() {
        let data = UserDefaults.standard.data(forKey: "slovo.course.v1") ?? Data()
        report = (try? JSONDecoder().decode(Report.self, from: data)) ?? Report()
    }

    // Persist a wrong first attempt even if the learner leaves before trying again.
    func markMiss(_ problem: Prompt, lesson: Int?, index: Int, errors: Int) {
        var update = report
        update.missed.insert(problem.id)
        if let lesson {
            var pending = update.pendingErrors ?? [:]
            pending[lesson] = problem.id
            update.pendingErrors = pending
            update.next[lesson] = index
            update.errors[lesson] = errors
        }
        report = update
    }

    func grade(_ problem: Prompt, firstTry: Bool, lesson: Int?, index: Int, count: Int, errors: Int) {
        var update = report
        update.solved.insert(problem.id)
        if firstTry { update.missed.remove(problem.id) }
        else { update.missed.insert(problem.id) }
        if let lesson {
            update.pendingErrors?[lesson] = nil
            if index + 1 < count {
                update.next[lesson] = index + 1
                update.errors[lesson] = errors
            } else {
                update.stars[lesson] = max(update.stars[lesson] ?? 0, max(1, 3 - errors))
                update.next[lesson] = nil
                update.errors[lesson] = nil
            }
        }
        report = update
    }
}

struct CoursePage: View {
    let pitfalls: Bool
    @StateObject private var log = CourseLog()
    @State private var material: LearningSet?
    @State private var failed = false

    var body: some View {
        ScrollView {
            if let material {
                VStack(alignment: .leading, spacing: 16) {
                    if pitfalls { pitfallsList(material) }
                    else { stages(material) }
                }.padding().frame(maxWidth: 980).frame(maxWidth: .infinity)
            } else if failed {
                Text("课程资料读取失败。").padding()
            } else { ProgressView().padding() }
        }
        .background(SlovoSurface())
        .navigationTitle(pitfalls ? "俄语易错点" : "中文学俄语")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            guard material == nil else { return }
            do { material = try LearningSet() } catch { failed = true }
        }
    }

    private func status(_ text: String, questions: [Prompt]) -> some View {
        let review = questions.filter { log.report.missed.contains($0.id) }
        return HStack {
            Text(text).font(.subheadline.weight(.medium))
            Spacer()
            NavigationLink("错题回练 \(review.count)") {
                RoundView(log: log, name: "错题回练", questions: review, lesson: nil)
            }.font(.subheadline).disabled(review.isEmpty)
        }
    }

    private func stages(_ book: LearningSet) -> some View {
        let total = log.report.stars.values.reduce(0, +)
        let completed = log.report.stars.count
        return VStack(alignment: .leading, spacing: 16) {
            status("已过 \(completed) / \(book.units.count) 关   ★ \(total)", questions: book.units.indices.flatMap(book.lesson))
            if let i = book.units.indices.first(where: { log.report.stars[$0] == nil }) ?? book.units.indices.last {
                NavigationLink {
                    RoundView(log: log, name: book.units[i].title, questions: book.lesson(i), lesson: i)
                } label: {
                    let action = completed == book.units.count ? "重温" : (completed == 0 && log.report.next[i] == nil ? "开始" : "继续")
                    Label(action + "第 \(i + 1) 关 · " + book.units[i].title, systemImage: "play.fill")
                }.lakeKey(primary: true).accessibilityIdentifier("resume-course")
            }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 274, maximum: 470), spacing: 16, alignment: .top)], spacing: 14) {
                ForEach(book.stages.indices, id: \.self) { section in
                    let stage = book.stages[section]
                    VStack(alignment: .leading, spacing: 5) {
                        Text(stage.level).font(.caption).foregroundStyle(Color.rust)
                        Text(stage.title).font(.headline)
                        Text(stage.caption).font(.footnote).foregroundStyle(.secondary)
                        ForEach(0..<6, id: \.self) { offset in
                            let index = section * 6 + offset
                            let locked = index > 0 && log.report.stars[index - 1] == nil
                            Divider()
                            NavigationLink {
                                RoundView(log: log, name: book.units[index].title, questions: book.lesson(index), lesson: index)
                            } label: {
                                HStack {
                                    Text("\(index + 1)").font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                                    Text(book.units[index].title).font(.subheadline)
                                    Spacer()
                                    if let stars = log.report.stars[index] {
                                        Text(String(repeating: "★", count: stars)).foregroundStyle(Color.rust)
                                    } else { Image(systemName: locked ? "lock" : "chevron.right").font(.caption) }
                                }.frame(minHeight: 44).contentShape(Rectangle())
                            }.disabled(locked)
                        }
                    }.paperPanel()
                }
            }
        }
    }

    private func pitfallsList(_ book: LearningSet) -> some View {
        let all = book.groups.flatMap(book.practice)
        let count = all.filter { log.report.solved.contains($0.id) }.count
        return VStack(alignment: .leading, spacing: 16) {
            status("已练 \(count) / \(all.count) 题", questions: all)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 245, maximum: 450), spacing: 12)], spacing: 12) {
                ForEach(book.groups, id: \.self) { name in
                    let questions = book.practice(name)
                    let done = questions.filter { log.report.solved.contains($0.id) }.count
                    NavigationLink {
                        RoundView(log: log, name: name, questions: questions, lesson: nil)
                    } label: {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                Text(name).font(.headline)
                                Spacer()
                                Text("\(done) / \(questions.count)").font(.caption.monospacedDigit())
                            }
                            Text(questions.prefix(2).map(\.title).joined(separator: " · ")).font(.footnote).foregroundStyle(.secondary)
                            ProgressView(value: Double(done), total: Double(questions.count))
                        }.paperPanel()
                    }.buttonStyle(.plain)
                }
            }
        }
    }
}

private struct RoundView: View {
    @ObservedObject var log: CourseLog
    let name: String
    @State private var questions: [Prompt]
    let lesson: Int?
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var store: StudyStore
    @State private var index: Int
    @State private var errors: Int
    @State private var rejected: Set<String> = []
    @State private var correct = false
    @State private var hadMiss = false
    @State private var options = [String]()
    @State private var showText = false
    @Environment(\.dynamicTypeSize) private var typeSize

    init(log: CourseLog, name: String, questions: [Prompt], lesson: Int?) {
        self.log = log
        self.name = name
        self.lesson = lesson
        _questions = State(initialValue: questions)
        let saved = lesson.flatMap { log.report.next[$0] } ?? 0
        _index = State(initialValue: questions.indices.contains(saved) ? saved : 0)
        _errors = State(initialValue: lesson.flatMap { log.report.errors[$0] } ?? 0)
    }

    var body: some View {
        GeometryReader { geo in
        let tall = geo.size.width >= 720 && geo.size.height > geo.size.width
        let wide = geo.size.width >= 850 && geo.size.width >= geo.size.height && !typeSize.isAccessibilitySize
        ScrollView {
            HStack(alignment: .top, spacing: 16) {
            VStack(alignment: .leading, spacing: tall ? 20 : 12) {
                if tall { Spacer(minLength: 8) }
                if questions.indices.contains(index) {
                    let problem = questions[index]
                    HStack {
                        Text(problem.title).font(.headline)
                        Spacer()
                        Text("\(index + 1) / \(questions.count)").font(.subheadline.monospacedDigit())
                    }
                    ProgressView(value: Double(index + (correct ? 1 : 0)), total: Double(questions.count))
                    if problem.listening {
                        HStack {
                            Listen(text: problem.audio)
                            Listen(text: problem.audio, slow: true)
                            if !showText && !correct { Button("看原文") { showText = true } }
                        }
                    }
                    if !problem.listening || showText || correct {
                        Text(problem.text).font(.system(.headline, design: .default)).padding(.vertical, 6)
                    }
                    ForEach(options, id: \.self) { option in
                        Button { choose(option, problem) } label: {
                            HStack {
                                Text(option).multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                                Spacer()
                                if rejected.contains(option) { Image(systemName: "xmark").foregroundStyle(Color.rust) }
                                if correct && option == problem.correct { Image(systemName: "checkmark.circle.fill") }
                            }.frame(minHeight: 44).contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 12)
                        .foregroundStyle(correct && option == problem.correct ? Color.white : Color.rust)
                        .background(correct && option == problem.correct ? Color.pine : Color.white,
                                    in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(Color.pine.opacity(0.22),lineWidth: 1).allowsHitTesting(false))
                        .disabled(correct || rejected.contains(option))
                            .accessibilityLabel(Text(option))
                            .accessibilityIdentifier("choice-\(problem.id)-\(option)")
                    }
                    if correct {
                        HStack {
                            Text(problem.note).fixedSize(horizontal: false, vertical: true)
                            Spacer()
                            Listen(text: problem.audio)
                        }.paperPanel()
                        Button(index + 1 == questions.count ? "查看成绩" : "继续") {
                            index += 1
                            start()
                        }.lakeKey(primary: true).controlSize(.large)
                            .accessibilityIdentifier("advance-\(problem.id)")
                    } else if hadMiss {
                        Text("再试一次，这题已放进错题回练。").accessibilityIdentifier("try-again").foregroundStyle(Color.rust).font(.subheadline)
                    }
                } else {
                    Text("首答正确 \(max(0, questions.count - errors)) / \(questions.count)").font(.headline).accessibilityIdentifier("score")
                    if lesson != nil { Text(errors == 0 ? "全部答对" : "错题已记下，可在目录回练").font(.subheadline).foregroundStyle(.secondary) }
                    Button("返回目录") { dismiss() }.lakeKey(primary: true).controlSize(.large).accessibilityIdentifier("back-catalog")
                }
                if !wide && !questions.isEmpty {
                    if tall { Spacer(minLength: 12) }
                    recap
                }
            }.frame(maxWidth: .infinity,alignment: .topLeading)
            if wide { recap.frame(width: min(420, geo.size.width * 0.4)) }
            }.padding(tall ? 20 : 12)
                .frame(maxWidth: wide ? 1180 : (tall ? 740 : 610), minHeight: tall ? geo.size.height : 0)
                .frame(maxWidth: .infinity)
        }
        }.background(SlovoSurface()).navigationTitle(name).navigationBarTitleDisplayMode(.inline)
            .onAppear { if options.isEmpty { start() } }
    }

    private var recap: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(lesson == nil ? "本轮回顾" : "本关回顾").font(.headline).accessibilityIdentifier("round-review")
                Spacer()
                Text("已答 \(min(index + (correct ? 1 : 0),questions.count)) / \(questions.count)").monospacedDigit()
            }
            ForEach(Array(questions.enumerated()), id: \.element.id) { pos, q in
                Divider()
                HStack(spacing: 12) {
                    Text(String(format: "%02d",pos+1)).font(.body.monospacedDigit()).foregroundStyle(.secondary)
                    if pos < index || (pos == index && correct) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(q.text)
                            Text(q.correct).foregroundStyle(.secondary)
                        }
                        Spacer()
                        Listen(text: q.audio)
                    } else {
                        Text(q.title)
                        Spacer()
                        Text(pos == index ? "正在练习" : "待练习").foregroundStyle(.secondary)
                    }
                }.font(.subheadline).frame(minHeight: 44)
            }
        }.paperPanel()
    }

    private func start() {
        guard questions.indices.contains(index) else { return }
        correct = false
        rejected = []
        showText = false
        let item = questions[index]
        hadMiss = lesson.map { log.report.pendingErrors?[$0] == item.id } ?? false
        options = item.options.shuffled()
        if item.listening { store.pronunciation.say(item.audio) }
    }

    private func choose(_ choice: String, _ item: Prompt) {
        guard !correct && !rejected.contains(choice) else { return }
        if choice != item.correct {
            if !hadMiss { errors += 1 }
            hadMiss = true
            rejected.insert(choice)
            log.markMiss(item, lesson: lesson, index: index, errors: errors)
            return
        }
        correct = true
        log.grade(item, firstTry: !hadMiss, lesson: lesson, index: index, count: questions.count, errors: errors)
    }
}

/// Progress is derived from saved attempts. A stage opens the first unfinished lesson in it.
struct CourseShelf: View {
    @AppStorage("slovo.course.v1") private var raw = Data()
    private static let material = try? LearningSet()
    var body: some View {
        Group {
            if let book = Self.material {
                let report = (try? JSONDecoder().decode(Report.self, from: raw)) ?? Report()
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("分级课程").font(.headline)
                        Spacer()
                        Text("已完成 \(report.stars.count) / \(book.units.count) 关")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                        ForEach(book.stages.indices, id: \.self) { n in
                            let range = n*6..<(n+1)*6
                            let count = range.filter { report.stars[$0] != nil }.count
                            let first = range.first(where: { report.stars[$0] == nil }) ?? range.lowerBound
                            let locked = first > 0 && report.stars[first - 1] == nil
                            let stage = book.stages[n]
                            NavigationLink {
                                StageLesson(book: book, number: first)
                            } label: {
                                VStack(alignment: .leading, spacing: 7) {
                                    HStack {
                                        Text(stage.level).foregroundStyle(locked ? Color.secondary : Color.pine)
                                        Spacer()
                                        if locked { Image(systemName: "lock") }
                                        Text("\(count) / 6")
                                    }.font(.caption)
                                    Text(stage.title).font(.subheadline.weight(.medium))
                                    ProgressView(value: Double(count), total: 6)
                                    Text(locked ? "通过第 \(n*6) 关后解锁" : book.units[first].title)
                                        .font(.caption).foregroundStyle(.secondary)
                                }.padding(10).frame(maxWidth: .infinity, alignment: .leading)
                                    .lakePanel(17)
                            }.buttonStyle(.plain).disabled(locked)
                                .accessibilityIdentifier("stage-\(n)")
                        }
                    }
                }.paperPanel()
            }
        }
    }
}

private struct StageLesson: View {
    let book: LearningSet
    let number: Int
    @StateObject private var log = CourseLog()
    var body: some View {
        RoundView(log: log, name: book.units[number].title, questions: book.lesson(number), lesson: number)
    }
}
