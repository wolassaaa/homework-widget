'use strict';

const MIN = 60, HOUR = 3600, DAY = 86400;

function formatRemaining(dueAt, now) {
  const diff = dueAt - now;
  const abs = Math.abs(diff);
  if (diff < 0) {
    if (abs < HOUR) return `已过期 ${Math.floor(abs / MIN)} 分钟`;
    if (abs < DAY) return `已过期 ${Math.floor(abs / HOUR)} 小时`;
    return `已过期 ${Math.floor(abs / DAY)} 天`;
  }
  if (diff < HOUR) return `${Math.floor(diff / MIN)} 分钟`;
  if (diff < DAY) return `${Math.floor(diff / HOUR)} 小时`;
  const days = Math.floor(diff / DAY);
  const hours = Math.floor((diff % DAY) / HOUR);
  if (diff < 3 * DAY && hours > 0) return `${days} 天 ${hours} 时`;
  return `${days} 天`;
}

const isPending = item => item.status !== 'submitted';

function urgency(item, now) {
  if (!isPending(item)) return 'done';
  if (item.dueAt === null || item.dueAt === undefined) return 'normal';
  const diff = item.dueAt - now;
  if (diff < DAY) return 'red';
  if (diff < 3 * DAY) return 'amber';
  return 'normal';
}

function bucket(dueAt, now, tzOffsetMinutes) {
  if (dueAt < now) return '已过期';
  const localDay = t => Math.floor((t + tzOffsetMinutes * MIN) / DAY);
  if (localDay(dueAt) === localDay(now)) return '今天';
  if (dueAt - now <= 7 * DAY) return '本周';
  return '之后';
}

const dueKey = item => (item.dueAt === null || item.dueAt === undefined ? Infinity : item.dueAt);

function sortItems(items) {
  return [...items].sort((a, b) =>
    (isPending(a) === isPending(b) ? 0 : isPending(a) ? -1 : 1) || dueKey(a) - dueKey(b));
}

function groupByCourse(items) {
  const groups = new Map();
  for (const item of sortItems(items)) {
    if (!groups.has(item.course)) groups.set(item.course, { course: item.course, courseName: item.courseName, items: [] });
    groups.get(item.course).items.push(item);
  }
  const key = g => {
    const pending = g.items.filter(isPending);
    return pending.length ? [0, Math.min(...pending.map(dueKey))] : [1, Math.min(...g.items.map(dueKey))];
  };
  return [...groups.values()].sort((a, b) => {
    const [ka, kb] = [key(a), key(b)];
    return ka[0] - kb[0] || ka[1] - kb[1];
  });
}

module.exports = { formatRemaining, urgency, bucket, sortItems, groupByCourse };
