'use strict';

const DEFAULT_EXAM_KEYWORDS = ['exam', 'midterm', 'mid-term', 'final', 'test', '考试', '期中', '期末'];

function classifyKind(modname, title, keywords = DEFAULT_EXAM_KEYWORDS) {
  const name = String(title || '').toLowerCase();
  if (keywords.some(k => k && name.includes(String(k).toLowerCase()))) return 'exam';
  if (modname === 'quiz') return 'quiz';
  return 'assignment';
}

function assignStatus(response) {
  if (!response || typeof response !== 'object') return 'unknown';
  const attempt = response.lastattempt;
  if (attempt == null) return 'not_submitted';
  if (typeof attempt !== 'object') return 'unknown';
  const submission = attempt.submission;
  if (submission == null) return 'not_submitted';
  if (typeof submission !== 'object') return 'unknown';
  const status = String(submission.status || '').toLowerCase();
  if (status === 'submitted') return 'submitted';
  if (status === 'draft' || status === 'new' || status === 'reopened') return 'not_submitted';
  return 'unknown';
}

function quizStatus(response) {
  if (!response || typeof response !== 'object' || !Array.isArray(response.attempts)) return 'unknown';
  if (response.attempts.length === 0) return 'not_submitted';
  const states = new Set(response.attempts.filter(a => a && typeof a === 'object').map(a => a.state));
  if (states.has('finished')) return 'submitted';
  if (states.has('inprogress') || states.has('overdue')) return 'not_submitted';
  return 'unknown';
}

module.exports = { DEFAULT_EXAM_KEYWORDS, classifyKind, assignStatus, quizStatus };
