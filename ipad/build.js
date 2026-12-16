'use strict';
// Bundles core/src + ipad/src into one Scriptable script: dist/作业.js
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const sources = [
  'core/src/strings.js', 'core/src/classify.js', 'core/src/moodle.js', 'core/src/collect.js', 'core/src/present.js',
  'ipad/src/model.js', 'ipad/src/refresh.js', 'ipad/src/render.js', 'ipad/src/main.js',
];
const { DEFAULT_EXAM_KEYWORDS } = require('../core/src/classify.js');
const version = require('./package.json').version;

const modules = sources.map(rel => {
  const code = fs.readFileSync(path.join(root, rel), 'utf8');
  return `  ${JSON.stringify(path.basename(rel))}: function (module, exports, require, setTimeout, clearTimeout) {\n${code}\n  },`;
}).join('\n');

const out = `// Variables used by Scriptable.
// These must be at the very top of the file. Do not edit.
// icon-color: deep-brown; icon-glyph: book;

// 作业小组件 ${version}：一眼看到 Moodle（HKBU）上还剩哪些作业、交了没、还有多久。只看，不提醒。
// 用法见仓库 docs/iPad安装.md。令牌只存在 Scriptable 的钥匙串里。

// 名字里有这些词的算考试（标紫色）。可以改。
const EXAM_KEYWORDS = ${JSON.stringify(DEFAULT_EXAM_KEYWORDS)};

// ---- 以下由 ipad/build.js 生成，不要改 ----
const __sources = {
${modules}
};
const __cache = {};
// Scriptable has Timer instead of setTimeout.
const __setTimeout = typeof setTimeout === 'function' ? setTimeout : (fn, ms) => Timer.schedule(ms, false, fn);
const __clearTimeout = typeof clearTimeout === 'function' ? clearTimeout : t => { if (t) t.invalidate(); };
function __require(p) {
  const name = String(p).split('/').pop();
  if (!__sources[name]) throw new Error('missing module ' + name);
  if (!__cache[name]) {
    const module = { exports: {} };
    __cache[name] = module;
    __sources[name](module, module.exports, __require, __setTimeout, __clearTimeout);
  }
  return __cache[name].exports;
}
await __require('main.js').run({
  config, Script, Keychain, FileManager, Request, Alert, Device, keywords: EXAM_KEYWORDS,
  W: { ListWidget, Color, Font, LinearGradient, Point, Size },
  sleep: ms => new Promise(resolve => __setTimeout(resolve, ms)),
});
`;
fs.mkdirSync(path.join(root, 'dist'), { recursive: true });
const file = path.join(root, 'dist', '作业.js');
fs.writeFileSync(file, out);
console.log(`${file} (${Buffer.byteLength(out)} bytes)`);
