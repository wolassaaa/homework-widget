const test = require('node:test');
const assert = require('node:assert/strict');
const { createClient, TokenInvalidError, MoodleError, NotAllowedError } = require('../src/moodle.js');

const SITE = 'https://buelearning.hkbu.edu.hk';
const noSleep = async () => {};

test('rejects functions outside the whitelist', async () => {
  const c = createClient({ siteUrl: SITE, token: 't', post: async () => ({}), sleep: noSleep, now: () => 0 });
  await assert.rejects(c.call('core_user_update_users'), NotAllowedError);
});

test('sends token, function and json format to the REST endpoint', async () => {
  let seen;
  const c = createClient({ siteUrl: SITE, token: 'abc', post: async (u, f) => { seen = { u, f }; return {}; }, sleep: noSleep, now: () => 0 });
  await c.call('mod_assign_get_assignments', { courseids: [5, 9] });
  assert.equal(seen.u, SITE + '/webservice/rest/server.php');
  assert.deepEqual(seen.f, { wstoken: 'abc', wsfunction: 'mod_assign_get_assignments', moodlewsrestformat: 'json', 'courseids[0]': '5', 'courseids[1]': '9' });
});

test('spaces calls at least 150 ms apart', async () => {
  let t = 0;
  const waits = [];
  const c = createClient({ siteUrl: SITE, token: 't', post: async () => ({}), sleep: async ms => { waits.push(ms); t += ms; }, now: () => t });
  await c.call('core_webservice_get_site_info');
  t += 40;
  await c.call('core_webservice_get_site_info');
  assert.deepEqual(waits, [110]);
});

test('maps invalidtoken to TokenInvalidError and other exceptions to MoodleError', async () => {
  const mk = body => createClient({ siteUrl: SITE, token: 't', post: async () => body, sleep: noSleep, now: () => 0 });
  await assert.rejects(mk({ exception: 'moodle_exception', errorcode: 'invalidtoken' }).call('core_webservice_get_site_info'), TokenInvalidError);
  await assert.rejects(mk({ exception: 'x', errorcode: 'nopermissions' }).call('core_webservice_get_site_info'),
    e => e instanceof MoodleError && e.code === 'nopermissions');
});

test('error messages never contain the token', async () => {
  const c = createClient({ siteUrl: SITE, token: 'SECRET123', post: async () => { throw new Error('boom SECRET123'); }, sleep: noSleep, now: () => 0 });
  await assert.rejects(c.call('core_webservice_get_site_info'), e => e instanceof MoodleError && e.code === 'network' && !String(e.message).includes('SECRET123'));
});
