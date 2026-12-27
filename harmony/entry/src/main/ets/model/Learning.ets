export interface Card {
  key: string;
  word: string;
  meaning: string;
  pos: string;
  ipa: string;
  ru: string;
  zh: string;
  credit: string;
  machine: boolean;
  cases: string[];
  start: number;
  size: number;
}

export interface Book {
  title: string;
  keys: string[];
}

export interface Library {
  books: Book[];
  cards: Card[];
}

export interface Progress {
  due: number;
  interval: number;
  count: number;
}

export const CASES: string[] = ['主格', '属格', '与格', '宾格', '工具格', '前置格'];
export const QUESTIONS: string[] = ['кто? что?', 'кого? чего?', 'кому? чему?', 'кого? что?', 'кем? чем?', 'о ком? о чём?'];
export const NOTES: string[] = [
  '谁或什么做这件事？主语常用一格。', '表示所属，或在 нет 后表达“没有”。',
  '动作给谁、对谁？接收者常用三格。', '动作直接作用于谁或什么？也可表达前往某地。',
  '和谁一起，用什么工具？例如 с другом。', '谈论对象或所在地点，搭配 о、в、на 等介词。'
];

export function normalize(value: string): string {
  return value.toLowerCase().replace(/\u0301/g, '').replace(/ё/g, 'е').trim();
}

export interface Term {
  ru: string;
  zh: string;
  pos: string;
  subject: string;
}

export interface Subject {
  title: string;
  section: string;
  items: Term[];
}

export function findTerms(subjects: Subject[], query: string, selected: number = -1): Term[] {
  const key = normalize(query);
  const exact: Term[] = [];
  const starts: Term[] = [];
  const others: Term[] = [];
  subjects.forEach((s: Subject, index: number) => {
    if (selected >= 0 && selected !== index) return;
    s.items.forEach((t: Term) => {
      const ru = normalize(t.ru);
      const zh = normalize(t.zh);
      if (key === ru || key === zh) exact.push(t);
      else if (ru.startsWith(key) || zh.startsWith(key)) starts.push(t);
      else if (ru.includes(key) || zh.includes(key) || t.subject.includes(key)) others.push(t);
    });
  });
  return exact.concat(starts, others);
}

export class Lexicon {
  books: Book[] = [];
  words: Map<string, Card> = new Map<string, Card>();
  private forms: Map<string, string[]> = new Map<string, string[]>();

  load(data: Library): void {
    this.books = data.books;
    this.words.clear();
    this.forms.clear();
    for (const item of data.cards) {
      this.words.set(item.key, item);
      for (const form of item.cases) {
        const key = normalize(form);
        if (key === '' || key === item.key) continue;
        const nouns = this.forms.get(key) ?? [];
        if (nouns.indexOf(item.key) < 0) nouns.push(item.key);
        this.forms.set(key, nouns);
      }
    }
  }

  search(text: string): Card[] {
    const key = normalize(text);
    if (!key) return [];
    const result: Card[] = [];
    const exact = this.words.get(key);
    if (exact) result.push(exact);
    for (const base of this.forms.get(key) ?? []) {
      const word = this.words.get(base);
      if (word) result.push(word);
    }
    const prefix: Card[] = [];
    const other: Card[] = [];
    const russian = /[а-я]/.test(key);
    this.words.forEach((item: Card) => {
      if (result.indexOf(item) >= 0) return;
      if (!russian && item.meaning === key && result.length < 12) {
        result.push(item);
      } else if (prefix.length < 12 && (russian ? item.key : item.meaning).startsWith(key)) {
        prefix.push(item);
      } else if (!russian && other.length < 12 && item.meaning.includes(key)) {
        other.push(item);
      }
    });
    return result.concat(prefix, other).slice(0, 12);
  }
}

export function schedule(previous: Progress | undefined, rating: number, now: number): Progress {
  const day = 86400000;
  const last = previous?.interval ?? 0;
  let interval = 10 * 60000;
  if (rating === 1) interval = Math.max(4 * 3600000, Math.round(last * 0.6));
  if (rating === 2) interval = Math.min(180 * day, Math.max(day, Math.round(last * 2.2)));
  return { due: now + interval, interval: interval, count: (previous?.count ?? 0) + 1 };
}

export function queue(keys: string[], log: Map<string, Progress>, now: number): string[] {
  const due: string[] = [];
  const fresh: string[] = [];
  for (const key of keys) {
    const record = log.get(key);
    if (!record) fresh.push(key);
    else if (record.due <= now) due.push(key);
  }
  due.sort((a: string, b: string) => (log.get(a)?.due ?? 0) - (log.get(b)?.due ?? 0));
  return due.concat(fresh);
}

export const ROLES: string[] = ['口语搭档', '语法老师', '中俄翻译', '写作教练'];
const TEACHING: string[] = [
  '用一两句自然的初级俄语接着聊，给一句中文提示，最后只追问一个短问题。',
  '先用俄语给出正确示范，再用中文指出格、性、数、体等与提问有关的规则和一个反例。',
  '先给准确译文，再简述语域或歧义。俄文译中文，中文译俄文。严格保留否定、时间、地点和疑问语气。',
  '先给自然的俄语改写，再用中文解释两处最值得改的地方。保持原意，不自行补写事实。'
];

export interface Turn {
  role: string;
  content: string;
}

export function context(role: number, word: Card | undefined, history: Turn[], prompt: string): Turn[] {
  let guide = '你是面向中国学生的俄语老师。' + TEACHING[role] +
    '只输出学习者可见的答案。对不确定的说法说明条件。优先回答本轮问题。';
  if (word) {
    guide += '\n学习者选中的词条供参考：' + word.word + ' ' + word.meaning.slice(0, 180);
    if (word.cases.length === 12) {
      guide += '\n一至六格单数：' + word.cases.slice(0, 6).join('、') +
        '；复数：' + word.cases.slice(6).join('、');
    }
    if (word.ru && !word.machine) guide += '\n例句：' + word.ru + ' ' + word.zh;
  }
  const messages: Turn[] = [{ role: 'system', content: guide }];
  for (const item of history.slice(-8)) {
    messages.push({ role: item.role, content: item.content.slice(0, 1200) });
  }
  messages.push({ role: 'user', content: prompt });
  return messages;
}
