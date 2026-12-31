import AVFoundation
import Foundation
import SQLite3
import SwiftUI

enum Resource {
    static func url(_ name: String) -> URL {
        Bundle.main.bundleURL.appendingPathComponent("Content").appendingPathComponent(name)
    }

    static func decode<T: Decodable>(_ type: T.Type, _ name: String) throws -> T {
        let data = try Data(contentsOf: url(name), options: .mappedIfSafe)
        return try JSONDecoder().decode(type, from: data)
    }

    static func key(_ text: String) -> String {
        text.trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased().replacingOccurrences(of: "\u{301}", with: "", options: .literal)
            .replacingOccurrences(of: "ё", with: "е")
            .replacingOccurrences(of: "‑", with: "-")
    }
}

struct Card: Codable {
    let ru, zh, pos, stress, ipa: String
    let example, ids: [String]
    var display: String { stress.isEmpty ? ru : stress }
}

struct Book: Decodable, Identifiable {
    let key, title, sub: String
    let words: [String]
    var id: String { key }
}

struct Photo: Decodable, Identifiable {
    let id, title, author, url, license: String
}

struct StudyLibrary: Decodable {
    let books: [Book]
    let words: [String: Card]
}

struct Definition: Identifiable {
    let id: String
    let card: Card
    var forms: [[String]] = []
    var senses: [String] = []
    var labels: [String] = []
    var examples: [[String]] = []
    var matchedForm = ""

    var summary: String {
        var parts = [card.display, card.ipa, card.zh]
        parts.append(contentsOf: senses.prefix(4))
        parts.append(contentsOf: forms.prefix(12).map { $0.joined(separator: " ") })
        parts.append(contentsOf: examples.prefix(2).map { $0.prefix(2).joined(separator: " ") })
        return parts.joined(separator: "\n")
    }
}

// Only lookup and detailed explanations need the two larger dictionaries.
private final class Database {
    let connection: OpaquePointer

    init(_ name: String) throws {
        let manager = FileManager.default
        let root = try manager.url(for: .cachesDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
        let path = root.appendingPathComponent(name + "-013.sqlite")
        if !manager.fileExists(atPath: path.path) {
            let temporary = root.appendingPathComponent(UUID().uuidString)
            defer { try? manager.removeItem(at: temporary) }
            guard let input = gzopen(Resource.url(name + ".gz").path, "rb") else { throw CocoaError(.fileReadCorruptFile) }
            defer { gzclose(input) }
            guard manager.createFile(atPath: temporary.path, contents: nil) else { throw CocoaError(.fileWriteUnknown) }
            let output = try FileHandle(forWritingTo: temporary)
            defer { try? output.close() }
            var buffer = [UInt8](repeating: 0, count: 65536)
            while true {
                let n = buffer.withUnsafeMutableBytes { (raw: UnsafeMutableRawBufferPointer) in
                    gzread(input, raw.baseAddress, UInt32(raw.count))
                }
                guard n >= 0 else { throw CocoaError(.fileReadCorruptFile) }
                if n == 0 { break }
                try output.write(contentsOf: buffer.prefix(Int(n)))
            }
            try output.synchronize()
            try manager.moveItem(at: temporary, to: path)
        }
        var db: OpaquePointer?
        guard sqlite3_open_v2(path.path, &db, SQLITE_OPEN_READONLY, nil) == SQLITE_OK, let db else {
            sqlite3_close(db)
            throw CocoaError(.fileReadCorruptFile)
        }
        connection = db
    }

    deinit { sqlite3_close(connection) }

    func rows(_ sql: String, _ values: String...) throws -> [[String]] {
        var statement: OpaquePointer?
        guard sqlite3_prepare_v2(connection, sql, -1, &statement, nil) == SQLITE_OK else {
            throw CocoaError(.fileReadCorruptFile)
        }
        defer { sqlite3_finalize(statement) }
        for (i, value) in values.enumerated() {
            let copyString = unsafeBitCast(-1, to: sqlite3_destructor_type.self)
            guard sqlite3_bind_text(statement, Int32(i + 1), value, -1, copyString) == SQLITE_OK else {
                throw CocoaError(.fileReadCorruptFile)
            }
        }
        var results = [[String]]()
        while true {
            let status = sqlite3_step(statement)
            if status == SQLITE_DONE { return results }
            guard status == SQLITE_ROW else { throw CocoaError(.fileReadCorruptFile) }
            results.append((0..<sqlite3_column_count(statement)).map {
                String(cString: sqlite3_column_text(statement, $0))
            })
        }
    }
}

actor DictionaryService {
    private var detailDB: Database?
    private var indexDB: Database?

    func search(_ raw: String, library: StudyLibrary, limit: Int = 18) throws -> [Definition] {
        let query = Resource.key(raw)
        guard !query.isEmpty else { return [] }
        if detailDB == nil { detailDB = try Database("dictionary-details") }
        guard let details = detailDB else { throw CocoaError(.fileReadUnknown) }
        var keys = [String]()
        var match = [String: String]()
        var fallback = [String: Card]()
        func add(_ key: String) {
            if !keys.contains(key) { keys.append(key) }
        }
        let isRussian = query.range(of: "[а-я]", options: .regularExpression) != nil
        if isRussian {
            add(query)
            for row in try details.rows("SELECT k,label FROM forms WHERE f=? ORDER BY length(k) LIMIT 8", query) {
                add(row[0])
                if row[0] != query { match[row[0]] = row[1] }
            }
        } else {
            let found = library.words.filter { $0.value.zh.contains(query) }
            let ordered = found.sorted {
                let first = $0.value.zh.count
                let second = $1.value.zh.count
                return first == second ? $0.key < $1.key : first < second
            }
            ordered.prefix(8).forEach { add($0.key) }
        }
        if indexDB == nil { indexDB = try Database("lexicon") }
        guard let index = indexDB else { throw CocoaError(.fileReadUnknown) }
        let rows: [[String]]
        if isRussian {
            let base = try index.rows("SELECT l.* FROM forms f JOIN lex l ON l.k=f.k WHERE f.f=? ORDER BY length(l.k) LIMIT 8", query)
            let prefix = try index.rows("SELECT * FROM lex WHERE k>=? AND k<? ORDER BY k LIMIT 20", query, query + "\u{ffff}")
            rows = base + prefix
            library.words.keys.filter { $0.hasPrefix(query) }.sorted().prefix(4).forEach(add)
        } else {
            rows = try index.rows("SELECT l.* FROM zh_index z JOIN lex l ON l.k=z.k WHERE z.gram=? AND instr(l.zh,?)>0 ORDER BY length(l.zh),length(l.k) LIMIT 18", String(query.prefix(2)), query)
        }
        for row in rows {
            add(row[0])
            fallback[row[0]] = Card(ru: row[1], zh: row[2], pos: row[3], stress: "", ipa: "", example: [], ids: [])
        }
        var entries = [Definition]()
        for key in keys {
            try Task.checkCancellation()
            let body = try details.rows("SELECT body FROM entries WHERE k=?", key).first?.first
            let note = try body.map { try JSONSerialization.jsonObject(with: Data($0.utf8)) as? [String: Any] ?? [:] } ?? [:]
            let study = library.words[key] ?? fallback[key]
            guard !note.isEmpty || study != nil else { continue }
            let senses = note["senses"] as? [String] ?? []
            let card = Card(ru: study?.ru ?? note["word"] as? String ?? key,
                            zh: study?.zh ?? senses.first ?? "",
                            pos: note["pos"] as? String ?? study?.pos ?? "",
                            stress: note["stress"] as? String ?? study?.stress ?? "",
                            ipa: note["ipa"] as? String ?? study?.ipa ?? "",
                            example: study?.example ?? [], ids: study?.ids ?? [])
            var examples = (note["examples"] as? [[Any]] ?? []).filter { $0.count >= 2 }.map {
                $0.map { String(describing: $0) }
            }
            if card.example.count == 2 { examples.insert(card.example + card.ids, at: 0) }
            entries.append(Definition(id: key, card: card, forms: note["forms"] as? [[String]] ?? [],
                                      senses: senses, labels: ["gender", "aspect", "partner"].compactMap { note[$0] as? String },
                                      examples: examples, matchedForm: match[key] ?? ""))
            if entries.count == limit { break }
        }
        return entries
    }
}

@MainActor
final class Pronunciation {
    private let speech = AVSpeechSynthesizer()
    private var player: AVAudioPlayer?
    private lazy var ranges = (try? Resource.decode([String: [Int]].self, "voice.json")) ?? [:]

    private lazy var daily: [String: [Int]] = {
        let all = (try? Resource.decode([String: [Int]].self, "daily-voice.json")) ?? [:]
        return Dictionary(all.map { (Resource.key($0.key), $0.value) }, uniquingKeysWith: { a, _ in a })
    }()

    func say(_ text: String, slow: Bool = false) {
        player?.stop()
        speech.stopSpeaking(at: .immediate)
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .spokenAudio, options: [.mixWithOthers])
        try? session.setActive(true)
        let key = Resource.key(text)
        let clip = daily[key]
        if let range = clip ?? ranges[key], range.count == 2, range[0] >= 0, range[1] > 0,
           let input = try? FileHandle(forReadingFrom: Resource.url(clip == nil ? "voice.pack" : "daily.mp3")) {
            defer { try? input.close() }
            do {
                try input.seek(toOffset: UInt64(range[0]))
                if let data = try input.read(upToCount: range[1]) {
                    let audio = try AVAudioPlayer(data: data)
                    audio.enableRate = true
                    audio.rate = slow ? 0.72 : 1
                    player = audio
                    if audio.play() { return }
                }
            } catch { /* Fall through to system speech. */ }
        }
        let phrase = AVSpeechUtterance(string: text.replacingOccurrences(of: "\u{301}", with: "", options: .literal))
        phrase.voice = AVSpeechSynthesisVoice(language: "ru-RU")
        phrase.rate = slow ? 0.35 : 0.48
        speech.speak(phrase)
    }
}
