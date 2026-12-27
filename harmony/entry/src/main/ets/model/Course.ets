export interface Stage {
  title: string;
  level: string;
  caption: string;
}

interface Gap {
  prompt: string;
  answers: string[];
  why: string;
}

export interface Unit {
  title: string;
  level: string;
  items: string[][];
  gap?: Gap;
}

export interface Pitfall {
  group: string;
  title: string;
  zh: string;
  ru: string;
  wrong: string;
  why: string;
}

export interface Scene {
  name: string;
  tip: string;
  items: string[][];
}

export interface Pack {
  stages: Stage[];
  units: Unit[];
  pitfalls: Pitfall[];
  groups: string[];
  guide: Scene[];
}

export interface Quiz {
  label: string;
  prompt: string;
  choices: string[];
  answer: string;
  why: string;
}

export function countSteps(unit: Unit): number {
  return unit.items.length + (unit.gap ? 1 : 0);
}

function shuffle(choices: string[]): string[] {
  for (let i = choices.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    const swap = choices[i];
    choices[i] = choices[j];
    choices[j] = swap;
  }
  return choices;
}

export function challenge(unit: Unit, step: number): Quiz {
  const gap = unit.gap;
  if (gap && step === unit.items.length) {
    return { label: '选词填空', prompt: gap.prompt, choices: shuffle(gap.answers.slice()),
      answer: gap.answers[0], why: gap.why };
  }
  const side = step % 2;
  const pair = unit.items[step];
  return { label: side ? '选对应的中文' : '这句话用俄语怎么说？', prompt: pair[1 - side],
    choices: shuffle(unit.items.map((line: string[]) => line[side])), answer: pair[side],
    why: pair[0] + '  ' + pair[1] };
}

export function contrast(item: Pitfall): Quiz {
  return { label: item.title, prompt: item.zh, choices: shuffle([item.ru, item.wrong]), answer: item.ru, why: item.why };
}

export function bounded(value: number, length: number): number {
  return Number.isInteger(value) && value >= 0 && value < length ? value : 0;
}
