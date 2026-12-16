'use strict';
// A recording stand-in for Scriptable's widget classes: enough to inspect what render() built.
class Color {
  constructor(hex, alpha = 1) { this.hex = hex; this.alpha = alpha; }
  static dynamic(light, dark) { const c = new Color(light.hex, light.alpha); c.dark = dark; return c; }
}
class Point { constructor(x, y) { this.x = x; this.y = y; } }
class Size { constructor(w, h) { this.width = w; this.height = h; } }
class LinearGradient { constructor() { this.colors = []; this.locations = []; } }
const Font = {};
for (const f of ['systemFont', 'boldSystemFont', 'semiboldSystemFont', 'mediumSystemFont', 'heavySystemFont', 'boldRoundedSystemFont', 'mediumRoundedSystemFont'])
  Font[f] = size => ({ name: f, size });

class Node {
  constructor(type) { this.type = type; this.children = []; this.url = null; this.padding = null; }
  addStack() { const s = new Node('stack'); this.children.push(s); return s; }
  addText(text) { const t = { type: 'text', text: String(text), url: null, align: 'left', rightAlignText() { this.align = 'right'; }, centerAlignText() { this.align = 'center'; }, leftAlignText() { this.align = 'left'; } }; this.children.push(t); return t; }
  addSpacer(n) { const s = { type: 'spacer', length: n === undefined ? null : n }; this.children.push(s); return s; }
  setPadding(t, l, b, r) { this.padding = [t, l, b, r]; }
  layoutHorizontally() { this.direction = 'h'; }
  layoutVertically() { this.direction = 'v'; }
  centerAlignContent() { this.align = 'center'; }
  topAlignContent() { this.align = 'top'; }
  bottomAlignContent() { this.align = 'bottom'; }
}
class ListWidget extends Node {
  constructor() { super('widget'); }
  async presentLarge() { this.presented = 'large'; }
}

function texts(node) {
  const out = [];
  const walk = n => { if (n.type === 'text') out.push(n.text); (n.children || []).forEach(walk); };
  walk(node);
  return out;
}
function find(node, pred) {
  const out = [];
  const walk = n => { if (pred(n)) out.push(n); (n.children || []).forEach(walk); };
  walk(node);
  return out;
}

const W = { ListWidget, Color, Font, LinearGradient, Point, Size };
module.exports = { W, texts, find, Color, ListWidget };
