import SwiftUI

extension Color {
    static let pine = Color(red: 31/255, green: 95/255, blue: 168/255)
    static let rust = Color(red: 31/255, green: 35/255, blue: 40/255)
    static let paper = Color(red: 236/255, green: 238/255, blue: 240/255)
}

/// The wallpaper is independent of scroll views and never intercepts touches.
struct SlovoSurface: View {
    @AppStorage("display.gray") private var gray = false
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    private static let shore = UIImage(contentsOfFile: Resource.url("karelia_shore.webp").path)

    var body: some View {
        ZStack {
            Color.paper
            if !gray && !reduceTransparency, let photo = Self.shore {
                GeometryReader { proxy in
                    Image(uiImage: photo).resizable().scaledToFill()
                        .frame(width: proxy.size.width, height: proxy.size.height)
                        .saturation(0.14).blur(radius: 18, opaque: true)
                        .opacity(0.22).clipped()
                }
            }
        }.ignoresSafeArea().allowsHitTesting(false).accessibilityHidden(true)
    }
}

extension View {
    func paperPanel() -> some View {
        padding(12).frame(maxWidth: .infinity, alignment: .leading)
            .background(.background, in: RoundedRectangle(cornerRadius: 3, style: .continuous))
    }
}

@main
struct SlovoApp: App {
    @StateObject private var store = StudyStore()
    @StateObject private var tutor = Tutor()
    @State private var tab = 0

    var body: some Scene {
        WindowGroup {
            Group {
                if store.isReady {
                    TabView(selection: $tab) {
                        NavigationStack { Desk(tab: $tab) }
                            .tabItem { Label("学习", systemImage: "book") }.tag(0)
                        NavigationStack { LibraryView(tab: $tab) }
                            .tabItem { Label("词库", systemImage: "books.vertical") }.tag(1)
                        NavigationStack { Conversation() }
                            .tabItem { Label("俄语陪练", systemImage: "bubble.left.and.bubble.right") }.tag(2)
                        NavigationStack { History() }
                            .tabItem { Label("我的", systemImage: "person") }.tag(3)
                    }
                } else {
                    ProgressView("打开词库").task { await store.start() }
                }
            }
            .tint(.pine)
            .preferredColorScheme(.light)
            .buttonBorderShape(.roundedRectangle(radius: 3))
            .monospacedDigit()
            .sheet(item: $store.details) { entry in
                NavigationStack { EntrySheet(entry: entry) }
            }
            .alert("词汐", isPresented: Binding(get: { store.error != nil }, set: { if !$0 { store.error = nil } })) {
                if !store.isReady { Button("重试") { Task { await store.start() } } }
                Button("知道了", role: .cancel) {}
            } message: { Text(store.error ?? "") }
            .environmentObject(store)
            .environmentObject(tutor)
        }
    }
}

struct Listen: View {
    @EnvironmentObject private var store: StudyStore
    let text: String
    var slow = false
    var body: some View {
        Button { store.pronunciation.say(text, slow: slow) } label: {
            Image(systemName: slow ? "tortoise" : "speaker.wave.2")
                .frame(minWidth: 44, minHeight: 44).contentShape(Rectangle())
        }.buttonStyle(.borderless).accessibilityLabel((slow ? "慢速朗读 " : "朗读 ") + text)
    }
}

struct Desk: View {
    @Binding var tab: Int
    @EnvironmentObject private var store: StudyStore
    @EnvironmentObject private var tutor: Tutor
    @Environment(\.accessibilityReduceMotion) private var reduced
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.scenePhase) private var phase
    @State private var expanded = false
    @State private var query = ""
    @State private var results = [Definition]()
    @State private var everyday: [DailyLine] = []
    @State private var searchState = ""
    @State private var showAnswer = false
    @State private var choices = [String]()
    @State private var rejected = Set<String>()
    @FocusState private var focus: Bool
    @Namespace private var searchTransition

    var body: some View {
        GeometryReader { proxy in
            ZStack {
                SlovoSurface()
                if expanded {
                    searchOverlay(proxy.size)
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 16) {
                            searchBar
                            if proxy.size.width >= 720 && !typeSize.isAccessibilitySize {
                                let portrait = proxy.size.height > proxy.size.width
                                if portrait {
                                    Landscape(index: store.today, height: min(258, proxy.size.height * 0.18))
                                }
                                HStack(alignment: .top, spacing: 16) {
                                    VStack(alignment: .leading, spacing: 12) {
                                        if !portrait { Landscape(index: store.today) }
                                        review
                                        if portrait { queuePreview }
                                    }
                                    reference.frame(width: min(392, proxy.size.width * 0.41))
                                }
                                if portrait { CourseShelf() }
                            } else {
                                Landscape(index: store.today)
                                review
                                reference
                            }
                        }
                        .padding(.horizontal, 12).padding(.vertical, 12)
                        .frame(maxWidth: 1060).frame(maxWidth: .infinity)
                    }.transition(.opacity)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(expanded ? .hidden : .visible, for: .tabBar)
        .onChange(of: store.details?.id) { _, id in
            if expanded { focus = id == nil }
        }
        .onChange(of: phase) { _, value in if value == .active && store.queue.isEmpty { store.fill() } }
        .onChange(of: store.record.book) { _, _ in resetCard() }
        .onChange(of: store.queue.first) { _, _ in resetCard() }
        .task(id: expanded ? query : "") {
            results = []
            everyday = []
            searchState = ""
            guard expanded, !Resource.key(query).isEmpty else { return }
            do {
                try await Task.sleep(for: .milliseconds(180))
                everyday = Array(DailyLine.matches(query).prefix(3))
                searchState = "正在查本地词典…"
                let items = try await store.dictionary.search(query, library: store.library)
                try Task.checkCancellation()
                results = items
                searchState = items.isEmpty && everyday.isEmpty ? "暂时没查到，试试原形或中文释义。" : ""
            } catch is CancellationError {
                return
            } catch { searchState = "词典暂时无法读取，请检查剩余空间。" }
        }
    }

    private func openChat() {
        tutor.draft = query
        focus = false
        expanded = false
        query = ""
        tab = 2
    }

    private var searchBar: some View {
        HStack(spacing: 14) {
            Button {
                withAnimation(reduced ? nil : .linear(duration: 0.12)) { expanded = true }
            } label: {
                HStack {
                    Image(systemName: "magnifyingglass")
                    Text("查俄语或中文")
                    Spacer()
                }.foregroundStyle(.secondary).padding(.horizontal, 14).frame(minHeight: 46)
                    .background(.white, in: RoundedRectangle(cornerRadius: 3))
                    .matchedGeometryEffect(id: "search", in: searchTransition)
            }.buttonStyle(.plain)
            Button(action: openChat) { Label("问 AI", systemImage: "bubble.left").font(.subheadline.weight(.medium)) }
                .frame(minHeight: 44)
        }
    }

    private func closeSearch() {
        focus = false
        withAnimation(reduced ? nil : .linear(duration: 0.12)) {
            expanded = false
            query = ""
            results = []
        }
    }

    private func searchOverlay(_ size: CGSize) -> some View {
        let width = max(0, min(584, size.width - 36))
        let midpoint = max(30, min(size.height - 32, max(110, size.height * 0.55)))
        let hintHeight = max(0, min(220, midpoint - 38))
        return ZStack(alignment: .topLeading) {
            Color.clear.contentShape(Rectangle()).onTapGesture(perform: closeSearch)
            if hintHeight >= 36 {
                suggestions.frame(width: width, height: hintHeight, alignment: .bottom)
                    .position(x: size.width / 2, y: midpoint - 32 - hintHeight / 2)
                    .transition(.opacity)
            }
            HStack(spacing: 6) {
                Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                TextField("查俄语或中文", text: $query).focused($focus)
                    .autocorrectionDisabled().textInputAutocapitalization(.never)
                    .submitLabel(.search)
                    .onSubmit {
                        if let first = results.first { store.details = first }
                        else { focus = true }
                    }
                if !query.isEmpty {
                    Button { query = "" } label: {
                        Image(systemName: "xmark.circle.fill").frame(minWidth: 32, minHeight: 44)
                    }.accessibilityLabel("清空")
                }
                Button(action: openChat) {
                    Image(systemName: "bubble.left").frame(minWidth: 36, minHeight: 44)
                }.accessibilityLabel("问 AI")
                Button(action: closeSearch) {
                    Image(systemName: "chevron.up").frame(minWidth: 36, minHeight: 44)
                }.accessibilityLabel("收起搜索").keyboardShortcut(.cancelAction)
            }
            .padding(.leading, 14).padding(.trailing, 6)
            .frame(width: width).frame(minHeight: 50)
            .background(.white, in: RoundedRectangle(cornerRadius: 3))
            .matchedGeometryEffect(id: "search", in: searchTransition)
            .position(x: size.width / 2, y: midpoint)
        }
        .task { await Task.yield(); focus = true }
        .accessibilityAction(.escape) { closeSearch() }
    }

    @ViewBuilder private var suggestions: some View {
        if query.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 16) {
                    ForEach(["занимает", "города", "城市", "экзамен"], id: \.self) { word in
                        Button(word) { query = word }.font(.subheadline).frame(minHeight: 44)
                    }
                }
            }.fixedSize(horizontal: false, vertical: true)
        } else if !searchState.isEmpty && everyday.isEmpty {
            Text(searchState).font(.footnote).foregroundStyle(.secondary)
        } else {
            ScrollView {
                LazyVStack(spacing: 0) {
                    if !everyday.isEmpty && (results.isEmpty || query.count >= 5) {
                        ForEach(everyday) { row in DailyRow(item: row, hide: false); Divider() }
                    }
                    ForEach(results) { item in
                        Button { store.details = item } label: {
                            HStack(spacing: 10) {
                                Text(item.card.display).font(.system(.body, design: .default)).foregroundStyle(Color.pine)
                                Text(item.card.zh).foregroundStyle(.secondary).lineLimit(1).font(.subheadline)
                                Spacer(minLength: 0)
                            }.frame(minHeight: 44).contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                    if !results.isEmpty && query.count < 5 {
                        ForEach(everyday) { row in DailyRow(item: row, hide: false); Divider() }
                    }
                }
            }
            .frame(maxHeight: everyday.isEmpty ? CGFloat(results.count) * 44 : .infinity)
            .scrollDismissesKeyboard(.never)
        }
    }

    private func resetCard() {
        showAnswer = false
        choices = []
        rejected = []
    }

    private func makeChoices(for target: Card) {
        func meanings(_ value: String) -> Set<String> {
            let parts = value.components(separatedBy: CharacterSet(charactersIn: "，、；;,/（）()"))
            return Set(parts.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty })
        }
        var used = meanings(target.zh)
        var pool = Array(store.queue.dropFirst().prefix(16))
        pool += Array((store.current?.words ?? []).prefix(96))
        pool += Array((store.library.books.first?.words ?? []).prefix(32))
        // Prefer the same part of speech. Repeated translations would give two correct answers.
        let cards = Set(pool).compactMap { store.card($0) }.shuffled()
        var next = [target.zh]
        for samePart in [true, false] {
            for other in cards where (other.pos == target.pos) == samePart && other.ru != target.ru {
                let otherMeanings = meanings(other.zh)
                guard !otherMeanings.isEmpty, used.isDisjoint(with: otherMeanings) else { continue }
                next.append(other.zh)
                used.formUnion(otherMeanings)
                if next.count == 3 {
                    choices = next.shuffled()
                    return
                }
            }
        }
        showAnswer = true
    }

    @ViewBuilder private func translationChoices(_ card: Card) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            ForEach(choices, id: \.self) { option in
                let missed = rejected.contains(option)
                Button {
                    if option == card.zh { showAnswer = true }
                    else { rejected.insert(option) }
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: missed ? "xmark" : "square")
                            .frame(width: 20).accessibilityHidden(true)
                        Text(option).multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                        Spacer(minLength: 0)
                    }.frame(minHeight: 44).contentShape(Rectangle())
                }
                .foregroundStyle(missed ? Color.secondary : Color.pine)
                .disabled(missed)
                .accessibilityIdentifier(option == card.zh ? "meaning-right" : "meaning-other")
                if option != choices.last { Divider() }
            }
            if !rejected.isEmpty {
                Text("再选一次，稍后会重练这个词。").font(.footnote).foregroundStyle(.secondary)
                    .accessibilityIdentifier("meaning-retry")
            }
        }.paperPanel()
    }

    private var review: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Button { tab = 1 } label: {
                    HStack(spacing: 4) { Text(store.current?.title ?? "词库"); Image(systemName: "chevron.down") }
                }
                Spacer()
                Text("今天 \(store.today) / \(store.record.goal)").foregroundStyle(.secondary).monospacedDigit()
            }.font(.subheadline)
            if let key = store.queue.first, let card = store.card(key) {
                VStack(spacing: 8) {
                    Text(card.display).font(.system(.headline, design: .default)).multilineTextAlignment(.center)
                        .minimumScaleFactor(0.76).lineLimit(2).padding(.top, 6)
                    HStack(spacing: 2) {
                        if !card.ipa.isEmpty { Text(card.ipa).foregroundStyle(.secondary).padding(.trailing, 4) }
                        Listen(text: card.ru)
                        Listen(text: card.ru, slow: true)
                    }
                    if showAnswer {
                        Divider()
                        HStack {
                            Text(card.pos).font(.caption).foregroundStyle(.secondary)
                            Text(card.zh).font(.headline).lineLimit(4)
                            Spacer()
                            Button("详解") { Task { await store.explain(key) } }.font(.subheadline)
                        }
                        if card.example.count == 2 { Bilingual(line: card.example + card.ids) }
                    }
                }.frame(maxWidth: .infinity).paperPanel()
                if !choices.isEmpty && !showAnswer { translationChoices(card) }
                HStack(spacing: 8) {
                    if showAnswer {
                        if rejected.isEmpty {
                            gradeButton("忘了", 0, key)
                            gradeButton("模糊", 1, key)
                            gradeButton("我认识", 2, key)
                        } else {
                            gradeButton("稍后再练", 0, key)
                        }
                    } else {
                        if choices.isEmpty {
                            Button { makeChoices(for: card) } label: {
                                Text("看选项").frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
                            }.background(.white, in: RoundedRectangle(cornerRadius: 4, style: .continuous))
                                .accessibilityIdentifier("review-options")
                        }
                        Button {
                            withAnimation(reduced ? nil : .linear(duration: 0.1)) { showAnswer = true }
                        } label: {
                            Text("看释义").frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
                        }.background(.white, in: RoundedRectangle(cornerRadius: 4, style: .continuous))
                        if choices.isEmpty { gradeButton("我认识", 2, key) }
                    }
                }
            } else {
                VStack(alignment: .leading, spacing: 10) {
                    Text(store.current?.words.isEmpty == true ? "还没收藏单词" : "这轮练完了").font(.headline)
                    if store.current?.words.contains(where: { store.record.memory[$0] == nil }) == true {
                        Button("再学 5 个") { store.fill(extra: 5) }
                    } else { Button("换一本词书") { tab = 1 } }
                }.paperPanel()
            }
        }.frame(maxWidth: .infinity)
    }

    private func gradeButton(_ title: String, _ score: Int, _ key: String) -> some View {
        Button { resetCard(); store.grade(key, score) } label: {
            Text(title).frame(maxWidth: .infinity, minHeight: 44).contentShape(Rectangle())
        }
        .foregroundStyle(score == 2 ? Color.white : (score == 0 ? Color.rust : Color.pine))
        .background(score == 2 ? Color.pine : Color.white, in: RoundedRectangle(cornerRadius: 4, style: .continuous))
    }

    private var queuePreview: some View {
        let upcoming = Array(store.queue.dropFirst().prefix(4))
        let recent = store.record.memory.sorted { $0.value.last > $1.value.last }.prefix(4).map(\.key)
        let items = upcoming.isEmpty ? recent : upcoming
        return VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(upcoming.isEmpty ? "最近复习" : "接下来").font(.subheadline.weight(.semibold))
                Spacer()
                Text(upcoming.isEmpty ? "今天 \(store.today) 词" : "本轮还剩 \(store.queue.count) 词")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            ForEach(items, id: \.self) { key in
                if let card = store.card(key) {
                    Divider()
                    HStack(spacing: 8) {
                        Button {
                            Task { await store.explain(key) }
                        } label: {
                            HStack {
                                Text(card.display).font(.body).multilineTextAlignment(.leading)
                                Spacer()
                                Text(card.pos).font(.footnote).foregroundStyle(.secondary).lineLimit(1)
                            }.frame(minHeight: 44).contentShape(Rectangle())
                        }.buttonStyle(.plain)
                        Listen(text: card.ru)
                    }
                }
            }
            if items.isEmpty {
                Button("选择词书") { tab = 1 }.frame(minHeight: 44)
            }
        }.paperPanel()
    }

    private var reference: some View {
        VStack(alignment: .leading, spacing: 8) {
            NavigationLink { CoursePage(pitfalls: false) } label: {
                Label("中文学俄语", systemImage: "flag")
                Spacer()
                Text("36 关").font(.caption).foregroundStyle(.secondary)
                Image(systemName: "chevron.right").font(.caption)
            }.frame(minHeight: 44).accessibilityIdentifier("open-course")
            Divider()
            NavigationLink { CoursePage(pitfalls: true) } label: {
                Label("俄语易错点", systemImage: "scope")
                Spacer()
                Text("100 题").font(.caption).foregroundStyle(.secondary)
                Image(systemName: "chevron.right").font(.caption)
            }.frame(minHeight: 44)
            Divider()
            CaseTable(forms: [], generic: true)
            Divider()
            NavigationLink { SoundLesson() } label: {
                Label("重音与发音", systemImage: "waveform")
                Spacer()
                Image(systemName: "chevron.right").font(.caption)
            }.frame(minHeight: 44)
            Divider()
            NavigationLink { DailyPage() } label: {
                Label("生活口语", systemImage: "quote.bubble")
                Spacer()
                Text("256 句").font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                Image(systemName: "chevron.right").font(.caption)
            }.accessibilityIdentifier("daily-open").frame(minHeight: 44)
            Divider()
            NavigationLink { LifeGuideView() } label: {
                Label("在俄生活", systemImage: "map")
                Spacer()
                Image(systemName: "chevron.right").font(.caption)
            }.frame(minHeight: 44)
        }.paperPanel()
    }
}

struct Landscape: View {
    let index: Int
    var height: CGFloat = 118
    @EnvironmentObject private var store: StudyStore

    var body: some View {
        if !store.photos.isEmpty {
            let photo = store.photos[index % store.photos.count]
            GeometryReader { proxy in
                ZStack(alignment: .bottomLeading) {
                    if let image = UIImage(contentsOfFile: Resource.url(photo.id + ".webp").path) {
                        Image(uiImage: image).resizable().scaledToFill()
                            .frame(width: proxy.size.width, height: proxy.size.height).clipped()
                    }

                    Text(photo.title).font(.caption.weight(.medium)).foregroundStyle(.primary).padding(8).background(Color.paper)
                }.id(photo.id).transition(.opacity)
            }.frame(height: height).clipShape(RoundedRectangle(cornerRadius: 3))
            .animation(.linear(duration: 0.1), value: photo.id)
        }
    }
}
