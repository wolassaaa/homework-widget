'use strict';
// What a widget shows, decided without Scriptable so it can be tested. Port of Android ViewModels.kt.
const { formatRemaining, urgency, sortItems } = require('../../core/src/present.js');

const SITE = 'https://buelearning.hkbu.edu.hk';
const STALE_AFTER = 3600;

function isAllowedLink(url) {
  return typeof url === 'string' && url.startsWith(SITE + '/');
}

const isPending = item => item.status !== 'submitted';
const pad = n => String(n).padStart(2, '0');

/** Local wall-clock parts of a Unix time, for a fixed offset from UTC in minutes. */
function local(t, tzOffsetMinutes) {
  const d = new Date((t + tzOffsetMinutes * 60) * 1000);
  return { y: d.getUTCFullYear(), mo: d.getUTCMonth() + 1, d: d.getUTCDate(), h: d.getUTCHours(), mi: d.getUTCMinutes() };
}

function staleLabel(fetchedAt, now, tzOffsetMinutes) {
  if (now - fetchedAt <= STALE_AFTER) return null;
  const at = local(fetchedAt, tzOffsetMinutes), today = local(now, tzOffsetMinutes);
  const sameDay = at.y === today.y && at.mo === today.mo && at.d === today.d;
  return (sameDay ? '' : `${at.mo}/${at.d} `) + `${pad(at.h)}:${pad(at.mi)} 的数据`;
}

function widgetModel({ hasToken, state, snapshot, now, tzOffsetMinutes }) {
  if (!hasToken) return { kind: 'no_token' };
  if (state && state.state === 'token_invalid') return { kind: 'token_invalid' };
  if (!snapshot) return { kind: 'loading' };
  const pending = sortItems((snapshot.items || []).filter(isPending));
  if (!pending.length) return { kind: 'all_done' };
  const rows = pending.map(i => ({
    title: i.title,
    meta: i.course + (i.kind === 'exam' ? ' · 考试' : i.status === 'unknown' ? ' · 状态未知' : ''),
    remaining: i.dueAt === null || i.dueAt === undefined ? '未定' : formatRemaining(i.dueAt, now),
    urgency: urgency(i, now),
    kind: i.kind,
    status: i.status,
    url: i.url,
  }));
  return { kind: 'items', pending: pending.length, rows, staleLabel: staleLabel(snapshot.fetchedAt, now, tzOffsetMinutes) };
}

module.exports = { widgetModel, isAllowedLink, SITE };
