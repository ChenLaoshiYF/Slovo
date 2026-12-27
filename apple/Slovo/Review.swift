import Foundation
import SwiftUI

struct Memory: Codable {
    static let prior = [1.05, 0.78, -0.42, -0.12]
    var hits = 0, misses = 0
    var half = 1.0
    var last = Date.distantPast
    var due = Date.distantPast
    var rating = 0

    func retention(at now: Date) -> Double {
        pow(0.5, max(0, now.timeIntervalSince(last)) / (86400 * half))
    }

    private func features(_ key: String) -> [Double] {
        [1, log1p(Double(hits)), log1p(Double(misses)), min(2, Double(max(0, key.count - 5)) / 7)]
    }

    // Same target and constraints as the Android MemoryModel. Durations here use seconds.
    mutating func grade(_ grade: Int, key: String, at now: Date, weights: inout [Double]) {
        let elapsed = now.timeIntervalSince(last)
        if last != .distantPast && elapsed >= 600 {
            let p = retention(at: now)
            let step = 0.16 * (Double(grade) / 2 - p) * p * log(2) * min(elapsed / (half * 86400), 10)
            let x = features(key)
            for i in weights.indices {
                let prior = Self.prior[i]
                let next = weights[i] + step * x[i] - 0.001 * (weights[i] - prior)
                weights[i] = min(i == 2 ? 0 : prior + 1.4, max(i == 1 ? 0 : prior - 1.4, next))
            }
        }
        rating = grade
        if grade == 0 { misses += 1 }
        if grade == 2 { hits += 1 }
        let dot = zip(weights, features(key)).reduce(0.0) { $0 + $1.0 * $1.1 }
        half = min(450, max(0.12, exp(dot))) * [0.45, 0.72, 1][grade]
        let delay: Double
        switch grade {
        case 0: delay = 480
        case 1: delay = min(43200, max(1200, half * 0.055 * 86400))
        default: delay = min(120 * 86400, max(600, -log(0.84) / log(2) * half * 86400))
        }
        last = now
        due = now.addingTimeInterval(delay)
    }
}

struct ProgressRecord: Codable {
    var memory: [String: Memory] = [:]
    var weights = Memory.prior
    var book = "travel"
    var goal = 20
    var saved: [String: Card] = [:]

    static func location() throws -> URL {
        try FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                    appropriateFor: nil, create: true).appendingPathComponent("review-v1.plist")
    }

    static func read() throws -> ProgressRecord {
        let url = try location()
        guard FileManager.default.fileExists(atPath: url.path) else { return ProgressRecord() }
        let result = try PropertyListDecoder().decode(ProgressRecord.self, from: Data(contentsOf: url))
        guard result.weights.count == 4, result.goal > 0 else { throw CocoaError(.fileReadCorruptFile) }
        return result
    }
}

@MainActor
final class StudyStore: ObservableObject {
    @Published private(set) var library = StudyLibrary(books: [], words: [:])
    @Published private(set) var record = ProgressRecord()
    @Published private(set) var queue: [String] = []
    @Published var error: String?
    @Published var details: Definition?
    @Published var isReady = false
    let dictionary = DictionaryService()
    let pronunciation = Pronunciation()
    let photos = (try? Resource.decode([Photo].self, "photos.json")) ?? []
    private let writes = DispatchQueue(label: "study.records", qos: .utility)
    private var retries: Set<String> = []

    var books: [Book] {
        library.books + [Book(key: "mine", title: "生词本", sub: "查词时收藏", words: record.saved.keys.sorted())]
    }

    var current: Book? { books.first { $0.key == record.book } ?? library.books.first }
    var today: Int { record.memory.values.filter { Calendar.current.isDateInToday($0.last) }.count }
    func card(_ key: String) -> Card? { library.words[key] ?? record.saved[key] }

    func start() async {
        guard !isReady else { return }
        do {
            let loaded = try await Task.detached(priority: .userInitiated) {
                try (Resource.decode(StudyLibrary.self, "study.json"), ProgressRecord.read())
            }.value
            library = loaded.0
            record = loaded.1
            fill()
            isReady = true
        } catch {
            self.error = "词库或进度暂时无法读取，请重试。"
        }
    }

    func select(_ book: Book) {
        record.book = book.key
        persist()
        fill()
    }

    func setGoal(_ value: Int) {
        record.goal = min(500, max(1, value))
        persist()
        fill()
    }

    func toggle(_ entry: Definition) {
        if record.saved[entry.id] == nil { record.saved[entry.id] = entry.card }
        else { record.saved.removeValue(forKey: entry.id) }
        persist()
        if record.book == "mine" { fill() }
    }

    func fill(extra: Int = 0) {
        let now = Date()
        let words = current?.words ?? []
        let due = words.filter { (record.memory[$0]?.due ?? .distantFuture) <= now }
            .sorted { (record.memory[$0]?.due ?? now) < (record.memory[$1]?.due ?? now) }
        let fresh = words.filter { record.memory[$0] == nil }
        let count = extra > 0 ? extra : max(0, record.goal - today)
        queue = Array((due + fresh).prefix(max(count, min(due.count, record.goal))))
        retries.removeAll()
    }

    func grade(_ key: String, _ score: Int) {
        guard queue.first == key, (0...2).contains(score) else { return }
        var memory = record.memory[key] ?? Memory()
        memory.grade(score, key: key, at: Date(), weights: &record.weights)
        record.memory[key] = memory
        queue.removeFirst()
        if score < 2 && retries.insert(key).inserted { queue.insert(key, at: min(2, queue.count)) }
        persist()
    }

    func explain(_ key: String) async {
        do {
            let matches = try await dictionary.search(key, library: library, limit: 1)
            if let first = matches.first { details = first }
            else if let word = card(key) { details = Definition(id: key, card: word) }
            else { error = "词典里暂时没有这个词。" }
        } catch is CancellationError {
            return
        } catch { self.error = "词典读取失败，请检查可用空间后重试。" }
    }

    private func persist() {
        let snapshot = record
        writes.async {
            do {
                let data = try PropertyListEncoder().encode(snapshot)
                try data.write(to: ProgressRecord.location(), options: .atomic)
            } catch {
                Task { @MainActor in self.error = "进度写入失败，请检查可用空间。" }
            }
        }
    }
}
