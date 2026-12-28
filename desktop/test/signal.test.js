const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync(require.resolve('../renderer/signal.js'), 'utf8');

// Feed the real frame scheduler precise timestamps. The 2D renderer also
// exercises the fallback used on systems without accelerated WebGL.
function display() {
  let pending, resize, now = 0;
  let draws = 0, points = 0;
  const target = () => new EventTarget();
  const ctx = {
    clearRect() { draws++; points = 0; },
    fillRect(x, y, w, h) {
      if (!Number.isFinite(x+y+w+h+this.globalAlpha)) assert.fail('non-finite point');
      points++;
    }
  };
  const canvas = Object.assign(target(), {
    parentNode: target(), clientWidth: 430, clientHeight: 430,
    getContext: kind => kind === '2d' ? ctx : null
  });
  const document = Object.assign(target(), {hidden: false, getElementById: () => canvas});
  const reduced = Object.assign(target(), {matches: false});
  const window = {};
  vm.runInNewContext(source, {
    window, document, devicePixelRatio: 2, performance: {now: () => now},
    ResizeObserver: class {constructor(cb) {resize = cb;} observe() {}},
    matchMedia: query => query.includes('reduced-motion') ? reduced : target(),
    requestAnimationFrame(cb) { assert.equal(pending, undefined); pending = cb; }
  });
  resize();
  return {
    signal: window.signal, document, reduced,
    tick(ms) {
      const before = draws;
      const cb = pending;
      pending = undefined;
      now += ms;
      cb?.(now);
      return before === draws ? 0 : points;
    }
  };
}

test('visible particles draw on every refresh, including fractional intervals', () => {
  const {signal, tick} = display();
  const points = tick(1000/60);
  assert.ok(points > 0);
  signal.listen('connected');
  for (const hz of [120, 144, 165, 240, 60, 144]) {
    assert.equal(tick(1000/hz), points);
  }
  signal.receive();
  assert.equal(tick(650), points);
  signal.listen('error');
  assert.equal(tick(960), points);
  for (const status of ['waiting', 'sending', 'saving', 'receiving']) {
    signal.transfer({status, incoming: status === 'receiving', size: 100, done: 50});
    assert.equal(tick(1000/144), points);
  }
  signal.transfer(null, true);
  assert.equal(tick(1000/144), points);
});

test('pauses while hidden and paints only changed states with reduced motion', () => {
  const {signal, tick, document, reduced} = display();
  const points = tick(10);
  document.hidden = true;
  document.dispatchEvent(new Event('visibilitychange'));
  assert.equal(tick(20), 0);
  document.hidden = false;
  document.dispatchEvent(new Event('visibilitychange'));
  assert.equal(tick(600), points);
  reduced.matches = true;
  reduced.dispatchEvent(new Event('change'));
  assert.equal(tick(10), points);
  assert.equal(tick(10), 0);
  signal.view('settings');
  assert.equal(tick(10), points);
  assert.equal(tick(40), 0);
});
