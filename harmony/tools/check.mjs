// Run with Node.js 24+ to check the exact ArkTS model code and every packed voice range.
import { readFileSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import assert from 'node:assert/strict';

const load = name => readFileSync(new URL('../entry/src/main/' + name, import.meta.url));
const courseJs = stripTypeScriptTypes(load('ets/model/Course.ets').toString());
const { bounded, challenge, contrast, countSteps } = await import('data:text/javascript;base64,' + Buffer.from(courseJs).toString('base64'));
const study = JSON.parse(load('resources/rawfile/study.json'));
assert.equal(study.stages.length, 6);
assert.equal(study.units.length, 36);
assert.equal(study.pitfalls.length, 100);
assert.equal(study.guide.length, 12);
for (const scene of study.guide) {
  assert.equal(scene.items.length, 10);
  assert.equal(new Set(scene.items.map(pair => pair[1])).size, 10);
  assert.ok(scene.items.every(pair => pair.length === 5 && pair.every(Boolean)));
}
for (const n of [-1, 36, NaN, 1.1]) assert.equal(bounded(n, 36), 0);
assert.equal(bounded(35, 36), 35);
let steps = 0;
for (const unit of study.units) {
  const before = JSON.stringify(unit);
  for (let i = 0; i < countSteps(unit); i++) {
    const q = challenge(unit, i);
    assert.ok(q.prompt && q.why);
    assert.equal(new Set(q.choices).size, 3, unit.title);
    assert.ok(q.choices.includes(q.answer));
    assert.equal(q.answer, i < 3 ? unit.items[i][i % 2] : unit.gap.answers[0]);
    steps++;
  }
  assert.equal(JSON.stringify(unit), before);
}
assert.equal(steps, 132);
for (const [i, p] of study.pitfalls.entries()) {
  assert.equal(study.groups[Math.floor(i / 10)], p.group);
  const q = contrast(p);
  assert.equal(q.answer, p.ru);
  assert.ok(q.why && q.prompt && q.choices.includes(p.wrong) && q.choices.includes(p.ru));
  assert.notEqual(p.ru, p.wrong);
}
console.log('OK · 36 units · 132 questions · 100 contrasts · 120 dialogs');
const source = load('ets/model/Learning.ets').toString();
const js = stripTypeScriptTypes(source);
const { Lexicon, queue, schedule, context, ROLES, findTerms } = await import('data:text/javascript;base64,' + Buffer.from(js).toString('base64'));
const subjects = JSON.parse(load('resources/rawfile/professions.json'));
assert.equal(subjects.length, 26);
assert.equal(findTerms(subjects, '').length, 447);
for (const [index, s] of subjects.entries()) {
  assert.deepEqual(findTerms(subjects, '', index), s.items);
  for (const term of s.items) {
    assert.equal(s.title, term.subject);
    assert.ok(findTerms(subjects, term.ru.toUpperCase()).includes(term));
    assert.ok(findTerms(subjects, term.zh).includes(term));
    assert.ok(findTerms(subjects, term.ru, index).every(t => t.subject === s.title));
  }
}
assert.equal(findTerms(subjects, 'подъе́мная сила')[0].zh, '升力');
assert.equal(findTerms(subjects, '迎角')[0].ru, 'угол атаки');
assert.equal(findTerms(subjects, 'XYZ-no-match').length, 0);
console.log('OK · 26 subjects · 447 terms · bilingual search and scope');
const data = JSON.parse(load('resources/rawfile/library.json'));
const audio = load('resources/rawfile/voices.mp3');
const lex = new Lexicon();
lex.load(data);
assert.equal(lex.books.length, 21);
assert.equal(lex.words.size, 7219);
for (const book of lex.books) {
  assert.equal(new Set(book.keys).size, book.keys.length);
  for (const key of book.keys) assert.ok(lex.words.has(key));
}
for (const item of lex.words.values()) {
  assert.ok(item.meaning && item.word && item.ipa && item.ru && item.zh, item.key);
  assert.ok(item.cases.length === 0 || item.cases.length === 12);
  assert.ok(item.size > 0 && item.start >= 0 && item.start + item.size <= audio.length);
  assert.ok((audio[item.start] === 255 && (audio[item.start + 1] & 224) === 224) ||
    audio.subarray(item.start, item.start + 3).toString() === 'ID3', item.key);
}
const ordered = [...lex.words.values()].sort((a, b) => a.start - b.start);
let offset = 0;
for (const card of ordered) {
  assert.equal(card.start, offset);
  offset += card.size;
}
assert.equal(offset, audio.length);
const city = lex.search('го́Род')[0];
assert.equal(city.key, 'город');
assert.equal(lex.search('городами')[0].key, 'город');
assert.ok(lex.search('城市').some(card => card.key === city.key));
assert.deepEqual(city.cases.slice(0, 6), ['го́род','го́рода','го́роду','го́род','го́родом','го́роде']);
assert.equal(lex.search('    ').length, 0);
assert.ok(lex.search('г').length <= 12);
const now = 100000;
const forgot = schedule(undefined, 0, now);
const unsure = schedule(undefined, 1, now);
const known = schedule(undefined, 2, now);
assert.ok(forgot.due < unsure.due && unsure.due < known.due);
assert.ok(schedule(known, 2, known.due).interval > known.interval);
const log = new Map([['город', forgot], ['улица', known]]);
const keys = ['метро', 'улица', 'город'];
assert.deepEqual(queue(keys, log, now), ['метро']);
assert.deepEqual(queue(keys, log, forgot.due), ['город', 'метро']);
assert.deepEqual(queue(keys, log, known.due), ['город', 'улица', 'метро']);
const prompts = ROLES.map((_, i) => context(i, city, [], '怎么说')[0].content);
assert.equal(new Set(prompts).size, ROLES.length);
assert.ok(prompts.every(text => text.includes('городо́в')));
assert.equal(context(0, undefined, Array(15).fill({role:'user',content:'旧消息'}), '新问题').length, 10);
// Exercise the production request builder and error handling without real credentials.
const coachSource = load('ets/model/Coach.ets').toString().replace(/^import .*$/gm, '');
const createCoach = new Function('http', stripTypeScriptTypes(coachSource).replaceAll('export ', '') + '\nreturn new Coach();');
let lastRequest;
let response = { responseCode: 200, result: JSON.stringify({ choices: [{ message: { content: 'Привет!' } }] }) };
let closed = 0;
const coach = createCoach({
  RequestMethod: { POST: 'POST' },
  HttpDataType: { STRING: 'STRING' },
  createHttp: () => ({
    async request(url, options) {
      lastRequest = { url, options };
      return response;
    },
    destroy() { closed++; }
  })
});
for (const [i, host] of ['dashscope.aliyuncs.com', 'api.deepseek.com'].entries()) {
  const input = context(0, city, [], 'Привет!');
  assert.equal(await coach.reply(i, 'local-test', input), 'Привет!');
  assert.equal(new URL(lastRequest.url).hostname, host);
  assert.equal(lastRequest.options.header.Authorization, 'Bearer local-test');
  assert.deepEqual(JSON.parse(lastRequest.options.extraData).messages, input);
  assert.ok(!lastRequest.options.extraData.includes('local-test'));
}
response = { responseCode: 401 };
await assert.rejects(() => coach.reply(1, 'invalid', []), /密钥/);
assert.equal(closed, 3);
console.log('OK · ' + lex.books.length + ' books · ' + lex.words.size + ' words and voice ranges · ' +
  ordered.filter(card => card.cases.length === 12).length + ' noun tables · search, scheduling, tutor context');
