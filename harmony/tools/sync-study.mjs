// Development only. The installed app never needs access to the Android project.
import { readFileSync, writeFileSync } from 'node:fs';
import assert from 'node:assert/strict';

const load = file => JSON.parse(readFileSync(new URL('../../app/src/main/assets/' + file + '.json', import.meta.url)));
const trail = load('trail-lessons');
const stages = trail.stages;
const units = [...load('course-desk').units, ...trail.units];
const pitfalls = load('learning-pitfalls');
const guide = load('life-guide');
const groups = [...new Set(pitfalls.map(p => p.group))];
assert.equal(stages.length, 6);
assert.equal(units.length, 36);
assert.equal(pitfalls.length, 100);
assert.equal(groups.length, 10);
assert.equal(guide.length, 12);
assert.ok(pitfalls.every((p, i) => p.group === groups[Math.floor(i / 10)]));
assert.ok(guide.every(g => g.items.length === 10 && g.items.every(item => item.length === 5 && item.every(Boolean))));
assert.ok(units.every(u => u.items.length === 3 && u.items.every(pair => pair.length === 2 && pair.every(Boolean))));
assert.equal(units.filter(u => u.gap).length, 24);
const json = JSON.stringify({stages, units, pitfalls, groups, guide});
const target = new URL('../entry/src/main/resources/rawfile/study.json', import.meta.url);
if (process.argv.includes('--check')) assert.equal(readFileSync(target, 'utf8'), json);
else writeFileSync(target, json);
console.log('36 units, 100 pitfalls, 120 dialogs');
