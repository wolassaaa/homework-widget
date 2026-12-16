'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { forLanguage, CHINESE, ENGLISH } = require('../src/strings.js');
const { formatRemaining, bucket } = require('../src/present.js');

const NOW = 1765872000, H = 3600, D = 86400;
const CJK = /[\u4e00-\u9fff\u3000-\u303f\uff01-\uff5e]/;

test('Chinese only when the system language is Chinese', () => {
  for (const tag of ['zh', 'zh-Hans', 'zh-Hant-HK', 'zh_CN', 'ZH']) assert.equal(forLanguage(tag), CHINESE, tag);
  for (const tag of ['en', 'en-US', 'ja-JP', '', null, undefined]) assert.equal(forLanguage(tag), ENGLISH, String(tag));
});

test('English remaining text', () => {
  assert.equal(formatRemaining(NOW + 45 * 60, NOW, ENGLISH), '45 min');
  assert.equal(formatRemaining(NOW + 5 * H, NOW, ENGLISH), '5 h');
  assert.equal(formatRemaining(NOW + D + 6 * H, NOW, ENGLISH), '1 d 6 h');
  assert.equal(formatRemaining(NOW + 4 * D + 3 * H, NOW, ENGLISH), '4 d');
  assert.equal(formatRemaining(NOW - 2 * H, NOW, ENGLISH), '2 h overdue');
  assert.equal(formatRemaining(NOW - 10 * 60, NOW, ENGLISH), '10 min overdue');
  assert.equal(formatRemaining(NOW + 5 * H, NOW), '5 小时');
});

test('bucket codes are named in both languages', () => {
  assert.deepEqual(['overdue', 'today', 'week', 'later'].map(CHINESE.bucket), ['已过期', '今天', '本周', '之后']);
  assert.deepEqual(['overdue', 'today', 'week', 'later'].map(ENGLISH.bucket), ['Overdue', 'Today', 'This week', 'Later']);
  assert.equal(bucket(NOW - H, NOW, 480), 'overdue');
});

test('every text exists in both languages and English has no Chinese', () => {
  const sample = v => (typeof v === 'function' ? v(3, 'x', 'y') : v);
  assert.deepEqual(Object.keys(ENGLISH).sort(), Object.keys(CHINESE).sort());
  assert.ok(Object.keys(ENGLISH).length > 25);
  for (const key of Object.keys(ENGLISH)) {
    const en = sample(ENGLISH[key]), zh = sample(CHINESE[key]);
    assert.ok(typeof en === 'string' && en.trim(), key + ' en');
    assert.ok(typeof zh === 'string' && zh.trim(), key + ' zh');
    assert.ok(!CJK.test(en), `${key}: ${en}`);
  }
});
