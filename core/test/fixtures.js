'use strict';
// Hand-written Moodle responses, times relative to NOW so the window rules are exercised.
const SITE = 'https://buelearning.hkbu.edu.hk';
const NOW = 1765872000;
const H = 3600, D = 86400;
const view = (mod, id) => `${SITE}/mod/${mod}/view.php?id=${id}`;

const FIX = {
  core_webservice_get_site_info: { userid: 42, sitename: 'BU' },
  core_enrol_get_users_courses: [
    { id: 5, shortname: 'COMP3015', fullname: 'Database Systems' },
    { id: 9, shortname: 'MATH2205', fullname: 'Linear Algebra' },
  ],
  mod_assign_get_assignments: { courses: [
    { id: 5, assignments: [
      { id: 1001, cmid: 101, course: 5, name: 'Essay draft', duedate: NOW + 2 * D },
      { id: 1002, cmid: 102, course: 5, name: '数据库作业 3', duedate: NOW + 5 * H },
      { id: 1003, cmid: 103, course: 5, name: 'Project proposal', duedate: NOW + 40 * D },
    ] },
    { id: 9, assignments: [] },
  ] },
  mod_quiz_get_quizzes_by_courses: { quizzes: [
    { id: 2001, coursemodule: 201, course: 9, name: 'Midterm Exam', timeclose: NOW + 4 * D },
  ] },
  core_course_get_contents: ({ courseid }) => courseid === 5 ? [
    { modules: [
      { id: 101, instance: 1001, modname: 'assign', name: 'Essay draft', url: view('assign', 101), dates: [{ label: 'Due:', timestamp: NOW + 2 * D }] },
      { id: 102, instance: 1002, modname: 'assign', name: '数据库作业 3', url: view('assign', 102), dates: [] },
      { id: 103, instance: 1003, modname: 'assign', name: 'Project proposal', url: view('assign', 103), dates: [] },
      { id: 150, instance: 1, modname: 'forum', name: 'News', url: view('forum', 150) },
    ] },
  ] : [
    { modules: [
      { id: 201, instance: 2001, modname: 'quiz', name: 'Midterm Exam', url: view('quiz', 201), dates: [] },
      { id: 301, instance: 3001, modname: 'turnitintooltwo', name: 'Reading reflection', url: view('turnitintooltwo', 301), dates: [{ label: 'Due date', timestamp: NOW + 6 * D }] },
      { id: 302, instance: 3002, modname: 'workshop', name: 'Peer review', url: view('workshop', 302), dates: [] },
    ] },
  ],
  core_calendar_get_action_events_by_timesort: { events: [
    { id: 9001, modulename: 'workshop', instance: 3002, timesort: NOW + 3 * D, course: { id: 9 } },
    { id: 9002, modulename: 'assign', instance: 99999, timesort: NOW + 1 * D, course: { id: 5 } },
  ] },
  mod_assign_get_submission_status: ({ assignid }) => assignid === 1001
    ? { lastattempt: { submission: { status: 'submitted', timemodified: NOW - 3 * H } } }
    : { lastattempt: { submission: { status: 'draft' } } },
  mod_quiz_get_user_attempts: () => ({ attempts: [] }),
};

module.exports = { SITE, NOW, H, D, FIX };
