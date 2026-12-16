'use strict';
const { classifyKind, assignStatus, quizStatus, DEFAULT_EXAM_KEYWORDS } = require('./classify.js');
const { TokenInvalidError } = require('./moodle.js');

const DAY = 86400;
const PAST_WINDOW = 7 * DAY;
const FUTURE_WINDOW = 30 * DAY;
const ASSESS_MODULES = new Set(['assign', 'quiz', 'turnitintooltwo', 'lesson', 'workshop', 'choice', 'feedback', 'h5pactivity']);
const DUE_LABELS = new Set(['due', 'due date', 'closes', 'close', 'closing date', '截止日期', '截止时间', '到期日']);

function validTimestamp(value) {
  return Number.isInteger(value) && value > 0 ? value : null;
}

function moduleDue(module) {
  if (!Array.isArray(module.dates)) return null;
  const found = new Set();
  for (const entry of module.dates) {
    if (!entry || typeof entry !== 'object') continue;
    const label = String(entry.label || '').trim().replace(/[:：]+$/, '').trim().toLowerCase();
    const ts = validTimestamp(entry.timestamp);
    if (DUE_LABELS.has(label) && ts) found.add(ts);
  }
  return found.size === 1 ? [...found][0] : null;
}

async function collect(client, { siteUrl, now, keywords = DEFAULT_EXAM_KEYWORDS }) {
  const site = String(siteUrl).replace(/\/+$/, '');
  const errors = [];
  const read = async (fn, params, label) => {
    try {
      return await client.call(fn, params);
    } catch (e) {
      if (e instanceof TokenInvalidError) throw e;
      errors.push(label || fn);
      return null;
    }
  };

  const info = await client.call('core_webservice_get_site_info');
  const courses = (await client.call('core_enrol_get_users_courses', { userid: info.userid })) || [];
  const courseById = new Map(courses.filter(c => c && Number.isInteger(c.id)).map(c => [c.id, c]));
  const courseids = [...courseById.keys()];

  const records = new Map();        // id -> record
  const instanceOf = new Map();     // id -> activity instance id
  const cmidOfInstance = new Map(); // `${modname}:${instance}` -> cmid
  const put = (modname, cmid, fields) => {
    const id = `${modname}:${cmid}`;
    const existing = records.get(id);
    if (existing) {
      if (!existing.dueAt && fields.dueAt) existing.dueAt = fields.dueAt;
      if (!existing.url && fields.url) existing.url = fields.url;
      return existing;
    }
    const course = courseById.get(fields.courseId) || {};
    const record = {
      id, modname, kind: classifyKind(modname, fields.title, keywords), title: fields.title,
      course: course.shortname || '', courseName: course.fullname || '',
      dueAt: fields.dueAt || null, status: 'unknown',
      url: fields.url && String(fields.url).startsWith(site + '/') ? fields.url : `${site}/mod/${modname}/view.php?id=${cmid}`,
    };
    records.set(id, record);
    return record;
  };

  const assigns = await read('mod_assign_get_assignments', { courseids }, 'assignments');
  for (const course of (assigns && assigns.courses) || []) {
    for (const a of (course && course.assignments) || []) {
      if (!a || !Number.isInteger(a.cmid)) continue;
      put('assign', a.cmid, { title: a.name, courseId: a.course ?? course.id, dueAt: validTimestamp(a.duedate) });
      instanceOf.set(`assign:${a.cmid}`, a.id);
      cmidOfInstance.set(`assign:${a.id}`, a.cmid);
    }
  }
  const quizzes = await read('mod_quiz_get_quizzes_by_courses', { courseids }, 'quizzes');
  for (const q of (quizzes && quizzes.quizzes) || []) {
    if (!q || !Number.isInteger(q.coursemodule)) continue;
    put('quiz', q.coursemodule, { title: q.name, courseId: q.course, dueAt: validTimestamp(q.timeclose) });
    instanceOf.set(`quiz:${q.coursemodule}`, q.id);
    cmidOfInstance.set(`quiz:${q.id}`, q.coursemodule);
  }

  for (const courseId of courseids) {
    const sections = await read('core_course_get_contents', { courseid: courseId }, `contents:${courseId}`);
    for (const section of sections || []) {
      for (const m of (section && section.modules) || []) {
        if (!m || !ASSESS_MODULES.has(m.modname) || !Number.isInteger(m.id) || typeof m.name !== 'string') continue;
        put(m.modname, m.id, { title: m.name, courseId, dueAt: moduleDue(m), url: m.url });
        if (Number.isInteger(m.instance)) {
          cmidOfInstance.set(`${m.modname}:${m.instance}`, m.id);
          if (!instanceOf.has(`${m.modname}:${m.id}`)) instanceOf.set(`${m.modname}:${m.id}`, m.instance);
        }
      }
    }
  }

  const events = await read('core_calendar_get_action_events_by_timesort',
    { timesortfrom: now - PAST_WINDOW, limitnum: 50 }, 'events');
  for (const ev of (events && events.events) || []) {
    if (!ev) continue;
    const cmid = cmidOfInstance.get(`${ev.modulename}:${ev.instance}`);
    const record = cmid !== undefined && records.get(`${ev.modulename}:${cmid}`);
    if (record && !record.dueAt) record.dueAt = validTimestamp(ev.timesort);
  }

  const inWindow = r => r.dueAt === null || (r.dueAt >= now - PAST_WINDOW && r.dueAt <= now + FUTURE_WINDOW);
  const items = [...records.values()].filter(inWindow);
  for (const item of items) {
    const instance = instanceOf.get(item.id);
    if (instance === undefined || (item.modname !== 'assign' && item.modname !== 'quiz')) continue;
    if (item.modname === 'assign') {
      const value = await read('mod_assign_get_submission_status', { assignid: instance }, `status:${item.id}`);
      item.status = assignStatus(value);
    } else {
      const value = await read('mod_quiz_get_user_attempts', { quizid: instance, status: 'all' }, `status:${item.id}`);
      item.status = quizStatus(value);
    }
  }

  return {
    fetchedAt: now,
    items: items.filter(i => !(i.status === 'submitted' && i.dueAt !== null && i.dueAt < now)),
    errors,
  };
}

module.exports = { collect, moduleDue };
