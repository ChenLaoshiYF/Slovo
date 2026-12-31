import SwiftUI

struct CaseTable: View {
    let forms: [[String]]
    var generic = false
    @State private var selected: Int?
    @Environment(\.dynamicTypeSize) private var type
    @EnvironmentObject private var store: StudyStore
    static let names = ["主格", "属格", "与格", "宾格", "工具格", "前置格"]
    static let questions = ["кто? что?", "кого? чего?", "кому? чему?", "кого? что?", "кем? чем?", "о ком? о чём?"]
    static let usage = ["谁或什么作主语", "所属或缺少", "给谁、向谁", "动作对象或方向", "和谁、用什么", "地点或谈论对象"]
    static let examples = ["Вот го́род.", "В це́нтре го́рода.", "Мы е́дем к го́роду.", "Я ви́жу го́род.", "За го́родом лес.", "Мы живём в го́роде."]
    static let translations = ["这就是城市。", "在市中心。", "我们正驶向城市。", "我看见了城市。", "城外有片森林。", "我们住在城里。"]

    private func form(_ i: Int, _ number: String) -> String {
        forms.first { $0.count > 1 && $0[0] == number + " · " + Self.names[i] }?[1] ?? "—"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack {
                Text(generic ? "六格速查" : "名词变格").font(.headline)
                Spacer()
                Text(generic ? "点一格看例句" : "点词听读音").font(.caption).foregroundStyle(.secondary)
            }.padding(.bottom, 6)
            Grid(alignment: .leading, horizontalSpacing: 10, verticalSpacing: 0) {
                GridRow {
                    Text("格")
                    Text(generic ? "提问" : "单数")
                    if !generic || type < .xLarge { Text(generic ? "常用场景" : "复数") }
                }.font(.caption).foregroundStyle(.secondary).padding(.bottom, 6)
                ForEach(Self.names.indices, id: \.self) { i in
                    Divider().gridCellUnsizedAxes(.horizontal)
                    GridRow {
                        Text("\(i + 1)  \(Self.names[i])").foregroundStyle(Color.pine).font(.caption.weight(.medium))
                        if generic {
                            Text(Self.questions[i]).font(.system(.subheadline, design: .default))
                            if type < .xLarge { Text(Self.usage[i]).font(.caption).foregroundStyle(.secondary) }
                        } else {
                            cell(form(i, "单数"))
                            cell(form(i, "复数"))
                        }
                    }
                    .frame(minHeight: generic ? 34 : 38, alignment: .leading)
                    .contentShape(Rectangle())
                    .onTapGesture { if generic { selected = selected == i ? nil : i } }
                    .accessibilityAction(named: Text("查看例句")) { if generic { selected = i } }
                }
            }
            if let selected, generic {
                Divider()
                if type >= .xLarge { Text(Self.usage[selected]).font(.caption).foregroundStyle(.secondary) }
                Bilingual(line: [Self.examples[selected], Self.translations[selected]])
            }
        }
    }

    private func cell(_ word: String) -> some View {
        Button { store.pronunciation.say(word) } label: {
            Text(word).font(.system(.subheadline, design: .default)).fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, minHeight: 38, alignment: .leading).contentShape(Rectangle())
        }.buttonStyle(.plain).disabled(word == "—")
    }
}

struct Bilingual: View {
    let line: [String]
    var body: some View {
        if line.count >= 2 {
            HStack(alignment: .top, spacing: 4) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(line[0]).font(.system(.body, design: .default))
                    Text(line[1]).font(.subheadline).foregroundStyle(.secondary)
                    if line.count >= 4, let n = Int(line[2]), n > 0 {
                        HStack {
                            ForEach(Array(line[2...3]), id: \.self) { value in
                                if Int(value) ?? 0 > 0, let link = URL(string: "https://tatoeba.org/en/sentences/show/" + value) {
                                    Link("Tatoeba #\(value)", destination: link).font(.caption2)
                                }
                            }
                        }
                    }
                }.frame(maxWidth: .infinity, alignment: .leading)
                Listen(text: line[0])
            }.padding(.vertical, 6)
        }
    }
}

struct EntrySheet: View {
    let entry: Definition
    @EnvironmentObject private var store: StudyStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text(entry.card.display).font(.system(.headline, design: .default))
                    Spacer()
                    Listen(text: entry.card.ru)
                    Listen(text: entry.card.ru, slow: true)
                }
                Text(([entry.card.ipa, entry.card.pos] + entry.labels).filter { !$0.isEmpty }.joined(separator: " · "))
                    .font(.subheadline).foregroundStyle(Color.pine)
                if !entry.matchedForm.isEmpty { Text("所查词形对应 " + entry.matchedForm).font(.subheadline) }
                Text(entry.card.zh).font(.headline)
                ForEach(entry.senses.indices, id: \.self) { i in
                    if entry.senses[i] != entry.card.zh { Text(entry.senses[i]).font(.subheadline) }
                }
                if entry.forms.contains(where: { $0.first == "单数 · 主格" || $0.first == "复数 · 主格" }) {
                    CaseTable(forms: entry.forms).padding(.vertical, 8)
                } else if !entry.forms.isEmpty {
                    DisclosureGroup("词形变化") {
                        ForEach(entry.forms.indices, id: \.self) { i in
                            let row = entry.forms[i]
                            if row.count > 1 {
                                HStack {
                                    Text(row[0]).font(.caption).foregroundStyle(.secondary)
                                    Spacer()
                                    Text(row[1]).font(.system(.body, design: .default))
                                    Listen(text: row[1])
                                }
                            }
                        }
                    }
                }
                if !entry.examples.isEmpty {
                    Divider()
                    Text("例句").font(.headline)
                    ForEach(entry.examples.indices, id: \.self) { i in Bilingual(line: entry.examples[i]) }
                }
            }.paperPanel().padding(14).frame(maxWidth: 690)
        }.background(SlovoSurface()).navigationTitle("词条").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("完成") { dismiss() } }
                ToolbarItem(placement: .primaryAction) {
                    Button { store.toggle(entry) } label: {
                        Image(systemName: store.record.saved[entry.id] == nil ? "bookmark" : "bookmark.fill")
                    }.accessibilityLabel(store.record.saved[entry.id] == nil ? "加入生词本" : "移出生词本")
                }
            }
    }
}

struct LibraryView: View {
    @Binding var tab: Int
    @EnvironmentObject private var store: StudyStore

    var body: some View {
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 286, maximum: 460), spacing: 14)], spacing: 12) {
                NavigationLink { ProfessionLibrary() } label: {
                    VStack(alignment: .leading, spacing: 9) {
                        Label("专业区", systemImage: "briefcase").font(.headline)
                        Text("航空、电子、材料、医学与人文等").font(.subheadline).foregroundStyle(.secondary)
                        HStack {
                            Text("26 个专业 · 447 个重点术语").font(.caption)
                            Spacer()
                            Image(systemName: "chevron.right").font(.caption)
                        }
                    }.paperPanel()
                }
                ForEach(store.books) { book in
                    Button {
                        store.select(book)
                        tab = 0
                    } label: {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                Text(book.title).font(.headline)
                                Spacer()
                                if store.current?.id == book.id { Image(systemName: "checkmark.circle.fill") }
                            }
                            Text(book.sub).font(.subheadline).foregroundStyle(.secondary)
                            let count = book.words.filter { store.record.memory[$0] != nil }.count
                            ProgressView(value: Double(count), total: Double(max(book.words.count, 1)))
                            Text("已学 \(count) / \(book.words.count)").font(.caption).foregroundStyle(.secondary)
                        }.paperPanel()
                    }.buttonStyle(.plain)
                }
            }.padding(16).frame(maxWidth: 1100).frame(maxWidth: .infinity)
        }.background(SlovoSurface()).navigationTitle("词库").navigationBarTitleDisplayMode(.inline)
    }
}

private struct Discipline: Decodable, Identifiable {
    struct Term: Decodable, Identifiable {
        let id, ru, zh, pos: String
    }
    let id, section, title: String
    let items: [Term]

    func matching(_ key: String) -> [Term] {
        if key.isEmpty || title.contains(key) || section.contains(key) { return items }
        return items.filter { $0.id.contains(key) || Resource.key($0.ru).contains(key) || $0.zh.contains(key) }
    }
}

private struct ProfessionLibrary: View {
    @State private var subjects: [Discipline] = []
    @State private var search = ""
    @State private var failed = false

    var body: some View {
        let key = Resource.key(search)
        let groups = subjects.reduce(into: [String]()) { names, subject in
            if !names.contains(subject.section) { names.append(subject.section) }
        }
        List {
            if failed { Text("专业区资料暂时无法读取。") }
            if key.isEmpty {
                ForEach(groups, id: \.self) { group in
                    Section(group) {
                        ForEach(subjects.filter { $0.section == group }) { subject in
                            NavigationLink {
                                SubjectTerms(subject: subject)
                            } label: {
                                LabeledContent(subject.title, value: "\(subject.items.count) 词")
                            }
                        }
                    }
                }
            } else {
                ForEach(subjects) { subject in
                    let terms = subject.matching(key)
                    if !terms.isEmpty {
                        Section(subject.title) {
                            ForEach(terms) { term in TermLine(subject: subject, term: term) }
                        }
                    }
                }
                if !failed && subjects.allSatisfy({ $0.matching(key).isEmpty }) { Text("没有匹配的术语。") }
            }
        }
        .searchable(text: $search, prompt: "搜专业名称、俄语或中文")
        .navigationTitle("专业区").navigationBarTitleDisplayMode(.inline)
        .task {
            do { subjects = try Resource.decode([Discipline].self, "professions.json") }
            catch { failed = true }
        }
    }
}

private struct SubjectTerms: View {
    let subject: Discipline
    @State private var query = ""

    var body: some View {
        let terms = subject.matching(Resource.key(query))
        List {
            if terms.isEmpty { Text("本专业没有匹配的术语。") }
            ForEach(terms) { term in TermLine(subject: subject, term: term) }
        }
        .navigationTitle(subject.title).navigationBarTitleDisplayMode(.inline)
        .searchable(text: $query, prompt: "在本专业查词")
    }
}

private struct TermLine: View {
    let subject: Discipline
    let term: Discipline.Term
    @EnvironmentObject private var store: StudyStore

    var body: some View {
        HStack(spacing: 6) {
            Button {
                let card = Card(ru: term.ru, zh: term.zh, pos: term.pos, stress: "", ipa: "", example: [], ids: [])
                // Keep a technical meaning distinct from a homograph in the general dictionary.
                store.details = Definition(id: "pro." + subject.id + "." + term.id, card: card, labels: [subject.title])
            } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(term.ru).font(.system(.body, design: .default)).foregroundStyle(.primary)
                    Text(term.pos.isEmpty ? term.zh : term.zh + "  ·  " + term.pos)
                        .font(.subheadline).foregroundStyle(.secondary)
                }.frame(maxWidth: .infinity, minHeight: 46, alignment: .leading).contentShape(Rectangle())
            }.buttonStyle(.plain)
            Listen(text: term.ru)
        }
    }
}

struct SoundLesson: View {
    @EnvironmentObject private var store: StudyStore
    @State private var index = 0
    @State private var selection: Int?
    private let lessons = [
        ("город", "го́род", "重读 о 发 [o]，后一个 о 弱化。"),
        ("вода", "вода́", "重音前的 о 接近 [ɐ]。"),
        ("молоко", "молоко́", "听最后一个 о，注意前两个元音的变化。"),
        ("спасибо", "спаси́бо", "重音在 и 上，词尾的 о 读得轻。"),
        ("окно", "окно́", "开头的 о 轻读，重音落在词尾。"),
        ("книга", "кни́га", "и 前面的 н 要软化，最后的 а 弱读。")
    ]

    var body: some View {
        let (key, marked, tip) = lessons[index]
        let chars = Array(key)
        let correct = Array(marked).firstIndex { String($0).unicodeScalars.contains("\u{301}") }
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("听读音，点出重读元音").font(.headline)
                HStack {
                    Listen(text: key)
                    Listen(text: key, slow: true)
                    Spacer()
                    Text("\(index + 1) / \(lessons.count)").foregroundStyle(.secondary)
                }
                HStack(spacing: 0) {
                    ForEach(chars.indices, id: \.self) { i in
                        let vowel = "аеёиоуыэюя".contains(chars[i])
                        Button { selection = i } label: {
                            Text(String(chars[i])).font(.system(.headline, design: .default))
                                .foregroundStyle(vowel ? Color.pine : Color.primary)
                                .frame(minWidth: vowel ? 44 : 16, minHeight: 50)
                                .background(vowel ? Color.pine.opacity(0.09) : .clear, in: RoundedRectangle(cornerRadius: 11, style: .continuous))
                        }.disabled(!vowel).padding(.horizontal, 2)
                    }
                }.frame(maxWidth: .infinity)
                if let selection {
                    if selection == correct {
                        Text(marked + "  " + (store.card(key)?.ipa ?? "")).font(.title3)
                        Text(tip)
                        Button(index + 1 == lessons.count ? "再练一轮" : "下一个") {
                            self.selection = nil
                            index = (index + 1) % lessons.count
                        }.lakeKey(primary: true)
                    } else { Text("再听一遍，找最清楚的元音。").foregroundStyle(Color.rust) }
                }
            }.paperPanel().padding().frame(maxWidth: 560).frame(maxWidth: .infinity)
        }.background(SlovoSurface()).navigationTitle("重音与发音").navigationBarTitleDisplayMode(.inline)
    }
}

struct History: View {
    @AppStorage("display.gray") private var gray = false
    @EnvironmentObject private var store: StudyStore

    var body: some View {
        List {
            Section {
                Stepper("每日目标  \(store.record.goal) 词",
                        value: Binding(get: { store.record.goal }, set: store.setGoal), in: 1...500)
                HStack {
                    ForEach([10, 20, 50, 100], id: \.self) { n in
                        Button("\(n)") { store.setGoal(n) }.lakeKey(primary: store.record.goal == n)
                    }
                }
                LabeledContent("今日已练", value: "\(store.today) 词")
                LabeledContent("累计已练", value: "\(store.record.memory.count) 词")
            }
            Section("显示") {
                Toggle("工程灰阶", isOn: $gray)
                    .accessibilityHint("打开后改用纯色面板，关闭恢复毛玻璃。")
            }
            NavigationLink("最近练过") {
                List {
                    if store.record.memory.isEmpty { Text("练完第一个词，就会在这里看到记录。") }
                    ForEach(store.record.memory.keys.sorted {
                        (store.record.memory[$0]?.last ?? .distantPast) > (store.record.memory[$1]?.last ?? .distantPast)
                    }, id: \.self) { key in
                        if let item = store.record.memory[key] {
                            Button { Task { await store.explain(key) } } label: {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text(store.card(key)?.display ?? key).font(.headline)
                                        Text(item.due > Date() ? "下次复习 " + item.due.formatted(date: .numeric, time: .shortened) : "已到复习时间")
                                            .font(.caption).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Text(item.retention(at: Date()), format: .percent.precision(.fractionLength(0)))
                                }
                            }
                        }
                    }
                }.navigationTitle("最近练过").safeAreaInset(edge: .bottom) {
                    Text("百分比为根据复习记录估算的当前回忆率。").font(.caption).padding(8).lakePanel(14)
                }
            }
            NavigationLink("陪练模型") { TutorSettings() }
            NavigationLink("词库与摄影来源") {
                List {
                    Section("词典与例句") {
                        Text("词汐自编 21 册词表。中文维基词典与 Kaikki、OpenRussian 的释义与变格经整理后按 CC BY-SA 4.0 提供。OpenCorpora 词形索引遵循 CC BY-SA 3.0。Tatoeba 例句遵循 CC BY 2.0 FR，译对编号链接到原作者。词书录音为 Piper Denis 合成。")
                        Link("中文维基词典 · Kaikki", destination: URL(string: "https://kaikki.org/zhwiktionary/俄语/index.html")!)
                        Link("OpenRussian", destination: URL(string: "https://en.openrussian.org/dictionary-data")!)
                        Link("OpenCorpora", destination: URL(string: "https://opencorpora.org/dict.php")!)
                        Link("Tatoeba · CC BY 2.0 FR", destination: URL(string: "https://creativecommons.org/licenses/by/2.0/fr/")!)
                        ForEach(["CC-BY-SA-3.0", "CC-BY-SA-4.0"], id: \.self) { name in
                            NavigationLink(name) {
                                ScrollView { Text((try? String(contentsOf: Resource.url(name + ".txt"), encoding: .utf8)) ?? "").padding() }
                            }
                        }
                    }
                    Section("摄影") {
                        ForEach(store.photos) { photo in
                            if let url = URL(string: photo.url) { Link(photo.title + " · " + photo.author + " · " + photo.license, destination: url) }
                        }
                    }
                }.navigationTitle("资料来源")
            }
        }.scrollContentBackground(.hidden).background(SlovoSurface()).navigationTitle("我的").navigationBarTitleDisplayMode(.inline)
    }
}
