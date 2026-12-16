const test = require('node:test');
const assert = require('node:assert/strict');
const { collect } = require('../src/collect.js');
const { MoodleError, TokenInvalidError } = require('../src/moodle.js');
const { fakeClient } = require('./fake-client.js');
const { SITE, NOW, D, FIX } = require('./fixtures.js');

const byId = snap => Object.fromEntries(snap.items.map(i => [i.id, i]));

test('merges sources, dedupes by modname:cmid, filters to window', async () => {
  const snap = await collect(fakeClient(FIX), { siteUrl: SITE, now: NOW });
  const ids = snap.items.map(i => i.id).sort();
  assert.deepEqual(ids, ['assign:101', 'assign:102', 'quiz:201', 'turnitintooltwo:301', 'workshop:302']);
  assert.equal(snap.items.filter(i => i.id === 'assign:101').length, 1);
  assert.equal(snap.fetchedAt, NOW);
});

test('fills kind, status, course shortname and url', async () => {
  const by = byId(await collect(fakeClient(FIX), { siteUrl: SITE, now: NOW }));
  assert.equal(by['assign:101'].status, 'submitted');
  assert.equal(by['assign:102'].status, 'not_submitted');
  assert.equal(by['quiz:201'].kind, 'exam');
  assert.equal(by['quiz:201'].status, 'not_submitted');
  assert.equal(by['turnitintooltwo:301'].status, 'unknown');
  assert.equal(by['turnitintooltwo:301'].dueAt, NOW + 6 * D);
  assert.equal(by['assign:102'].course, 'COMP3015');
  assert.equal(by['assign:102'].courseName, 'Database Systems');
  assert.equal(by['assign:102'].url, SITE + '/mod/assign/view.php?id=102');
  assert.equal(by['assign:102'].title, '数据库作业 3');
});

test('action events fill a missing due date via module instance', async () => {
  const by = byId(await collect(fakeClient(FIX), { siteUrl: SITE, now: NOW }));
  assert.equal(by['workshop:302'].dueAt, NOW + 3 * D);
  assert.equal(by['workshop:302'].status, 'unknown');
});

test('one failed status call marks only that item unknown', async () => {
  const fix = { ...FIX, mod_assign_get_submission_status: p => {
    if (p.assignid === 1002) throw new MoodleError('mod_assign_get_submission_status', 'network');
    return FIX.mod_assign_get_submission_status(p);
  } };
  const snap = await collect(fakeClient(fix), { siteUrl: SITE, now: NOW });
  const by = byId(snap);
  assert.equal(by['assign:102'].status, 'unknown');
  assert.equal(by['assign:101'].status, 'submitted');
  assert.ok(snap.errors.length >= 1);
});

test('submitted items disappear after their due time; unsubmitted stay 7 days', async () => {
  const later = NOW + 2 * D + 3600;
  const ids = (await collect(fakeClient(FIX), { siteUrl: SITE, now: later })).items.map(i => i.id);
  assert.ok(!ids.includes('assign:101'));
  assert.ok(ids.includes('assign:102'));
  const muchLater = NOW + 8 * D;
  const ids2 = (await collect(fakeClient(FIX), { siteUrl: SITE, now: muchLater })).items.map(i => i.id);
  assert.ok(!ids2.includes('assign:102'));
  assert.ok(ids2.includes('quiz:201'));
});

test('a failed course contents read does not drop the other sources', async () => {
  const fix = { ...FIX, core_course_get_contents: p => {
    if (p.courseid === 9) throw new MoodleError('core_course_get_contents', 'network');
    return FIX.core_course_get_contents(p);
  } };
  const snap = await collect(fakeClient(fix), { siteUrl: SITE, now: NOW });
  const ids = snap.items.map(i => i.id);
  assert.ok(ids.includes('quiz:201'));
  assert.ok(snap.errors.includes('contents:9'));
});

test('TokenInvalidError propagates instead of returning an empty snapshot', async () => {
  const fix = { ...FIX, core_webservice_get_site_info: () => { throw new TokenInvalidError(); } };
  await assert.rejects(collect(fakeClient(fix), { siteUrl: SITE, now: NOW }), TokenInvalidError);
  const fix2 = { ...FIX, mod_assign_get_submission_status: () => { throw new TokenInvalidError(); } };
  await assert.rejects(collect(fakeClient(fix2), { siteUrl: SITE, now: NOW }), TokenInvalidError);
});
