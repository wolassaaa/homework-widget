const test = require('node:test');
const assert = require('node:assert/strict');
const { classifyKind, assignStatus, quizStatus, DEFAULT_EXAM_KEYWORDS } = require('../src/classify.js');

test('exam keyword wins over modname', () => {
  assert.equal(classifyKind('quiz', 'Midterm Exam'), 'exam');
  assert.equal(classifyKind('assign', 'COMP3015 期末项目'), 'exam');
  assert.equal(classifyKind('quiz', 'Weekly quiz 4'), 'quiz');
  assert.equal(classifyKind('assign', 'Essay draft'), 'assignment');
  assert.equal(classifyKind('turnitintooltwo', 'Final report'), 'exam');
  assert.equal(classifyKind('workshop', 'Peer review'), 'assignment');
});

test('keywords are case-insensitive and overridable', () => {
  assert.equal(classifyKind('assign', 'MIDTERM'), 'exam');
  assert.equal(classifyKind('assign', 'Midterm', ['quizzz']), 'assignment');
  assert.ok(DEFAULT_EXAM_KEYWORDS.includes('期中'));
});

test('assign status mapping', () => {
  assert.equal(assignStatus({ lastattempt: { submission: { status: 'submitted' } } }), 'submitted');
  for (const s of ['draft', 'new', 'reopened']) {
    assert.equal(assignStatus({ lastattempt: { submission: { status: s } } }), 'not_submitted');
  }
  assert.equal(assignStatus({ lastattempt: null }), 'not_submitted');
  assert.equal(assignStatus({ lastattempt: { submission: { status: 'weird' } } }), 'unknown');
  assert.equal(assignStatus(null), 'unknown');
});

test('quiz status mapping', () => {
  assert.equal(quizStatus({ attempts: [{ state: 'finished' }] }), 'submitted');
  assert.equal(quizStatus({ attempts: [{ state: 'inprogress' }] }), 'not_submitted');
  assert.equal(quizStatus({ attempts: [] }), 'not_submitted');
  assert.equal(quizStatus({}), 'unknown');
  assert.equal(quizStatus(null), 'unknown');
});
