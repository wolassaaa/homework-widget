'use strict';
const { MoodleError } = require('../src/moodle.js');

function fakeClient(map) {
  return {
    async call(fn, params = {}) {
      const value = map[fn];
      if (value === undefined) throw new MoodleError(fn, 'not_in_fixture');
      return typeof value === 'function' ? value(params) : value;
    },
  };
}

module.exports = { fakeClient };
