'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { widgetModel, isAllowedLink } = require('../src/model.js');

const SITE = 'https://buelearning.hkbu.edu.hk';
const NOW = 1765872000, H = 3600, D = 86400, HK = 480;
const item = (id, dt, status = 'not_submitted', kind = 'assignment', course = 'COMP3015') => ({
  id, modname: 'assign', kind, title: `T${id}`, course, courseName: `${course} name`,
  dueAt: dt === null ? null : NOW + dt, status, url: `${SITE}/mod/assign/view.php?id=1`,
});
const snap = (items, at = NOW) => ({ fetchedAt: at, items, errors: [] });
const ok = { state: 'ok', staleSince: null };
const m = (o) => widgetModel({ hasToken: true, state: ok, now: NOW, tzOffsetMinutes: HK, ...o });

test('only school Moodle links are allowed', () => {
  assert.equal(isAllowedLink(`${SITE}/mod/assign/view.php?id=1`), true);
  assert.equal(isAllowedLink('http://buelearning.hkbu.edu.hk/x'), false);
  assert.equal(isAllowedLink('https://buelearning.hkbu.edu.hk.evil.com/'), false);
  assert.equal(isAllowedLink('https://example.com/'), false);
  assert.equal(isAllowedLink(null), false);
});

test('no token', () => assert.deepEqual(m({ hasToken: false, snapshot: null }), { kind: 'no_token' }));
test('token invalid even with data', () => assert.deepEqual(m({ state: { state: 'token_invalid' }, snapshot: snap([item('a', D)]) }), { kind: 'token_invalid' }));
test('loading before the first snapshot', () => assert.deepEqual(m({ snapshot: null }), { kind: 'loading' }));
test('all done', () => assert.deepEqual(m({ snapshot: snap([item('a', D, 'submitted')]) }), { kind: 'all_done' }));

test('rows are open items by due date, with words', () => {
  const r = m({ snapshot: snap([
    item('late', 9 * D), item('exam', 3 * D + H, 'not_submitted', 'exam'), item('soon', 4 * H),
    item('unk', 2 * D + 23 * H, 'unknown'), item('done', H, 'submitted'),
  ]) });
  assert.equal(r.kind, 'items');
  assert.equal(r.pending, 4);
  assert.deepEqual(r.rows.map(x => x.title), ['Tsoon', 'Tunk', 'Texam', 'Tlate']);
  assert.deepEqual(r.rows[0], { title: 'Tsoon', meta: 'COMP3015', remaining: '4 小时', urgency: 'red', kind: 'assignment', status: 'not_submitted', url: `${SITE}/mod/assign/view.php?id=1` });
  assert.equal(r.rows[1].meta, 'COMP3015 · 状态未知');
  assert.equal(r.rows[1].urgency, 'amber');
  assert.equal(r.rows[2].meta, 'COMP3015 · 考试');
  assert.equal(r.staleLabel, null);
});

test('stale label after an hour, with the date when not today', () => {
  assert.equal(m({ snapshot: snap([item('a', D)]), now: NOW + 59 * 60 }).staleLabel, null);
  // NOW is 16:00 in Hong Kong.
  assert.equal(m({ snapshot: snap([item('a', D)]), now: NOW + 61 * 60 }).staleLabel, '16:00 的数据');
  assert.equal(m({ snapshot: snap([item('a', 3 * D)]), now: NOW + 30 * H }).staleLabel, '12/16 16:00 的数据');
});

test('item without a due date', () => assert.equal(m({ snapshot: snap([item('a', null)]) }).rows[0].remaining, '未定'));

test('English words when the system language is English', () => {
  const { ENGLISH } = require('../../core/src/strings.js');
  const r = m({ strings: ENGLISH, snapshot: snap([item('e', 3 * D, 'not_submitted', 'exam'), item('u', 2 * D, 'unknown'), item('n', null)], NOW - 2 * H) });
  assert.deepEqual(r.rows.map(x => x.meta), ['COMP3015 · Status unknown', 'COMP3015 · Exam', 'COMP3015']);
  assert.deepEqual(r.rows.map(x => x.remaining), ['2 d', '3 d', 'No date']);
  assert.equal(r.staleLabel, 'Data from 14:00');
});
