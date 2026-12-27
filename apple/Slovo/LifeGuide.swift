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
                        }.padding(.horizontal, 12).background(.white, in: RoundedRectangle(cornerRadius: 3))
                    }
                }
            }.padding().frame(maxWidth: 1050).frame(maxWidth: .infinity)
        }.background(Color.paper)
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
                        }.buttonStyle(.bordered).disabled(wrong == option.id)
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
                    }.buttonStyle(.borderedProminent)
                }
            }.padding().frame(maxWidth: options.isEmpty ? 830 : 560).frame(maxWidth: .infinity)
        }.background(Color.paper)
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
