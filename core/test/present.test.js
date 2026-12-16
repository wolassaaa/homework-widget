const test = require('node:test');
const assert = require('node:assert/strict');
const { formatRemaining, urgency, bucket, sortItems, groupByCourse } = require('../src/present.js');
const core = require('../src/index.js');

const H = 3600, D = 86400, NOW = 1765872000;

test('remaining text', () => {
  assert.equal(formatRemaining(NOW + 45 * 60, NOW), '45 分钟');
  assert.equal(formatRemaining(NOW + 5 * H, NOW), '5 小时');
  assert.equal(formatRemaining(NOW + D + 6 * H, NOW), '1 天 6 时');
  assert.equal(formatRemaining(NOW + 2 * D, NOW), '2 天');
  assert.equal(formatRemaining(NOW + 4 * D + 3 * H, NOW), '4 天');
  assert.equal(formatRemaining(NOW - 2 * H, NOW), '已过期 2 小时');
  assert.equal(formatRemaining(NOW - 3 * D, NOW), '已过期 3 天');
  assert.equal(formatRemaining(NOW - 10 * 60, NOW), '已过期 10 分钟');
});

test('urgency thresholds', () => {
  const it = (dt, status = 'not_submitted') => ({ dueAt: NOW + dt, status });
  assert.equal(urgency(it(23 * H), NOW), 'red');
  assert.equal(urgency(it(-1 * H), NOW), 'red');
  assert.equal(urgency(it(71 * H), NOW), 'amber');
  assert.equal(urgency(it(73 * H), NOW), 'normal');
  assert.equal(urgency(it(5 * H, 'submitted'), NOW), 'done');
  assert.equal(urgency({ dueAt: null, status: 'not_submitted' }, NOW), 'normal');
});

test('late-evening deadline still counts as today', () => {
  const hk = 480;
  const tenPm = Date.UTC(2026, 11, 16, 14, 0) / 1000;
  assert.equal(bucket(tenPm + 90 * 60, tenPm, hk), 'today');
  assert.equal(formatRemaining(tenPm + 90 * 60, tenPm), '1 小时');
  assert.equal(bucket(tenPm + 3 * H, tenPm, hk), 'week');
  assert.equal(bucket(tenPm + 8 * D, tenPm, hk), 'later');
  assert.equal(bucket(tenPm - H, tenPm, hk), 'overdue');
});

test('sort and group', () => {
  const items = [
    { id: 'a', course: 'X', dueAt: NOW + 9 * D, status: 'not_submitted' },
    { id: 'b', course: 'Y', dueAt: NOW + 1 * D, status: 'submitted' },
    { id: 'c', course: 'Y', dueAt: NOW + 2 * D, status: 'unknown' },
    { id: 'd', course: 'Z', dueAt: NOW + 1 * D, status: 'submitted' },
  ];
  assert.deepEqual(sortItems(items).map(i => i.id), ['c', 'a', 'b', 'd']);
  assert.deepEqual(groupByCourse(items).map(g => g.course), ['Y', 'X', 'Z']);
  assert.deepEqual(groupByCourse(items)[0].items.map(i => i.id), ['c', 'b']);
});

test('items without a due date sort after dated ones', () => {
  const items = [
    { id: 'n', course: 'X', dueAt: null, status: 'not_submitted' },
    { id: 'a', course: 'X', dueAt: NOW + D, status: 'not_submitted' },
  ];
  assert.deepEqual(sortItems(items).map(i => i.id), ['a', 'n']);
});

test('index exports the public api', () => {
  for (const name of ['createClient', 'collect', 'classifyKind', 'formatRemaining', 'urgency', 'bucket', 'sortItems', 'groupByCourse', 'TokenInvalidError', 'MoodleError', 'DEFAULT_EXAM_KEYWORDS']) {
    assert.ok(core[name], name);
  }
});
