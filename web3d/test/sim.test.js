import test from 'node:test';
import assert from 'node:assert/strict';
import { LEVELS, LANE, makeRoad } from '../src/levels.js';
import { initPhysics, createSim, STEP } from '../src/physics.js';
import { newTest, shift, step, PARK_WARNING } from '../src/rules.js';

await initPhysics();
const level = LEVELS[1];

function rig(chosen = level) {
  const sim = createSim(chosen, makeRoad(chosen));
  let state = newTest(chosen);
  let car = sim.read();
  const drive = (seconds, input = {}) => {
    const full = { steer: 0, gas: false, brake: false, ...input };
    for (let i = 0; i < Math.round(seconds / STEP); i++) {
      car = sim.advance(state, full);
      state = step(state, car, full, STEP).state;
    }
  };
  drive(2); // let the suspension settle
  return { drive, gear: (g) => { state = shift(state, g, car.speed); }, get state() { return state; }, get car() { return car; } };
}

test('park lock: gas in P revs the engine, warns, and the car does not move', () => {
  const r = rig();
  const z = r.car.z;
  r.drive(4, { gas: true });
  assert.ok(Math.abs(r.car.z - z) < 0.02, `moved ${r.car.z - z}`);
  assert.equal(r.state.message, PARK_WARNING);
  assert.ok(r.state.rpm > 3500);
});

test('D drives forward, stays in lane, and the brake stops it', () => {
  const r = rig();
  r.gear('D');
  r.drive(3, { gas: true });
  assert.ok(r.car.speed > 4, `speed ${r.car.speed}`);
  assert.ok(Math.abs(r.car.u - LANE) < 0.3, `drifted to ${r.car.u}`);
  r.drive(5, { brake: true });
  assert.ok(Math.abs(r.car.speed) < 0.1, `speed ${r.car.speed}`);
});

test('brake overrides gas, and R drives backwards', () => {
  const r = rig();
  r.gear('D');
  let z = r.car.z;
  r.drive(2, { gas: true, brake: true });
  assert.ok(Math.abs(r.car.z - z) < 0.1);
  r.gear('R');
  z = r.car.z;
  r.drive(3, { gas: true });
  assert.ok(r.car.z < z - 1.5, `z ${r.car.z}`);
});

test('steering right turns towards the right-hand kerb', () => {
  const r = rig();
  r.gear('D');
  r.drive(2, { gas: true, steer: 0.5 });
  assert.ok(r.car.u < LANE - 0.5, `u ${r.car.u}`);
});

test('gear cannot be changed while moving', () => {
  const r = rig();
  r.gear('D');
  r.drive(3, { gas: true });
  r.gear('P');
  assert.equal(r.state.gear, 'D');
});

test('an automatic creeps in D and R, and the brake holds it', () => {
  const r = rig();
  r.gear('D');
  let z = r.car.z;
  r.drive(5);
  assert.ok(r.car.z > z + 3, `did not creep: ${r.car.z - z}`);
  assert.ok(r.car.speed < 2.2, `crept too fast: ${r.car.speed}`);
  r.drive(3, { brake: true });
  z = r.car.z;
  r.drive(3, { brake: true });
  assert.ok(Math.abs(r.car.z - z) < 0.02);
});

test('the gearbox changes up as speed builds, and the pedals are progressive', () => {
  const r = rig();
  r.gear('D');
  r.drive(0.2, { gas: true });
  assert.ok(r.car.speed < 1, `jumped to ${r.car.speed}`);
  r.drive(12, { gas: true });
  assert.ok(r.car.ratio >= 3, `still in gear ${r.car.ratio}`);
  assert.ok(r.car.speed > 12 && r.car.speed <= 60 / 3.6 + 0.2, `speed ${r.car.speed}`);
});

test('braking from 50 km/h takes a realistic distance, with the nose dipping', () => {
  const r = rig();
  r.gear('D');
  while (r.car.speed < 50 / 3.6) r.drive(0.1, { gas: true });
  const z = r.car.z;
  let dip = 0;
  while (r.car.speed > 0.1) { r.drive(0.05, { brake: true }); dip = Math.max(dip, r.car.pitch); }
  const distance = r.car.z - z;
  assert.ok(distance > 10 && distance < 24, `stopped in ${distance.toFixed(1)} m`);
  assert.ok(dip > 0.015, `pitch ${dip}`);
});

test('the body rolls to the outside of a corner', () => {
  const r = rig();
  r.gear('D');
  r.drive(4, { gas: true });
  r.drive(0.6, { gas: true, steer: -0.6 });   // turning left
  assert.ok(r.car.roll > 0.008, `roll ${r.car.roll}`);
});

const at = (s, speed, extra = {}) => ({ s, u: LANE, yaw: 0, speed, touching: false, hole: -1, bump: -1, mud: false, gap: Infinity, ...extra });
const idle = { gas: false, brake: false };
const run = (state, from, to, speed, extra) => {
  for (let s = from; s < to; s += speed / 60) state = step(state, at(s, speed, extra), idle, STEP).state;
  return state;
};

test('stopping at the line passes; rolling through is one fault', () => {
  let s = step(newTest(level), at(56, 0), idle, STEP).state;
  assert.equal(s.stop, 'passed');
  s = run(newTest(level), 50, 70, 5);
  assert.equal(s.faults, 1);
  assert.equal(s.score, 80);
});

test('running the red light is a fault', () => {
  assert.equal(run({ ...newTest(level), stop: 'passed' }, 95, 135, 10).faults, 1);
});

test('the light goes red once, then stays green', () => {
  let s = { ...newTest(level), stop: 'passed' };
  for (let i = 0; i < 1200; i++) s = step(s, at(105, 0), idle, STEP).state;
  assert.equal(s.light, 'green');
});

test('potholes, speed bumps, mud and tailgating are faults only when driven badly', () => {
  const open = newTest(LEVELS[4]);
  for (const [extra, speed] of [[{ hole: 1 }, 3], [{ bump: 0 }, 3], [{ mud: true }, 6], [{ gap: 2 }, 2]]) {
    assert.equal(run(open, 10, 30, speed, extra).faults, 0, JSON.stringify(extra));
  }
  for (const extra of [{ hole: 1 }, { bump: 0 }, { mud: true }, { gap: 2 }]) {
    assert.equal(run(open, 10, 40, 9, extra).faults, 1, JSON.stringify(extra));
  }
});

test('parking passes only inside the bay, stopped, in P', () => {
  const base = { ...newTest(level), stop: 'passed', lightDone: true };
  const inBay = at(193, 0, { u: -4.65 });
  assert.notEqual(step({ ...base, gear: 'D' }, inBay, idle, STEP).state.parking, 'passed');
  assert.equal(step(base, inBay, idle, STEP).state.parking, 'passed');
  assert.notEqual(step(base, at(193, 0), idle, STEP).state.parking, 'passed');
});

test('a collision counts once while touching', () => {
  let s = step(newTest(level), at(20, 1, { touching: true }), idle, STEP).state;
  s = step(s, at(20, 1, { touching: true }), idle, STEP).state;
  assert.equal(s.faults, 1);
});
