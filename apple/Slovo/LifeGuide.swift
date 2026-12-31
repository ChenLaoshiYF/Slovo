import SwiftUI

private struct Situation: Decodable, Identifiable {
    let title, question, prompt, reply, translation: String
    var id: String { title }

    init(from decoder: Decoder) throws {
        var row = try decoder.unkeyedContainer()
        title = try row.decode(String.self)
        question = try row.decode(String.self)
        prompt = try row.decode(String.self)
        reply = try row.decode(String.self)
        translation = try row.decode(String.self)
    }

    func contains(_ query: String) -> Bool {
        query.isEmpty || Resource.key([title, question, prompt, reply, translation].joined(separator: " ")).contains(query)
    }
}

private struct Topic: Decodable, Identifiable {
    let id, name, tip: String
    let items: [Situation]
}

struct LifeGuideView: View {
    @State private var topics = [Topic]()
    @State private var search = ""
    @State private var group = ""
    @State private var bookmarks = Set(UserDefaults.standard.stringArray(forKey: "life.saved") ?? [])

    var body: some View {
        let query = Resource.key(search)
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Picker("场景", selection: $group) {
                    Text("全部场景").tag("")
                    Text("收藏").tag("saved")
                    ForEach(topics) { topic in Text(topic.name).tag(topic.id) }
                }.pickerStyle(.menu)
                let sections = topics.filter { group.isEmpty || group == "saved" || group == $0.id }
                let choices = sections.map { topic in
                    topic.items.filter { item in
                        (group != "saved" || bookmarks.contains(item.id)) &&
                            (Resource.key(topic.name).contains(query) || item.contains(query))
                    }
                }
                if choices.allSatisfy({ $0.isEmpty }) {
                    Text(group == "saved" ? "在对话中轻点书签即可收藏。" : "没找到匹配的场景。")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
                ForEach(sections.indices, id: \.self) { i in
                    if !choices[i].isEmpty {
                        Text(sections[i].name).font(.headline)
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 280), spacing: 20)], spacing: 0) {
                            ForEach(choices[i]) { item in
                                NavigationLink {
                                    LifeDialogue(item: item, topic: sections[i], bookmarks: $bookmarks)
                                } label: {
                                    HStack(spacing: 10) {
                                        VStack(alignment: .leading, spacing: 4) {
                                            Text(item.title).font(.subheadline.weight(.medium))
                                            Text(item.question).font(.system(.subheadline, design: .default))
                                                .foregroundStyle(.secondary).lineLimit(1)
                                        }
                                        Spacer(minLength: 0)
                                        Image(systemName: bookmarks.contains(item.id) ? "bookmark.fill" : "chevron.right")
                                            .font(.caption).foregroundStyle(Color.pine)
                                    }.padding(.vertical, 9).contentShape(Rectangle())
                                }.buttonStyle(.plain)
                            }
                        }.padding(.horizontal, 12).lakePanel(19)
                    }
                }
            }.padding().frame(maxWidth: 1050).frame(maxWidth: .infinity)
        }.background(SlovoSurface())
            .searchable(text: $search, prompt: "搜场景、中文或俄语")
            .navigationTitle("在俄生活").navigationBarTitleDisplayMode(.inline)
            .onAppear {
                if topics.isEmpty { topics = (try? Resource.decode([Topic].self, "life-guide.json")) ?? [] }
            }
    }
}

private struct LifeDialogue: View {
    let item: Situation
    let topic: Topic
    @Binding var bookmarks: Set<String>
    @EnvironmentObject private var store: StudyStore
    @State private var options = [Situation]()
    @State private var wrong: String?
    @State private var correct = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if !options.isEmpty {
                    Text("听一句，选意思").font(.headline)
                    HStack { Listen(text: item.question); Listen(text: item.question, slow: true) }
                    ForEach(options) { option in
                        Button {
                            if option.id == item.id { correct = true; options = [] }
                            else { wrong = option.id }
                        } label: {
                            Text(option.prompt).frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                                .foregroundStyle(wrong == option.id ? Color.rust : Color.pine)
                        }.lakeKey().disabled(wrong == option.id)
                    }
                    if wrong != nil { Text("再听一遍，注意关键词。").font(.subheadline).foregroundStyle(Color.rust) }
                    Button("看原文") { options = [] }
                } else {
                    if correct { Text("答对了").font(.headline).foregroundStyle(Color.pine) }
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 280), alignment: .topLeading)], spacing: 14) {
                        line("你可以说", item.question, item.prompt)
                        line("对方可能会说", item.reply, item.translation)
                    }
                    Text(topic.tip).font(.subheadline).foregroundStyle(.secondary)
                    Button("练这句") {
                        let others = topic.items.filter { $0.id != item.id }.shuffled().prefix(2)
                        options = (Array(others) + [item]).shuffled()
                        wrong = nil
                        correct = false
                        store.pronunciation.say(item.question)
                    }.lakeKey(primary: true)
                }
            }.padding().frame(maxWidth: options.isEmpty ? 830 : 560).frame(maxWidth: .infinity)
        }.background(SlovoSurface())
            .navigationTitle(options.isEmpty ? item.title : topic.name).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                Button {
                    if bookmarks.contains(item.id) { bookmarks.remove(item.id) }
                    else { bookmarks.insert(item.id) }
                    UserDefaults.standard.set(Array(bookmarks), forKey: "life.saved")
                } label: {
                    Image(systemName: bookmarks.contains(item.id) ? "bookmark.fill" : "bookmark")
                }.accessibilityLabel(bookmarks.contains(item.id) ? "取消收藏" : "收藏")
            }
    }

    private func line(_ label: String, _ russian: String, _ chinese: String) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(label).font(.caption).foregroundStyle(.secondary)
                Spacer()
                Listen(text: russian)
                Listen(text: russian, slow: true)
            }
            Text(russian).font(.system(.headline, design: .default)).textSelection(.enabled)
            Text(chinese).foregroundStyle(.secondary)
        }.paperPanel()
    }
}

struct DailyLine: Decodable, Identifiable {
    let topic, ru, zh: String
    var id: String { ru }
    private static func key(_ text: String) -> String {
        Resource.key(text).filter { $0.isLetter || $0.isNumber }
    }
    static let all: [DailyLine] = (try? Resource.decode([DailyLine].self, "daily.json")) ?? []
    static let topics = all.reduce(into: [String]()) { if !$0.contains($1.topic) { $0.append($1.topic) } }
    static func matches(_ query: String, topic: String? = nil) -> [DailyLine] {
        let key = Self.key(query)
        let candidates = topic == nil ? all : all.filter { $0.topic == topic }
        if key.isEmpty { return query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? candidates : [] }
        var exact: [DailyLine] = []
        var other: [DailyLine] = []
        for row in candidates {
            let ru = Self.key(row.ru), zh = Self.key(row.zh)
            if ru == key || zh == key { exact.append(row) }
            else if ru.contains(key) || zh.contains(key) || Self.key(row.topic).contains(key) { other.append(row) }
        }
        return exact + other
    }
}

struct DailyRow: View {
    let item: DailyLine
    let hide: Bool
    @State private var shown = false
    var body: some View {
        HStack(alignment: .top, spacing: 6) {
            VStack(alignment: .leading, spacing: 5) {
                Text(item.topic).font(.caption).foregroundStyle(.secondary)
                Text(item.ru).font(.body).textSelection(.enabled)
                if !hide || shown {
                    Text(item.zh).font(.subheadline).foregroundStyle(.secondary).textSelection(.enabled)
                }
                if hide {
                    Button { shown.toggle() } label: {
                        Text(shown ? "收起译文" : "看中文")
                            .font(.subheadline).frame(minWidth: 64, minHeight: 44, alignment: .leading)
                            .contentShape(Rectangle())
                    }.buttonStyle(.borderless)
                     .accessibilityIdentifier("answer-" + item.ru)
                }
            }.frame(maxWidth: .infinity, alignment: .leading)
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 0) { Listen(text: item.ru); Listen(text: item.ru, slow: true) }
                VStack(spacing: 0) { Listen(text: item.ru); Listen(text: item.ru, slow: true) }
            }.foregroundStyle(Color.pine)
        }.padding(.vertical, 5)
        .onChange(of: hide) { _, _ in shown = false }
    }
}

struct DailyPage: View {
    @State private var phrase: String
    @State private var topic: String?
    @State private var hide = false
    @FocusState private var typing: Bool
    @Environment(\.dynamicTypeSize) private var textSize
    init(seed: String = "") { _phrase = State(initialValue: seed) }
    var body: some View {
        let rows = DailyLine.matches(phrase, topic: topic)
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass").foregroundStyle(.secondary).accessibilityHidden(true)
                TextField("场景、中文或俄语", text: $phrase)
                    .focused($typing).submitLabel(.search).onSubmit { typing = false }
                    .textInputAutocapitalization(.never).autocorrectionDisabled()
                    .accessibilityIdentifier("daily-search")
                if !phrase.isEmpty {
                    Button { phrase = "" } label: {
                        Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                            .frame(width: 44, height: 44).contentShape(Rectangle())
                    }.accessibilityLabel("清空搜索")
                }
            }.padding(.leading, 12).frame(minHeight: 44)
             .lakePanel(20)
             .padding(.horizontal, 14).padding(.top, 6)
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 10) { topics; Spacer(); total(rows.count); mask }
                VStack(alignment: .leading, spacing: 0) { topics; HStack { total(rows.count); Spacer(); mask } }
            }.padding(.horizontal, 14).padding(.vertical, 3)
            Divider()
            results(rows)
        }.frame(maxWidth: 1080)
         .navigationTitle("生活口语").navigationBarTitleDisplayMode(.inline)
         .toolbar(.visible, for: .navigationBar)
    }

    private func total(_ count: Int) -> some View {
        Text("\(count) 句").font(.caption.monospacedDigit()).foregroundStyle(.secondary).fixedSize()
    }

    private var mask: some View {
        Button { typing = false; hide.toggle() } label: {
            Label(hide ? "显示译文" : "遮住译文", systemImage: hide ? "eye" : "eye.slash")
                .font(.subheadline).fixedSize(horizontal: true, vertical: false)
                .padding(.horizontal, 6).frame(minHeight: 44).contentShape(Rectangle())
        }.buttonStyle(.plain).foregroundStyle(Color.pine)
         .accessibilityLabel(hide ? "显示译文" : "遮住译文")
         .accessibilityIdentifier("daily-mask")
    }

    private var topics: some View {
        Menu {
            Button("全部场景") { topic = nil }
            ForEach(DailyLine.topics, id: \.self) { label in
                Button(label) { topic = label }
            }
        } label: {
            Label(topic ?? "全部场景", systemImage: "line.3.horizontal.decrease")
                .labelStyle(.titleAndIcon).frame(minHeight: 44)
        }
    }

    @ViewBuilder
    private func results(_ rows: [DailyLine]) -> some View {
        if rows.isEmpty {
            ContentUnavailableView {
                Label("没有找到这句话", systemImage: "magnifyingglass")
            } actions: {
                Button("查看全部场景") { typing = false; topic = nil; phrase = "" }
            }
        } else {
            ScrollView {
                LazyVGrid(columns: textSize.isAccessibilitySize ? [GridItem(.flexible())] : [GridItem(.adaptive(minimum: 288), spacing: 24, alignment: .topLeading)], alignment: .leading, spacing: 6) {
                    ForEach(rows) { row in
                        VStack(spacing: 4) {
                            DailyRow(item: row, hide: hide)
                            Divider()
                        }
                    }
                }.padding(.horizontal, 14).padding(.vertical, 6)
            }.scrollDismissesKeyboard(.interactively)
        }
    }
}
