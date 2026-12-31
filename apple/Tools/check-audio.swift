import Foundation
import AVFoundation
import CryptoKit

struct Line: Decodable {
    let topic, ru, zh: String
    let start, size: Int
}
let path = URL(fileURLWithPath: CommandLine.arguments[1])
let audio = try Data(contentsOf: path.appendingPathComponent("daily.mp3"))
let sha = SHA256.hash(data: audio).map { String(format: "%02x", $0) }.joined()
precondition(sha == "b600b4320c5bc14fbbb131cf0bc49856cbdef2955aa410332efb83632912e229")
let rows = try JSONDecoder().decode([Line].self, from: Data(contentsOf: path.appendingPathComponent("daily.json")))
let clips = try JSONDecoder().decode([String:[Int]].self, from: Data(contentsOf: path.appendingPathComponent("daily-voice.json")))
precondition(rows.count == 256 && clips.count == 382)
for row in rows {
    precondition(!row.ru.isEmpty && !row.zh.isEmpty && !row.topic.isEmpty)
    precondition(clips[row.ru] == [row.start, row.size])
}
for (_,range) in clips {
    let data = audio.subdata(in: range[0]..<(range[0]+range[1]))
    let source = try AVAudioPlayer(data: data)
    precondition(source.duration > 0.1 && source.numberOfChannels > 0)
}
print("PASS \(clips.count) AVAudioPlayer clips, \(rows.count) bilingual lines and \(Set(rows.map(\.topic)).count) categories")

