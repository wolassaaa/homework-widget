'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { render } = require('../src/render.js');
const { W, texts, find } = require('./fake-scriptable.js');

const SITE = 'https://buelearning.hkbu.edu.hk';
const row = (n, extra = {}) => ({ title: `作业 ${n}`, meta: 'COMP3015', remaining: `${n} 天`, urgency: n === 1 ? 'red' : 'normal', kind: 'assignment', status: 'not_submitted', url: `${SITE}/mod/assign/view.php?id=${n}`, ...extra });
const items = (n, extra = {}) => ({ kind: 'items', pending: n, rows: Array.from({ length: n }, (_, i) => row(i + 1)), staleLabel: null, ...extra });
const rowTitles = w => texts(w).filter(t => /^作业 \d+$/.test(t));

test('medium: nearest item large on the left, the next three on the right, the count below', () => {
  const w = render(items(4), 'medium', W);
  const t = texts(w);
  assert.ok(t.includes('最近截止'));
  assert.ok(t.includes('1 天'));
  assert.deepEqual(rowTitles(w), ['作业 1', '作业 2', '作业 3', '作业 4']);
  assert.ok(t.includes('共 4 项没交'));
});

test('medium with more: "还有 N 项" after the visible rows', () => {
  const w = render(items(9), 'medium', W);
  assert.deepEqual(rowTitles(w), ['作业 1', '作业 2', '作业 3', '作业 4']);
  assert.ok(texts(w).includes('还有 5 项'));
});

test('large: header count and up to seven rows', () => {
  const w = render(items(10), 'large', W);
  assert.ok(texts(w).includes('10'));
  assert.ok(texts(w).includes('项没交'));
  assert.equal(rowTitles(w).length, 7);
  assert.ok(texts(w).includes('还有 3 项'));
});

test('extra large: two columns, up to twelve rows', () => {
  const w = render(items(15), 'extraLarge', W);
  assert.equal(rowTitles(w).length, 12);
  assert.ok(texts(w).includes('还有 3 项'));
});

test('small: only the nearest item and the whole widget opens it', () => {
  const w = render(items(4), 'small', W);
  assert.deepEqual(rowTitles(w), ['作业 1']);
  assert.equal(w.url, `${SITE}/mod/assign/view.php?id=1`);
  assert.ok(texts(w).includes('还有 3 项没交'));
});

test('rows open their Moodle page, never another site', () => {
  const m = items(2);
  m.rows[1].url = 'https://evil.example.com/phish';
  const w = render(m, 'large', W);
  const urls = find(w, n => n.url).map(n => n.url);
  assert.ok(urls.includes(`${SITE}/mod/assign/view.php?id=1`));
  assert.ok(!urls.some(u => u.includes('evil')));
});

test('small widget never links outside Moodle', () => {
  const m = items(1);
  m.rows[0].url = 'https://evil.example.com/';
  assert.equal(render(m, 'small', W).url, null);
});

test('stale label is shown', () => {
  assert.ok(texts(render(items(2, { staleLabel: '16:00 的数据' }), 'large', W)).includes('16:00 的数据'));
  assert.ok(texts(render(items(2, { staleLabel: '16:00 的数据' }), 'small', W)).includes('16:00 的数据'));
});

test('exam and unknown rows carry their words', () => {
  const m = items(2);
  m.rows[0] = row(1, { kind: 'exam', meta: 'MATH2205 · 考试' });
  m.rows[1] = row(2, { status: 'unknown', meta: 'MATH2205 · 状态未知' });
  const t = texts(render(m, 'large', W));
  assert.ok(t.includes('MATH2205 · 考试'));
  assert.ok(t.includes('MATH2205 · 状态未知'));
});

for (const family of ['small', 'medium', 'large', 'extraLarge']) {
  test(`${family}: notices`, () => {
    assert.ok(texts(render({ kind: 'no_token' }, family, W)).some(t => t.includes('粘贴')));
    assert.ok(texts(render({ kind: 'token_invalid' }, family, W)).some(t => t.includes('令牌失效')));
    assert.ok(texts(render({ kind: 'all_done' }, family, W)).includes('都交完了'));
    assert.ok(texts(render({ kind: 'loading' }, family, W)).includes('正在读取…'));
  });
}

test('English: header, footer and notices', () => {
  const { ENGLISH } = require('../../core/src/strings.js');
  const t = texts(render(items(10), 'large', W, ENGLISH));
  assert.ok(t.includes('10') && t.includes('to hand in'));
  assert.ok(t.includes('3 more'));
  assert.ok(texts(render(items(4), 'medium', W, ENGLISH)).includes('Due next'));
  assert.ok(texts(render(items(4), 'small', W, ENGLISH)).includes('3 more to hand in'));
  assert.ok(texts(render({ kind: 'no_token' }, 'medium', W, ENGLISH)).some(x => x.includes('paste a Moodle token')));
  assert.ok(texts(render({ kind: 'all_done' }, 'small', W, ENGLISH)).includes('All handed in'));
  assert.ok(!texts(render(items(10), 'extraLarge', W, ENGLISH)).some(x => /[\u4e00-\u9fff]/.test(x) && !/^作业 \d+$|^\d+ 天$/.test(x)), 'only the test rows themselves may be Chinese');
});
