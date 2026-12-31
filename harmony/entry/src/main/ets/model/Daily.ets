export interface SpeechRow {
  topic: string;
  ru: string;
  zh: string;
  start: number;
  size: number;
}

export function speechKey(input: string): string {
  return input.toLowerCase().replace(/\u0301/g, '').replace(/ё/g, 'е').replace(/[\s.,:;!?()«»，。！？、：；“”]/g, '');
}

export function spokenMatches(rows: SpeechRow[], query: string, topic: string = ''): SpeechRow[] {
  const text = speechKey(query);
  const first: SpeechRow[] = [];
  const rest: SpeechRow[] = [];
  if (!text && query.trim()) return rest;
  for (const line of rows) {
    if (topic && line.topic !== topic) continue;
    if (!text) {
      rest.push(line);
      continue;
    }
    const ru = speechKey(line.ru);
    const zh = speechKey(line.zh);
    if (ru === text || zh === text) first.push(line);
    else if (ru.includes(text) || zh.includes(text) || line.topic.includes(text)) rest.push(line);
  }
  return first.concat(rest);
}
