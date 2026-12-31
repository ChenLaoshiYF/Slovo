import { preferences } from '@kit.ArkData';
import { util } from '@kit.ArkTS';
import { Pack, Quiz, Stage, Scene, challenge, contrast, countSteps, bounded } from '../model/Course';

export const SECTIONS: string[] = ['中文学俄语', '易错点', '生活指南'];
const INK = '#12343B';
const SUB = '#415C61';
const TEAL = '#045860';
const MIST = '#E8F3F0';
const RUST = '#1F2328';

@Component
export struct Lessons {
  @Prop gray: boolean = false;
  @Prop kind: number = 0;
  onExit: () => void = () => {};
  private prefs?: preferences.Preferences;
  private pack: Pack = { stages: [], units: [], pitfalls: [], groups: [], guide: [] };
  private positionKey: string = '';
  @State ready: boolean = false;
  @State problem: string = '';
  @State index: number = 0;
  @State passed: number = 0;
  @State step: number = 0;
  @State expanded: number = -1;
  @State selected: string = '';
  @State finished: boolean = false;
  private scroller: Scroller = new Scroller();
  @State question: Quiz = { label: '', prompt: '', choices: [], answer: '', why: '' };

  aboutToAppear(): void {
    this.load();
  }

  private async load(): Promise<void> {
    this.problem = '';
    try {
      const host = getContext(this);
      const bytes = await host.resourceManager.getRawFileContent('study.json');
      this.pack = JSON.parse(util.TextDecoder.create('utf-8').decodeToString(bytes)) as Pack;
      const store = await preferences.getPreferences(host, { name: 'slovo_courses' });
      this.prefs = store;
      this.positionKey = 'page_' + this.kind;
      this.passed = bounded(store.getSync('passed', 0) as number, this.pack.units.length + 1);
      const length = this.kind === 0 ? Math.min(this.passed + 1, this.pack.units.length) :
        this.kind === 1 ? this.pack.pitfalls.length : this.pack.guide.length;
      this.index = bounded(store.getSync(this.positionKey, 0) as number, length);
      if (this.kind === 0) {
        this.finished = this.passed === this.pack.units.length && store.getSync('complete', false) === true;
        this.step = bounded(store.getSync('step', 0) as number, countSteps(this.pack.units[this.index]));
      }
      this.ask();
      this.ready = true;
    } catch {
      this.problem = '课程暂时打不开，点这里重试';
    }
  }

  private save(): void {
    if (!this.prefs) return;
    try {
      this.prefs.putSync(this.positionKey, this.index);
      if (this.kind === 0) {
        this.prefs.putSync('passed', this.passed);
        // A learner may leave straight after a correct answer, before tapping Next.
        const solved = this.selected.length > 0 && this.selected === this.question.answer;
        const complete = solved && this.last() && this.index + 1 === this.pack.units.length;
        this.prefs.putSync('complete', complete || this.finished);
        if (complete) {
          this.prefs.putSync('step', 0);
        } else if (solved && this.last() && this.index + 1 < this.pack.units.length) {
          this.prefs.putSync(this.positionKey, this.index + 1);
          this.prefs.putSync('step', 0);
        } else {
          this.prefs.putSync('step', solved && !this.last() ? this.step + 1 : this.step);
        }
      }
      this.prefs.flush().catch(() => { this.problem = '进度未保存，请检查可用空间。'; });
    } catch {
      this.problem = '进度未保存，请检查可用空间。';
    }
  }

  private ask(): void {
    this.selected = '';
    if (this.kind === 0) this.question = challenge(this.pack.units[this.index], this.step);
    if (this.kind === 1) this.question = contrast(this.pack.pitfalls[this.index]);
  }

  private jump(to: number): void {
    if (this.kind === 0 && to > this.passed) return;
    this.finished = false;
    this.index = to;
    this.step = 0;
    this.expanded = -1;
    this.ask();
    this.save();
    this.scroller.scrollEdge(Edge.Top);
  }

  private last(): boolean {
    return this.kind === 0 && this.step + 1 === countSteps(this.pack.units[this.index]);
  }

  private choose(choice: string): void {
    if (this.selected === this.question.answer) return;
    this.selected = choice;
    if (choice === this.question.answer && this.kind === 0) {
      if (this.last()) this.passed = Math.max(this.passed, this.index + 1);
      this.save();
    }
  }

  private next(): void {
    if (!this.selected || this.selected !== this.question.answer) return;
    if (this.kind === 1) {
      this.jump((this.index + 1) % this.pack.pitfalls.length);
    } else if (this.last()) {
      if (this.index + 1 === this.pack.units.length) {
        this.finished = true;
        this.scroller.scrollEdge(Edge.Top);
      } else {
        this.jump(this.index + 1);
      }
    } else {
      this.step++;
      this.ask();
      this.save();
      this.scroller.scrollEdge(Edge.Top);
    }
  }

  private labels(): string[] {
    if (this.kind === 0) return this.pack.stages.map((s: Stage) => s.level);
    if (this.kind === 1) return this.pack.groups;
    return this.pack.guide.map((s: Scene) => s.name);
  }

  private grouping(): number {
    return this.kind === 0 ? 6 : this.kind === 1 ? 10 : 1;
  }

  private group(): number {
    return Math.floor(this.index / this.grouping());
  }

  private numbers(): number[] {
    const items: number[] = [];
    const first = this.group() * this.grouping();
    for (let n = first; n < first + this.grouping(); n++) items.push(n);
    return items;
  }

  @Builder
  chip(label: string, target: number, active: boolean, locked: boolean) {
    Text(label).fontSize(14).fontColor(active ? Color.White : locked ? '#536463' : INK)
      .backgroundColor(active ? TEAL : locked ? (this.gray ? '#C3C7CC' : '#B2DBE5E2') : this.gray ? Color.White : '#CFFFFEF9')
      .backgroundBlurStyle(this.gray ? BlurStyle.NONE : BlurStyle.Thin)
      .border({width: this.gray ? 0 : 0.7, radius: this.gray ? 3 : 20, color: '#CBFFFFFF'})
      .padding({ left: 11, right: 11 }).constraintSize({ minWidth: 41, minHeight: 41 })
      .textAlign(TextAlign.Center).borderRadius(this.gray ? 3 : 20).margin({ right: 5, bottom: 5 })
      .enabled(!locked).onClick(() => { if (!active || this.finished) this.jump(target); })
  }

  @Builder
  menu() {
    Flex({ wrap: FlexWrap.Wrap }) {
      ForEach(this.labels(), (label: string, i: number) => {
        this.chip(label, i * this.grouping(), i === this.group(), this.kind === 0 && i * 6 > this.passed)
      }, (label: string) => label + '_' + this.group() + '_' + this.passed)
    }.width('100%')
    if (this.kind === 0) {
      Text(this.pack.stages[this.group()].title + '  ·  ' + this.pack.stages[this.group()].caption)
        .fontColor(SUB).fontSize(14)
    }
    if (this.kind !== 2) {
      Flex({ wrap: FlexWrap.Wrap }) {
        ForEach(this.numbers(), (n: number) => {
          this.chip((this.kind === 0 && n < this.passed ? '✓ ' : '') + (n + 1), n, this.index === n,
            this.kind === 0 && n > this.passed)
        }, (n: number) => n + '_' + this.index + '_' + this.passed)
      }.width('100%')
    }
  }

  @Builder
  quiz() {
    Column({ space: 12 }) {
      if (this.kind === 0) {
        Text(this.pack.units[this.index].title + '   ' + (this.step + 1) + ' / ' + countSteps(this.pack.units[this.index])).id('lesson-number')
          .fontColor(this.gray ? '#1F5FA8' : TEAL).fontSize(14).fontWeight(FontWeight.Medium)
      }
      Text(this.question.label).id('lesson-kind').fontSize(14).fontColor(SUB)
      Text(this.question.prompt).id('lesson-prompt').fontSize(16).fontColor(INK).fontWeight(FontWeight.Medium)
      ForEach(this.question.choices, (choice: string, i: number) => {
        Text(choice).id('choice-' + i).fontSize(16).fontColor(choice === this.selected ? choice === this.question.answer ? TEAL : RUST : INK)
          .width('100%').padding(13).constraintSize({ minHeight: 48 }).borderRadius(this.gray ? 3 : 20)
          .backgroundColor(choice !== this.selected ? (this.gray ? '#F4F5F6' : '#BFFFFFFD') : choice === this.question.answer ? MIST : '#F8E9DE')
          .border({ width: 1, radius: this.gray ? 3 : 20, color: choice === this.selected ? (choice === this.question.answer ? TEAL : RUST) : MIST })
          .onClick(() => this.choose(choice))
      }, (choice: string, i: number) => this.index + '_' + this.step + '_' + i + '_' + choice)
      if (this.selected.length > 0) {
        Text(this.selected === this.question.answer ? this.question.why : '还差一点，换一个答案再试。')
          .fontSize(15).fontColor(this.selected === this.question.answer ? TEAL : RUST)
        if (this.selected === this.question.answer) {
          Button(this.last() ? this.index + 1 === this.pack.units.length ? '查看通关记录' : '进入下一关' :
            this.kind === 1 && this.index + 1 === this.pack.pitfalls.length ? '从头练习' : '下一题')
            .id('lesson-next').type(ButtonType.Normal).borderRadius(this.gray ? 3 : 20).fontSize(16).backgroundColor(this.gray ? '#1F5FA8' : TEAL).height(46).width('100%').onClick(() => this.next())
        }
      }
    }.alignItems(HorizontalAlign.Start).padding(17).borderRadius(this.gray ? 3 : 23)
      .backgroundBlurStyle(this.gray ? BlurStyle.NONE : BlurStyle.Regular)
      .backgroundColor(this.gray ? Color.White : '#CAFFFEF9')
      .border({ width: this.gray ? 0 : 0.85, radius: this.gray ? 3 : 23, color: '#CCFFFFFF' }).clip(true).width('100%')
  }

  @Builder
  guide() {
    Text(this.pack.guide[this.index].tip).fontSize(14).fontColor(SUB)
    ForEach(this.pack.guide[this.index].items, (pair: string[], i: number) => {
      Column({ space: 6 }) {
        Text(pair[0] + (this.expanded === i ? '   −' : '   ＋')).fontSize(14).fontColor(this.gray ? '#1F5FA8' : TEAL)
        Text(pair[1]).fontSize(16).fontColor(INK)
        if (this.expanded === i) {
          Text(pair[2]).fontSize(14).fontColor(SUB)
          Divider().color(MIST)
          Text(pair[3]).fontSize(16).fontColor(INK)
          Text(pair[4]).fontSize(14).fontColor(SUB)
        }
      }.alignItems(HorizontalAlign.Start).width('100%').padding(16).borderRadius(this.gray ? 3 : 20)
        .backgroundColor(this.gray ? Color.White : '#DCFFFEF9').onClick(() => { this.expanded = this.expanded === i ? -1 : i; })
    }, (pair: string[]) => pair[1])
  }

  build() {
    Column() {
      Row({ space: 16 }) {
        Text('‹  学习').id('course-home').fontSize(16).fontColor(this.gray ? '#1F5FA8' : TEAL).width(68).height(48).onClick(() => this.onExit())
        Text(SECTIONS[this.kind]).fontSize(16).fontWeight(FontWeight.Medium).fontColor(INK)
        Blank()
        if (this.ready && this.kind === 0) {
          Text(this.passed + ' / ' + this.pack.units.length + ' 关').id('passed').fontColor(SUB).fontSize(13)
        }
      }.width('100%').height(57)
      if (this.problem) {
        Text(this.problem).fontColor(RUST).padding(16).onClick(() => { if (!this.ready) this.load(); })
      }
      if (this.ready) {
        Scroll(this.scroller) {
          Column({ space: 12 }) {
            this.menu()
            if (this.finished) {
              Column({ space: 12 }) {
                Text('36 关全部完成').id('lesson-finish').fontSize(18).fontWeight(FontWeight.Medium).fontColor(INK)
                Text('点选上方的关卡可以重练，已通过的关卡会保留。').fontColor(SUB).fontSize(14)
                Button('重练第 1 关', { type: ButtonType.Normal }).borderRadius(this.gray ? 3 : 20).height(46).width('100%')
                  .backgroundColor(this.gray ? '#1F5FA8' : TEAL).onClick(() => this.jump(0))
                Button('返回学习', { type: ButtonType.Normal }).borderRadius(this.gray ? 3 : 20).height(46).width('100%')
                  .fontColor(this.gray ? '#1F5FA8' : TEAL).backgroundColor(MIST).onClick(() => this.onExit())
              }.padding(18).width('100%').backgroundColor(this.gray ? Color.White : '#D2FFFEF9')
                .border({ width: this.gray ? 0 : 0.9, radius: this.gray ? 3 : 23, color: '#D9FFFFFF' })
                .borderRadius(this.gray ? 3 : 23).backgroundBlurStyle(this.gray ? BlurStyle.NONE : BlurStyle.Regular).clip(true)
            } else if (this.kind === 2) {
              this.guide()
            } else {
              this.quiz()
            }
          }.alignItems(HorizontalAlign.Start).width('100%').padding({ bottom: 24 })
        }.layoutWeight(1).width('100%').align(Alignment.Top)
      } else if (!this.problem) {
        LoadingProgress().color(TEAL).width(32).height(32)
      }
    }.width('100%').height('100%').constraintSize({ maxWidth: 760 })
  }
}
