import { LengthMetrics } from '@kit.ArkUI';
import { preferences } from '@kit.ArkData';
import { util } from '@kit.ArkTS';
import { Card, Book, Library, Lexicon, Progress, Turn, CASES, NOTES, QUESTIONS, ROLES, queue, schedule, context, Subject, Term, findTerms } from '../model/Learning';
import { Coach, SERVICES } from '../model/Coach';
import { Voice } from '../model/Voice';
import { Lessons, SECTIONS } from './Lessons';

const INK = '#1F2328';
const SUB = '#565F69';
const TEAL = '#1F5FA8';
const PAPER = '#ECEEF0';
const MIST = '#F4F5F6';
const RUST = '#1F2328';
const RULE = '#C3C7CC';
const TABS: string[] = ['学习', '斩词', '陪练'];
const STUDY_SECTIONS: string[] = SECTIONS.concat(['专业词库']);
const SAMPLES: string[] = ['在咖啡馆点一杯茶', '讲讲这个词的用法', '我明天坐火车去莫斯科。', '帮我改写这句话'];
const BLANK: Card = {
  key: '', word: '', meaning: '', pos: '', ipa: '', ru: '', zh: '', credit: '',
  cases: [], start: 0, size: 0, machine: false
};

@Entry
@Component
struct Index {
  private lex: Lexicon = new Lexicon();
  private progress: Map<string, Progress> = new Map<string, Progress>();
  private prefs?: preferences.Preferences;
  private voice: Voice = new Voice();
  private coach: Coach = new Coach();
  private chatScroll: Scroller = new Scroller();
  private pageScroll: Scroller = new Scroller();
  private chatGeneration: number = 0;
  private finishedLoading: boolean = false;
  private searchController: TextInputController = new TextInputController();
  @State ready: boolean = false;
  @State problem: string = '';
  @State wide: boolean = false;
  @State gray: boolean = false;
  @State page: number = 0;
  @StorageProp('slovoTop') safeTop: number = 0;
  @StorageProp('slovoBottom') safeBottom: number = 0;
  @State lessonPage: number = -1;
  private subjects: Subject[] = [];
  private fields: string[] = [];
  private termScroll: Scroller = new Scroller();
  @State subjectIndex: number = -1;
  @State termHits: Term[] = [];
  @State termQuery: string = '';
  @State termLimit: number = 30;
  @State book: number = 0;
  @State remaining: number = 0;
  @State due: number = 0;
  @State card: Card = BLANK;
  @State highlighted: number = -1;
  @State revealed: boolean = false;
  @State showBooks: boolean = false;
  @State showSources: boolean = false;
  @State searching: boolean = false;
  @State query: string = '';
  @State found: Card[] = [];
  @State role: number = 0;
  @State service: number = 0;
  @State secret: string = '';
  @State settings: boolean = false;
  @State draft: string = '';
  @State messages: Turn[] = [];
  @State pending: boolean = false;
  @State linked: boolean = false;
  private reference: Card = BLANK;
  @State pendingQuestion: string = '';
  @State failed: string = '';

  aboutToAppear(): void {
    this.load();
  }

  aboutToDisappear(): void {
    this.cancelReply();
    this.voice.stop(getContext(this).resourceManager);
  }

  onPageShow(): void {
    if (this.ready && this.page === 0) this.refresh(false);
  }

  onBackPress(): boolean {
    if (this.lessonPage === 3) {
      this.leaveTerms();
      return true;
    }
    if (this.lessonPage >= 0) {
      this.lessonPage = -1;
      return true;
    }
    if (this.searching || this.showBooks || this.settings || this.showSources) {
      this.dismiss();
      return true;
    }
    if (this.page !== 0) {
      this.navigate(0);
      return true;
    }
    return false;
  }

  private async load(): Promise<void> {
    this.problem = '';
    try {
      const host = getContext(this);
      if (!this.finishedLoading) {
        const bytes = await host.resourceManager.getRawFileContent('library.json');
        const json = util.TextDecoder.create('utf-8').decodeToString(bytes);
        this.lex.load(JSON.parse(json) as Library);
        const terms = await host.resourceManager.getRawFileContent('professions.json');
        this.subjects = JSON.parse(util.TextDecoder.create('utf-8').decodeToString(terms)) as Subject[];
        this.subjects.forEach((s: Subject) => {
          if (!this.fields.includes(s.section)) this.fields.push(s.section);
        });
        this.finishedLoading = true;
      }
      const store = await preferences.getPreferences(host, { name: 'slovo_review' });
      this.prefs = store;
      this.gray = (store.getSync('display.gray', 0) as number) === 1;
      const saved = store.getSync('book', 0) as number;
      this.book = this.lex.books[saved] ? saved : 0;
      const records = await store.getAll() as Record<string, preferences.ValueType>;
      Object.keys(records).forEach((name: string) => {
        if (!name.startsWith('review.')) return;
        try {
          const record = JSON.parse(records[name] as string) as Progress;
          if (Number.isFinite(record.due) && Number.isFinite(record.interval) && Number.isFinite(record.count)) {
            this.progress.set(name.slice(7), record);
          }
        } catch {
          // One invalid entry should not hide other words.
        }
      });
      this.refresh(true);
      this.ready = true;
    } catch {
      this.problem = '词库或复习记录暂时打不开。';
    }
  }

  private refresh(select: boolean): void {
    const order = queue(this.lex.books[this.book].keys, this.progress, Date.now());
    this.remaining = order.length;
    this.due = order.filter((key: string) => this.progress.has(key)).length;
    if (select) {
      this.card = this.lex.words.get(order[0] ?? this.lex.books[this.book].keys[0]) ?? BLANK;
      this.highlighted = -1;
      this.revealed = false;
    }
  }

  private save(name: string, value: string | number): void {
    if (!this.prefs) return;
    try {
      this.prefs.putSync(name, value);
      this.prefs.flush().catch(() => {
        this.problem = '保存失败，请检查可用空间。';
      });
    } catch {
      this.problem = '当前记录只保留到本次退出。';
    }
  }

  private pickBook(index: number): void {
    this.book = index;
    this.save('book', index);
    this.refresh(true);
    this.dismiss();
    this.pageScroll.scrollEdge(Edge.Top);
  }

  private rate(score: number): void {
    if (this.page !== 1 || !this.revealed || this.remaining === 0) return;
    const name = this.card.key;
    const next = schedule(this.progress.get(name), score, Date.now());
    this.progress.set(name, next);
    this.save('review.' + name, JSON.stringify(next));
    this.voice.stop(getContext(this).resourceManager);
    this.refresh(true);
    this.pageScroll.scrollEdge(Edge.Top);
  }

  private listen(): void {
    this.voice.play(getContext(this).resourceManager, this.card, () => {
      this.problem = '这段读音未能播放，请重试。';
    });
  }

  private dismiss(): void {
    if (this.searching) {
      this.searchController.stopEditing();
      this.query = '';
      this.found = [];
      this.termHits = [];
    }
    this.getUIContext().animateTo({ duration: 210, curve: Curve.EaseOut }, () => {
      this.searching = false;
      this.showBooks = false;
      this.showSources = false;
      this.settings = false;
    });
  }

  private navigate(next: number): void {
    this.dismiss();
    if (next !== this.page) this.voice.stop(getContext(this).resourceManager);
    if (next === 1 && this.page !== 1) this.refresh(true);
    if (next === 2 && this.page !== 2) this.linked = false;
    this.page = next;
    this.pageScroll.scrollEdge(Edge.Top);
  }

  private selectCard(word: Card): void {
    this.voice.stop(getContext(this).resourceManager);
    this.card = word;
    this.highlighted = -1;
    this.query = '';
    this.dismiss();
    this.pageScroll.scrollEdge(Edge.Top);
  }

  private askAboutWord(): void {
    this.navigate(2);
    this.roleChange(1);
    this.reference = this.card;
    this.linked = true;
    this.draft = '怎么用 ' + this.card.word + '？';
  }

  private roleChange(index: number): void {
    if (index === this.role) return;
    this.cancelReply();
    this.role = index;
    this.messages = [];
    this.failed = '';
    this.linked = false;
  }

  private cancelReply(): void {
    this.chatGeneration++;
    this.coach.cancel();
    this.pending = false;
    this.pendingQuestion = '';
  }

  private async send(): Promise<void> {
    if (this.pending) return;
    if (!this.secret.trim()) {
      this.settings = true;
      return;
    }
    const question = this.draft.trim();
    if (!question) return;
    this.failed = '';
    this.settings = false;
    this.pending = true;
    this.pendingQuestion = question;
    this.draft = '';
    const id = ++this.chatGeneration;
    const prompt = context(this.role, this.linked ? this.reference : undefined, this.messages, question);
    this.chatScroll.scrollEdge(Edge.Bottom);
    try {
      const answer = await this.coach.reply(this.service, this.secret.trim(), prompt);
      if (this.chatGeneration !== id) return;
      const user: Turn = { role: 'user', content: question };
      const assistant: Turn = { role: 'assistant', content: answer };
      this.getUIContext().animateTo({ duration: 220, curve: Curve.EaseOut }, () => {
        this.messages = this.messages.concat(user, assistant).slice(-40);
      });
    } catch (e) {
      if (this.chatGeneration !== id) return;
      this.draft = question;
      const message = (e as Error).message;
      this.failed = /^(密钥|服务|未收到)/.test(message) ? message : '暂时连不上服务，问题已保留。';
    } finally {
      if (id === this.chatGeneration) {
        this.pending = false;
        this.pendingQuestion = '';
        setTimeout((): void => { this.chatScroll.scrollEdge(Edge.Bottom); }, 80);
      }
    }
  }

  @Builder
  action(title: string, pressed: () => void, primary: boolean = false) {
    Button(title, { type: ButtonType.Normal })
      .fontSize(14).fontWeight(FontWeight.Medium).height(42)
      .padding({ left: 16, right: 16 }).borderRadius(3)
      .backgroundColor(primary ? TEAL : MIST).fontColor(primary ? Color.White : TEAL)
      .onClick(pressed)
  }

  @Builder
  tabRow() {
    Row({ space: 4 }) {
      ForEach(TABS, (title: string, i: number) => {
        Text(title).height(36).textAlign(TextAlign.Center)
          .layoutWeight(1).fontColor(this.page === i ? TEAL : SUB)
          .fontSize(15).fontWeight(this.page === i ? FontWeight.Bold : FontWeight.Normal)
          .backgroundColor(this.page === i ? MIST : Color.Transparent).borderRadius(3)
          .onClick(() => this.navigate(i))
      }, (title: string) => title)
    }.width(this.wide ? 296 : '100%').padding(4).borderRadius(3).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF')
  }

  @Builder
  header() {
    Row({ space: 12 }) {
      Text(this.page === 0 ? '学俄语' : (this.page === 1 ? '今日斩词' : '俄语陪练'))
        .fontWeight(FontWeight.Bold).fontColor(INK).fontSize(16)
      Blank()
      if (this.wide) {
        this.tabRow()
      }
      if (this.page !== 2) {
        Text(this.lex.books[this.book].title + '  ▾').fontSize(14).fontColor(TEAL)
          .constraintSize({ maxWidth: this.wide ? 230 : '55%' }).maxLines(1)
          .textOverflow({ overflow: TextOverflow.Ellipsis }).height(44)
          .onClick(() => {
            this.dismiss();
            this.showBooks = true;
          })
      } else {
        Text(this.secret.trim() ? SERVICES[this.service] + '  ▾' : '连接模型').fontSize(14).fontColor(TEAL)
          .height(44).onClick(() => { this.settings = !this.settings; })
      }
    }.width('100%').height(44)
  }

  @Builder
  shelf() {
    Column() {
      Row() {
        Text('选择词书').fontWeight(FontWeight.Bold).fontSize(16).fontColor(INK)
        Blank()
        Text('关闭').fontColor(TEAL).height(44).fontSize(14).onClick(() => this.dismiss())
      }.width('100%')
      ForEach(this.lex.books, (book: Book, i: number) => {
        Row({ space: 12 }) {
          Text(book.title).fontSize(15).fontColor(this.book === i ? TEAL : INK).layoutWeight(1)
          Text(book.keys.length + ' 词' + (this.book === i ? '　✓' : '')).fontColor(SUB).fontSize(13)
        }.width('100%').constraintSize({ minHeight: 48 }).onClick(() => this.pickBook(i))
        Divider().color(RULE)
      }, (book: Book) => book.title)
    }.width('100%').backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3).padding(16)
  }

  private openSearch(): void {
    this.query = '';
    this.found = this.suggestions().slice(0, 3);
    this.getUIContext().animateTo({ duration: 260, curve: Curve.EaseOut }, () => {
      this.searching = true;
    });
  }

  @Builder
  lookup() {
    Row({ space: 8 }) {
      Text('查俄语、中文或变格词形').fontSize(15).fontColor(SUB)
        .maxLines(1).textOverflow({ overflow: TextOverflow.Ellipsis })
        .layoutWeight(1).height(46).padding({ left: 14, right: 10 })
        .backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3)
        .focusable(true).onClick(() => this.openSearch())
      this.action('问 AI', () => { this.navigate(2); }, true)
    }.width('100%')
  }

  @Builder
  searchPage() {
    Column({ space: 8 }) {
      Scroll() {
        Column({ space: 2 }) {
          if (this.query.trim() && this.found.length === 0 && this.termHits.length === 0) {
            Text('暂未收录，试试更短的词或原形').fontColor(SUB).fontSize(14).padding(10)
          } else {
            ForEach(this.found, (item: Card) => {
              Row({ space: 12 }) {
                Text(item.word).fontSize(16).fontColor(INK).layoutWeight(1)
                  .maxLines(1).textOverflow({ overflow: TextOverflow.Ellipsis })
                Text(item.meaning).textAlign(TextAlign.End).fontSize(14).fontColor(SUB)
                  .layoutWeight(1).maxLines(1).textOverflow({ overflow: TextOverflow.Ellipsis })
              }.width('100%').constraintSize({ minHeight: 44 }).padding({ left: 12, right: 12 })
                .onClick(() => this.selectCard(item))
            }, (item: Card) => item.key)
            ForEach(this.termHits.slice(0, 2), (term: Term) => {
              Row({ space: 8 }) {
                Text(term.ru).fontSize(16).fontColor(TEAL).layoutWeight(1).maxLines(2)
                Text(term.zh + '  ›').fontSize(14).fontColor(SUB).textAlign(TextAlign.End).layoutWeight(1).maxLines(2)
              }.padding({ left: 12, right: 12 }).width('100%').constraintSize({ minHeight: 44 })
                .onClick(() => this.openTerms(term.ru))
            }, (term: Term) => term.subject + term.ru)
          }
        }.width('100%')
      }.layoutWeight(1).width('100%').align(Alignment.Bottom)
      Row() {
        Text('').width(44)
        TextInput({ placeholder: '输入中文或俄语', text: this.query, controller: this.searchController })
          .id('slovo-search-field').layoutWeight(1).height(52).textAlign(TextAlign.Center)
          .padding({ left: 0, right: 0 }).fontSize(16).fontColor(INK).backgroundColor(Color.Transparent)
          .maxLength(100).enterKeyType(EnterKeyType.Search).defaultFocus(true)
          .onAppear(() => {
            setTimeout(() => {
              if (this.searching) this.getUIContext().getFocusController().requestFocus('slovo-search-field');
            }, 50);
          })
          .onChange((value: string) => {
            this.query = value;
            this.found = value.trim() ? this.lex.search(value) : this.suggestions().slice(0, 3);
            this.termHits = value.trim() ? findTerms(this.subjects, value) : [];
          })
          .onSubmit(() => {
            if (this.query.trim() && this.found.length) this.selectCard(this.found[0]);
            else if (this.termHits.length > 0) this.openTerms(this.query);
          })
        Text('×').fontSize(16).fontColor(SUB).width(44).height(48).textAlign(TextAlign.Center)
          .accessibilityText('关闭查词').onClick(() => this.dismiss())
      }.width('100%').backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3)
      Blank().layoutWeight(1)
    }.width('100%').constraintSize({ maxWidth: 560 }).height('100%')
      .transition(TransitionEffect.translate({ y: -26 }).combine(TransitionEffect.OPACITY))
  }

  private suggestions(): Card[] {
    const results: Card[] = [];
    for (const key of this.lex.books[this.book].keys.slice(0, 6)) {
      const word = this.lex.words.get(key);
      if (word) results.push(word);
    }
    return results;
  }

  @Builder
  photo() {
    Stack({ alignContent: Alignment.BottomStart }) {
      Image($r('app.media.neva')).width('100%').height('100%').objectFit(ImageFit.Cover)

      Column({ space: 5 }) {
        Text('圣彼得堡 · 涅瓦河').fontSize(12).fontColor('#565F69')
        Text(this.due > 0 ? '先复习 ' + this.due + ' 个词' : '继续学俄语')
          .fontWeight(FontWeight.Bold).fontSize(16).fontColor(INK)
        Text('进入斩词  →').fontSize(14).fontColor(TEAL).height(32)
      }.padding(12).backgroundColor('#F4F5F6').alignItems(HorizontalAlign.Start)
    }.width('100%').height(this.wide ? 162 : 128).clip(true).borderRadius(3)
      .accessibilityText('进入斩词').onClick(() => this.navigate(1))
  }

  @Builder
  wordDetails() {
    Column({ space: 10 }) {
      Row({ space: 10 }) {
        Text(this.card.word).fontSize(16).fontColor(INK)
          .fontFamily('serif').layoutWeight(1)
        this.action('听读音', () => this.listen())
      }.width('100%')
      if (this.card.ipa) {
        Text(this.card.ipa + (this.card.machine ? '  ·  推测读音' : '')).fontSize(14).fontColor(SUB)
      }
      if (this.page === 1 && !this.revealed) {
        Divider().color(RULE)
        Text('想一想，这个词是什么意思？').fontSize(14).fontColor(SUB).padding({ top: 12, bottom: 12 })
        this.action('看释义', () => { this.revealed = true; }, true)
      } else {
        if (this.card.pos) {
          Text(this.card.pos).fontSize(12).fontColor(TEAL)
        }
        Text(this.card.meaning).fontSize(16).fontColor(INK).lineSpacing(LengthMetrics.vp(4)).copyOption(CopyOptions.LocalDevice)
        if (this.card.ru) {
          Divider().color(RULE).margin({ top: 4, bottom: 4 })
          Text(this.card.ru).fontSize(16).fontColor(INK).lineSpacing(LengthMetrics.vp(4)).copyOption(CopyOptions.LocalDevice)
          Text(this.card.zh + (this.card.machine ? '  ·  参考机译' : '')).fontSize(14).fontColor(SUB)
          if (this.card.credit) {
            Text(this.card.credit).fontSize(11).fontColor(SUB)
          }
        }
        Text('请老师讲这个词  ↗').height(40).fontSize(14).fontColor(TEAL).onClick(() => this.askAboutWord())
      }
    }.alignItems(HorizontalAlign.Start).width('100%').backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF')
      .borderRadius(3).padding(this.wide ? 22 : 16)
  }

  @Builder
  compactTable() {
    Column({ space: 4 }) {
      Row() {
        Text('名词六格').fontSize(16).fontWeight(FontWeight.Medium).fontColor(INK).width(75)
        Text('单数').fontSize(12).fontColor(SUB).layoutWeight(1)
        Text('复数').fontSize(12).fontColor(SUB).layoutWeight(1)
      }.width('100%').height(32).padding({ left: 6, right: 6 })
      ForEach(CASES, (label: string, i: number) => {
        Divider().color(RULE)
        Row() {
          Text((i + 1) + ' ' + label).width(75).fontSize(13).fontColor(this.highlighted === i ? TEAL : SUB)
          Text(this.card.cases[i] || '—').layoutWeight(1).fontSize(15).fontColor(INK).padding({ right: 4 })
          Text(this.card.cases[6 + i] || '—').layoutWeight(1).fontSize(15).fontColor(INK)
        }.width('100%').constraintSize({ minHeight: 36 }).padding({ left: 6, right: 6 })
          .borderRadius(3).backgroundColor(this.highlighted === i ? MIST : Color.Transparent)
          .onClick(() => { this.highlighted = this.highlighted === i ? -1 : i; })
        if (this.highlighted === i) {
          Text(QUESTIONS[i] + '　' + NOTES[i]).fontColor(TEAL).fontSize(13).lineSpacing(LengthMetrics.vp(4))
            .width('100%').padding(8)
        }
      }, (label: string) => this.card.key + label)
    }.backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3).padding(14).width('100%')
  }

  @Builder
  bookPreview() {
    Column() {
      Text('同册词汇').fontSize(15).fontColor(SUB).width('100%').padding({ bottom: 8 })
      ForEach(this.suggestions(), (word: Card) => {
        Row({ space: 12 }) {
          Text(word.word).fontSize(16).fontColor(INK).layoutWeight(1)
          Text(word.meaning).fontSize(14).fontColor(SUB).layoutWeight(1).maxLines(1)
            .textAlign(TextAlign.End).textOverflow({ overflow: TextOverflow.Ellipsis })
        }.width('100%').constraintSize({ minHeight: 44 }).onClick(() => this.selectCard(word))
        Divider().color(RULE)
      }, (word: Card) => word.key)
    }.width('100%').backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3).padding(16)
  }

  private openTerms(seed: string): void {
    if (this.searching) this.dismiss();
    this.subjectIndex = -1;
    this.termQuery = seed;
    this.termLimit = 30;
    this.termHits = seed ? findTerms(this.subjects, seed) : [];
    this.lessonPage = 3;
  }

  private filterTerms(value: string, index: number): void {
    this.subjectIndex = index;
    this.termQuery = value;
    this.termLimit = 30;
    this.termHits = value.trim() || index >= 0 ? findTerms(this.subjects, value, index) : [];
    this.termScroll.scrollEdge(Edge.Top);
  }

  private leaveTerms(): void {
    if (this.subjectIndex >= 0 || this.termQuery.length > 0) {
      this.filterTerms('', -1);
    } else {
      this.lessonPage = -1;
    }
  }

  @Builder
  professionPage() {
    Column({ space: 8 }) {
      Row({ space: 10 }) {
        Text(this.subjectIndex >= 0 || this.termQuery.length > 0 ? '‹  分类' : '‹  学习').fontColor(TEAL)
          .fontSize(16).height(48).width(68).onClick(() => this.leaveTerms())
        Text(this.subjectIndex < 0 ? '专业词库' : this.subjects[this.subjectIndex].title)
          .fontSize(16).fontColor(INK).fontWeight(FontWeight.Medium).layoutWeight(1)
        Text(this.subjectIndex < 0 && !this.termQuery.trim() ? '447 词' : this.termHits.length + ' 词')
          .fontColor(SUB).fontSize(13)
      }.width('100%')
      TextInput({ text: this.termQuery, placeholder: this.subjectIndex < 0 ? '搜中文、俄语或专业' : '在本专业内搜索' })
        .fontColor(INK).fontSize(16).width('100%').height(47).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3)
        .onChange((value: string) => this.filterTerms(value, this.subjectIndex))
      Scroll(this.termScroll) {
        Column({ space: 8 }) {
          if (this.subjectIndex < 0 && !this.termQuery.trim()) {
            ForEach(this.fields, (field: string) => {
              Text(field).fontSize(14).fontWeight(FontWeight.Medium).fontColor(TEAL).margin({ top: 9 })
              Flex({ wrap: FlexWrap.Wrap, justifyContent: FlexAlign.SpaceBetween }) {
                ForEach(this.subjects, (subject: Subject, i: number) => {
                  if (subject.section === field) {
                    Row({ space: 4 }) {
                      Text(subject.title).fontSize(15).fontColor(INK).layoutWeight(1)
                      Text(subject.items.length + ' ›').fontSize(13).fontColor(SUB)
                    }.width(this.wide ? '32.5%' : '49%').constraintSize({ minHeight: 48 }).padding(10)
                      .borderRadius(3).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').margin({ bottom: 6 })
                      .onClick(() => this.filterTerms('', i))
                  }
                }, (subject: Subject) => subject.title)
              }.width('100%')
            }, (field: string) => field)
          } else if (this.termHits.length === 0) {
            Text('没有匹配的术语，试试缩短关键词。').fontColor(SUB).padding(16)
          } else {
            ForEach(this.termHits.slice(0, this.termLimit), (term: Term) => {
              Row({ space: 10 }) {
                Column({ space: 4 }) {
                  Text(term.ru).fontSize(16).fontColor(INK).copyOption(CopyOptions.LocalDevice)
                  Text(term.zh).fontSize(14).fontColor(SUB)
                }.layoutWeight(1).alignItems(HorizontalAlign.Start)
                Text(this.subjectIndex < 0 ? term.subject : term.pos).fontSize(12).fontColor(TEAL)
                  .constraintSize({ maxWidth: '32%' })
              }.width('100%').padding(13).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3)
            }, (term: Term) => term.subject + term.ru)
            if (this.termHits.length > this.termLimit) {
              this.action('继续查看', () => { this.termLimit += 30; })
            }
          }
        }.width('100%').alignItems(HorizontalAlign.Start).padding({ bottom: 20 })
      }.layoutWeight(1).width('100%').align(Alignment.Top)
    }.width('100%').height('100%').constraintSize({ maxWidth: 850 })
  }

  @Builder
  study() {
    Column({ space: 12 }) {
      this.lookup()
      if (!this.searching) {
        Flex({ wrap: FlexWrap.Wrap, justifyContent: FlexAlign.SpaceBetween }) {
          ForEach(STUDY_SECTIONS, (title: string, i: number) => {
            Column({ space: 2 }) {
              Text(title).fontColor(INK).fontSize(15).fontWeight(FontWeight.Medium)
              Text(i === 0 ? '6 阶段 · 36 关' : i === 1 ? '100 组辨析' : i === 2 ? '120 段对话' : '26 类 · 447 词')
                .fontSize(12).fontColor(SUB)
            }.width(this.wide ? '24%' : '49%').padding({ top: 9, bottom: 9 }).borderRadius(3)
              .margin({ bottom: 6 }).backgroundColor(i === 0 ? MIST : i === 1 ? '#ECEEF0' : i === 2 ? '#F4F5F6' : '#F4F5F6')
              .onClick(() => {
                if (i === 3) this.openTerms('');
                else this.lessonPage = i;
              })
          })
        }.width('100%')
        if (this.wide) {
          Row({ space: 18 }) {
            Column({ space: 14 }) {
              this.photo()
              this.wordDetails()
            }.layoutWeight(1.1)
            Column({ space: 14 }) {
              if (this.card.cases.length === 12) {
                this.compactTable()
              }
              this.bookPreview()
            }.layoutWeight(1)
          }.width('100%').alignItems(VerticalAlign.Top)
        } else {
          if (!this.query && this.card.key === this.lex.books[this.book].keys[0]) {
            this.photo()
          }
          this.wordDetails()
          if (this.card.cases.length === 12) {
            this.compactTable()
          }
        }
        Row({ space: 8 }) {
          Column({ space: 2 }) {
            Text('工程灰阶').fontSize(14).fontColor(INK)
            Text('打开后改用纯色面板，关闭恢复毛玻璃').fontSize(12).fontColor(SUB)
          }.alignItems(HorizontalAlign.Start).layoutWeight(1)
          Toggle({ type: ToggleType.Switch, isOn: this.gray })
            .selectedColor(TEAL).accessibilityText('工程灰阶')
            .onChange((value: boolean) => {
              this.gray = value;
              this.save('display.gray', value ? 1 : 0);
            })
        }.width('100%').constraintSize({ minHeight: 44 }).padding(8).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF')
        Text('数据与图片来源').fontSize(12).height(42).fontColor(SUB).onClick(() => {
          this.showSources = true;
          this.pageScroll.scrollEdge(Edge.Top);
        })
      }
    }.width('100%')
  }

  @Builder
  review() {
    Column({ space: 14 }) {
      if (this.remaining === 0) {
        Text('本册已练完').fontSize(16).fontColor(INK).margin({ top: 20 })
        Text('下次到期会优先复习。').fontSize(15).fontColor(SUB)
        this.action('换本书', () => { this.showBooks = true; })
        this.action('刷新复习进度', () => this.refresh(true))
      } else {
        Text('待复习 ' + this.due + '　·　未学 ' + (this.remaining - this.due))
          .fontSize(14).fontColor(SUB).width('100%')
        if (this.wide && this.revealed && this.card.cases.length === 12) {
          Row({ space: 16 }) {
            Column() { this.wordDetails() }.layoutWeight(1)
            Column() { this.compactTable() }.layoutWeight(1)
          }.alignItems(VerticalAlign.Top).width('100%')
        } else {
          Column({ space: 12 }) {
            this.wordDetails()
            if (this.revealed && this.card.cases.length === 12) {
              this.compactTable()
            }
          }.constraintSize({ maxWidth: 600 }).width('100%')
        }
      }
    }.width('100%')
  }

  @Builder
  ratings() {
    Row({ space: 8 }) {
      ForEach(['忘了', '模糊', '我认识'], (label: string, index: number) => {
        Button(label, { type: ButtonType.Normal }).layoutWeight(1).height(46).borderRadius(3)
          .fontSize(15).backgroundColor(index === 2 ? TEAL : (index === 1 ? '#ECEEF0' : Color.White))
          .fontColor(index === 2 ? Color.White : (index === 1 ? RUST : INK))
          .onClick(() => this.rate(index))
      }, (label: string) => label)
    }.width('100%').constraintSize({ maxWidth: 460 }).padding({ top: 6, bottom: 8 })
  }

  @Builder
  connection() {
    Column({ space: 12 }) {
      Row({ space: 8 }) {
        ForEach(SERVICES, (name: string, i: number) => {
          this.action(name, () => {
            if (this.service !== i) {
              this.service = i;
              this.secret = '';
              this.cancelReply();
              this.messages = [];
            }
          }, this.service === i)
        }, (name: string) => name)
      }
      TextInput({ placeholder: SERVICES[this.service] + ' API Key', text: this.secret })
        .type(InputType.Password).fontSize(14).height(46).onChange((value: string) => { this.secret = value; })
      Text('密钥只在本次运行中使用。发送时，所选服务会收到你的问题、关联词条和最近四轮对话。')
        .fontSize(13).fontColor(SUB).lineSpacing(LengthMetrics.vp(4))
      this.action('完成', () => { this.settings = false; }, true)
    }.width('100%').alignItems(HorizontalAlign.Start).padding(16).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3)
  }

  @Builder
  roles() {
    Flex({ wrap: FlexWrap.Wrap }) {
      ForEach(ROLES, (label: string, i: number) => {
        Text(label).fontSize(14).height(40).fontColor(this.role === i ? TEAL : SUB)
          .fontWeight(this.role === i ? FontWeight.Bold : FontWeight.Normal)
          .padding({ left: 10, right: 10 }).borderRadius(3)
          .backgroundColor(this.role === i ? MIST : Color.Transparent)
          .onClick(() => this.roleChange(i))
      }, (label: string) => label)
    }.width('100%')
  }

  @Builder
  conversation() {
    Column({ space: 8 }) {
      this.roles()
      if (this.linked) {
        Text(this.reference.word + '  ×').fontSize(14).fontColor(TEAL).height(38)
          .onClick(() => { this.linked = false; })
      }
      Scroll(this.chatScroll) {
        Column({ space: 12 }) {
          if (this.settings) {
            this.connection()
          } else {
            if (!this.messages.length && !this.pending) {
              Text(this.role === 0 ? 'О чём поговорим?' : ROLES[this.role])
                .fontColor(INK).fontFamily('serif').fontSize(16).margin({ top: 20, bottom: 4 })
              Text(SAMPLES[this.role] + '  ↗').fontColor(TEAL).fontSize(15).height(44)
                .onClick(() => { this.draft = SAMPLES[this.role]; })
              if (!this.secret.trim()) {
                Text('连接模型后即可开始对话。').fontSize(14).fontColor(SUB)
              }
            }
            ForEach(this.messages, (turn: Turn) => {
              this.bubble(turn.content, turn.role === 'user')
            })
            if (this.pending) {
              this.bubble(this.pendingQuestion, true)
              Row({ space: 8 }) {
                LoadingProgress().width(20).height(20).color(TEAL)
                Text('等待' + SERVICES[this.service] + '回应').fontSize(13).fontColor(SUB)
              }
            }
            if (this.failed) {
              Text(this.failed).fontSize(14).fontColor(RUST)
            }
          }
        }.alignItems(HorizontalAlign.Start).width('100%').padding({ bottom: 16 })
      }.layoutWeight(1).width('100%').align(Alignment.TopStart)
      Row({ space: 8 }) {
        TextInput({ placeholder: '用中文或俄语提问', text: this.draft })
          .layoutWeight(1).enabled(!this.pending).maxLength(1200).height(48).fontSize(15)
          .backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF').borderRadius(3).enterKeyType(EnterKeyType.Send)
          .onChange((value: string) => { this.draft = value; }).onSubmit(() => { this.send(); })
        if (this.pending) {
          this.action('停止', () => {
            this.draft = this.pendingQuestion;
            this.cancelReply();
          })
        } else {
          this.action(this.secret.trim() ? '发送' : '连接', () => { this.send(); }, true)
        }
      }.width('100%')
    }.width('100%').height('100%').alignItems(HorizontalAlign.Start)
  }

  @Builder
  bubble(line: string, mine: boolean) {
    Row() {
      Text(line).fontSize(16).fontColor(INK).lineSpacing(LengthMetrics.vp(5))
        .copyOption(CopyOptions.LocalDevice).padding(13).borderRadius(3)
        .backgroundColor(mine ? MIST : Color.White).constraintSize({ maxWidth: mine ? '88%' : '100%' })
    }.width('100%').justifyContent(mine ? FlexAlign.End : FlexAlign.Start)
      .transition(TransitionEffect.translate({ y: 8 }).combine(TransitionEffect.OPACITY))
  }

  @Builder
  sources() {
    Column({ space: 14 }) {
      Text('数据与图片来源').fontColor(INK).fontSize(16).fontWeight(FontWeight.Medium)
      Text('词汐自编学习词表 · 21 册，收录 7,219 个不同词条。教材名标明学习方向。录音由 Piper Denis 俄语音色合成。')
      Text('中文维基词典贡献者、Kaikki / Wiktextract、OpenRussian · CC BY-SA 4.0。词形、释义和音标按词条整理。')
      Text('Tatoeba 俄汉译对 · CC BY 2.0 FR。可在 tatoeba.org 按例句编号查询原作者。标出机译的例句仅供参考。')
      Text('涅瓦河 · Vitali Adutskevich，Pexels 17792377，Pexels License。')
      this.action('返回学习', () => this.dismiss())
    }.alignItems(HorizontalAlign.Start).width('100%').padding(18).borderRadius(3).backgroundColor(this.gray || this.lessonPage >= 0 ? Color.White : '#E0FFFFFF')
  }

  @Builder
  workspace() {
    Column() {
      if (this.lessonPage === 3) {
        this.professionPage()
      } else if (this.lessonPage >= 0) {
        Lessons({ kind: this.lessonPage, onExit: () => { this.lessonPage = -1; } })
      } else if (this.searching) {
        this.searchPage()
      } else if (this.ready) {
        this.header()
        if (this.problem) {
          Text(this.problem + '  ×').fontSize(14).fontColor(RUST).padding(8)
            .onClick(() => { this.problem = ''; })
        }
        if (this.page === 2) {
          Row({ space: 20 }) {
            if (this.wide) {
              Scroll() {
                Column({ space: 12 }) {
                  this.wordDetails()
                  if (this.card.cases.length === 12) {
                    this.compactTable()
                  }
                }.width('100%')
              }.layoutWeight(0.84).height('100%').align(Alignment.Top)
            }
            Column() {
              this.conversation()
            }.layoutWeight(1).height('100%')
          }.layoutWeight(1).width('100%').alignItems(VerticalAlign.Top)
        } else {
          Scroll(this.pageScroll) {
            Column() {
              if (this.showBooks) {
                this.shelf()
              } else if (this.showSources) {
                this.sources()
              } else if (this.page === 0) {
                this.study()
              } else {
                this.review()
              }
            }.width('100%').padding({ bottom: 14 })
          }.width('100%').layoutWeight(1).align(Alignment.Top).scrollBar(BarState.Auto)
          if (this.page === 1 && this.revealed && this.remaining > 0 && !this.showBooks) {
            this.ratings()
          }
        }
        if (!this.wide) {
          Column() { this.tabRow() }.width('100%').padding({ top: 8 })
        }
      } else if (this.problem) {
        Text(this.problem).fontColor(SUB).padding(20)
        this.action('重新加载', () => { this.load(); })
      } else {
        LoadingProgress().width(32).height(32).color(TEAL)
      }
    }.height('100%').width('100%').constraintSize({ maxWidth: 1120 })
      .backgroundColor(this.gray || this.lessonPage >= 0 ? PAPER : Color.Transparent)
      .padding({ left: this.wide ? 16 : 12, right: this.wide ? 16 : 12, top: this.safeTop > 0 ? this.safeTop : (this.wide ? 40 : 30), bottom: Math.max(24, this.safeBottom) })
      .justifyContent(this.ready ? FlexAlign.Start : FlexAlign.Center)
      .onAreaChange((_previous: Area, current: Area) => {
        this.wide = Number(current.width) >= 760;
      })
  }

  build() {
    Stack() {
      if (this.ready && !this.gray && this.lessonPage < 0) {
        Image($r('app.media.neva')).width('100%').height('100%').objectFit(ImageFit.Cover)
          .saturate(0.14).blur(30).opacity(0.20)
          .hitTestBehavior(HitTestMode.None).accessibilityLevel('no')
      }
      this.workspace()
    }.width('100%').height('100%').backgroundColor(PAPER).clip(true)
  }
}
