'use strict';

const ALLOWED_FUNCTIONS = new Set([
  'core_webservice_get_site_info',
  'core_enrol_get_users_courses',
  'core_course_get_contents',
  'core_calendar_get_action_events_by_timesort',
  'mod_assign_get_assignments',
  'mod_quiz_get_quizzes_by_courses',
  'mod_assign_get_submission_status',
  'mod_quiz_get_user_attempts',
]);
const MIN_INTERVAL_MS = 150;

class NotAllowedError extends Error {
  constructor(fn) { super(`Moodle function not allowed: ${fn}`); this.name = 'NotAllowedError'; this.fn = fn; }
}
class MoodleError extends Error {
  constructor(fn, code) { super(`${fn} failed: ${code}`); this.name = 'MoodleError'; this.fn = fn; this.code = code; }
}
class TokenInvalidError extends MoodleError {
  constructor(fn = 'moodle') { super(fn, 'invalidtoken'); this.name = 'TokenInvalidError'; }
}

function flatten(prefix, value, out) {
  if (Array.isArray(value)) value.forEach((v, i) => flatten(`${prefix}[${i}]`, v, out));
  else if (value && typeof value === 'object') Object.entries(value).forEach(([k, v]) => flatten(`${prefix}[${k}]`, v, out));
  else out[prefix] = String(value);
  return out;
}

function createClient({ siteUrl, token, post, sleep, now }) {
  const endpoint = String(siteUrl).replace(/\/+$/, '') + '/webservice/rest/server.php';
  let last = null;
  async function call(fn, params = {}) {
    if (!ALLOWED_FUNCTIONS.has(fn)) throw new NotAllowedError(fn);
    if (last !== null) {
      const wait = MIN_INTERVAL_MS - (now() - last);
      if (wait > 0) await sleep(wait);
    }
    const form = { wstoken: token, wsfunction: fn, moodlewsrestformat: 'json' };
    for (const [k, v] of Object.entries(params)) flatten(k, v, form);
    let body;
    try {
      body = await post(endpoint, form);
    } catch (_) {
      throw new MoodleError(fn, 'network');
    } finally {
      last = now();
    }
    if (body && typeof body === 'object' && !Array.isArray(body) && body.exception) {
      const code = String(body.errorcode || 'unknown_error');
      if (code === 'invalidtoken') throw new TokenInvalidError(fn);
      throw new MoodleError(fn, code);
    }
    return body;
  }
  return { call };
}

module.exports = { ALLOWED_FUNCTIONS, createClient, MoodleError, TokenInvalidError, NotAllowedError };
