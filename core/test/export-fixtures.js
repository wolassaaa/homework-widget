'use strict';
// Writes the shared Moodle fixtures as JSON for the C# tests. Time fields become offsets from NOW.
const fs = require('node:fs');
const path = require('node:path');
const { NOW, FIX } = require('./fixtures.js');

const TIME_KEYS = new Set(['duedate', 'timeclose', 'timestamp', 'timesort', 'timemodified']);
const relative = value => {
  if (Array.isArray(value)) return value.map(relative);
  if (value && typeof value === 'object') {
    return Object.fromEntries(Object.entries(value).map(([k, v]) => [k, TIME_KEYS.has(k) && Number.isInteger(v) ? v - NOW : relative(v)]));
  }
  return value;
};
const byParam = { core_course_get_contents: ['courseid', [5, 9]], mod_assign_get_submission_status: ['assignid', [1001, 1002]], mod_quiz_get_user_attempts: ['quizid', [2001]] };

const out = {};
for (const [fn, value] of Object.entries(FIX)) {
  if (typeof value === 'function') {
    const [param, keys] = byParam[fn];
    out[fn] = { byParam: param, values: Object.fromEntries(keys.map(k => [String(k), relative(value({ [param]: k }))])) };
  } else {
    out[fn] = relative(value);
  }
}
const target = process.argv[2];
fs.writeFileSync(target, JSON.stringify(out, null, 1));
console.log('wrote', path.resolve(target));
