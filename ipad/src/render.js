'use strict';
// Builds the Scriptable widget from a widget model. Scriptable's classes come in as `W`, so node tests can record the tree.
const { isAllowedLink } = require('./model.js');
const { CHINESE } = require('../../core/src/strings.js');

const C = {
  ink: ['#231A17', '#F3ECE8'], muted: ['#6E625D', '#B5A9A3'],
  red: ['#A32D2D', '#F09595'], purple: ['#534AB7', '#AFA9EC'], green: ['#3B6D11', '#97C459'],
  glassTop: ['#FFFFFF', '#3A302C'], glassBottom: ['#F4EFEC', '#1A1513'],
};
const PILL = {
  red: [['#FCEBEB', '#791F1F'], ['#4A1B1B', '#F7C1C1']],
  amber: [['#FAEEDA', '#633806'], ['#412402', '#FAC775']],
  normal: [['#EDE6E2', '#4A3F3A'], ['#3A302C', '#E0D6D1']],
  done: [['#F4EFEC', '#6E625D'], ['#2A2220', '#B5A9A3']],
};
const ROWS = { medium: 3, large: 7, extraLarge: 12 };

function make(W, s) {
  const dyn = ([light, dark], la = 1, da = 1) => W.Color.dynamic(new W.Color(light, la), new W.Color(dark, da));
  const color = name => dyn(C[name]);
  const pillColors = u => {
    const [[lb, lf], [db, df]] = PILL[u] || PILL.normal;
    return { bg: dyn([lb, db]), fg: dyn([lf, df]) };
  };

  function text(parent, value, { size = 13, weight = 'systemFont', color: col = 'ink', lines = 1, scale = 1 } = {}) {
    const t = parent.addText(value);
    t.font = W.Font[weight](size);
    t.textColor = typeof col === 'string' ? color(col) : col;
    t.lineLimit = lines;
    if (scale < 1) t.minimumScaleFactor = scale;
    return t;
  }

  function vstack(parent) { const s = parent.addStack(); s.layoutVertically(); return s; }
  function hstack(parent) { const s = parent.addStack(); s.layoutHorizontally(); return s; }

  function mark(parent, row) {
    const [glyph, col] = row.kind === 'exam' ? ['○', 'purple'] : row.status === 'unknown' ? ['?', 'muted'] : ['○', 'red'];
    const box = hstack(parent);
    box.size = new W.Size(16, 0);
    text(box, glyph, { size: 13, weight: 'boldSystemFont', color: col });
  }

  function pill(parent, row) {
    const { bg, fg } = pillColors(row.urgency);
    const p = hstack(parent);
    p.backgroundColor = bg;
    p.cornerRadius = 9;
    p.setPadding(2, 8, 2, 8);
    text(p, row.remaining, { size: 12, weight: 'mediumSystemFont', color: fg });
  }

  function itemRow(parent, row) {
    const r = hstack(parent);
    r.centerAlignContent();
    if (isAllowedLink(row.url)) r.url = row.url;
    mark(r, row);
    const words = vstack(r);
    text(words, row.title, { size: 14, weight: 'mediumSystemFont' });
    text(words, row.meta, { size: 11, color: 'muted' });
    r.addSpacer(6);
    pill(r, row);
    return r;
  }

  function rows(parent, list, gap = 6) {
    list.forEach((row, i) => { if (i) parent.addSpacer(gap); itemRow(parent, row); });
  }

  function notice(w, model, family) {
    const [words, col] = {
      no_token: [s.noToken, 'muted'],
      token_invalid: [s.tokenInvalid, 'red'],
      all_done: [s.allDone, 'green'],
      loading: [s.loading, 'muted'],
    }[model.kind];
    if (family !== 'small') text(w, s.widgetTitle, { size: 15, weight: 'boldSystemFont' });
    w.addSpacer();
    const line = hstack(w);
    line.addSpacer();
    const t = text(line, words, { size: model.kind === 'all_done' ? 20 : 14, weight: 'mediumSystemFont', color: col, lines: 3, scale: 0.8 });
    t.centerAlignText();
    line.addSpacer();
    w.addSpacer();
  }

  /** "Liquid glass"-like: a soft translucent card; Scriptable cannot blur, so this only looks the part. */
  function glass(w) {
    const g = new W.LinearGradient();
    g.colors = [dyn(C.glassTop, 0.92, 0.94), dyn(C.glassBottom, 0.78, 0.94)];
    g.locations = [0, 1];
    g.startPoint = new W.Point(0, 0);
    g.endPoint = new W.Point(1, 1);
    w.backgroundGradient = g;
  }

  function small(w, model) {
    const first = model.rows[0];
    const { bg, fg } = pillColors(first.urgency);
    w.backgroundColor = bg;
    if (isAllowedLink(first.url)) w.url = first.url;
    text(w, s.dueNext, { size: 12, color: fg });
    text(w, first.remaining, { size: 26, weight: 'boldSystemFont', color: fg, scale: 0.6 });
    w.addSpacer(2);
    text(w, first.title, { size: 14, weight: 'mediumSystemFont', color: fg, lines: 3 });
    w.addSpacer();
    const rest = model.pending - 1;
    text(w, model.staleLabel || (rest > 0 ? s.moreLeft(rest) : s.onlyThisOne), { size: 11, color: fg });
  }

  function medium(w, model) {
    const body = hstack(w);
    const left = vstack(body);
    left.size = new W.Size(118, 0);
    const first = model.rows[0];
    if (isAllowedLink(first.url)) left.url = first.url;
    text(left, s.dueNext, { size: 12, color: 'muted' });
    text(left, first.remaining, { size: 26, weight: 'boldSystemFont', color: first.urgency === 'red' ? 'red' : 'ink', scale: 0.6 });
    text(left, first.title, { size: 13, weight: 'mediumSystemFont', lines: 2 });
    left.addSpacer();
    text(left, model.staleLabel || s.totalLeft(model.pending), { size: 11, color: 'muted' });
    body.addSpacer(12);
    const right = vstack(body);
    const shown = model.rows.slice(1, 1 + ROWS.medium);
    rows(right, shown, 5);
    right.addSpacer();
    const more = model.rows.length - 1 - shown.length;
    if (more > 0) text(right, s.moreItems(more), { size: 11, color: 'muted' });
  }

  function header(w, model) {
    const h = hstack(w);
    h.bottomAlignContent();
    text(h, String(model.pending), { size: 28, weight: 'boldSystemFont', color: 'red' });
    h.addSpacer(4);
    text(h, s.toHandIn, { size: 15 });
    if (model.staleLabel) { h.addSpacer(8); text(h, model.staleLabel, { size: 11, color: 'muted' }); }
    h.addSpacer();
  }

  function large(w, model, family) {
    header(w, model);
    w.addSpacer(8);
    const max = ROWS[family];
    const shown = model.rows.slice(0, max);
    if (family === 'extraLarge') {
      const cols = hstack(w);
      const half = Math.ceil(shown.length / 2);
      [shown.slice(0, half), shown.slice(half)].forEach((part, i) => {
        if (i) cols.addSpacer(16);
        const col = vstack(cols);
        rows(col, part, 8);
        col.addSpacer();
      });
    } else {
      rows(w, shown, 8);
    }
    w.addSpacer();
    const more = model.rows.length - shown.length;
    if (more > 0) text(w, s.moreItems(more), { size: 11, color: 'muted' });
  }

  return function render(model, family) {
    const w = new W.ListWidget();
    w.setPadding(14, 16, 14, 16);
    glass(w);
    const size = ['small', 'medium', 'large', 'extraLarge'].includes(family) ? family : 'large';
    if (model.kind !== 'items') notice(w, model, size);
    else if (size === 'small') small(w, model);
    else if (size === 'medium') medium(w, model);
    else large(w, model, size);
    return w;
  };
}

function render(model, family, W, s = CHINESE) {
  return make(W, s)(model, family);
}

module.exports = { render };
