// A simple autopilot drives every level, to prove that each one can be passed.
import test from 'node:test';
import assert from 'node:assert/strict';
import { LEVELS, LANE, makeRoad } from '../src/levels.js';
import { initPhysics, createSim, STEP } from '../src/physics.js';
import { newTest, shift, step } from '../src/rules.js';

await initPhysics();
const clamp = (v) => Math.max(-1, Math.min(1, v));

function drive(level) {
  const road = makeRoad(level);
  const sim = createSim(level, road);
  let state = newTest(level);
  let car = sim.read();
  const log = [];
  let t = 0;
  const tick = (input) => {
    car = sim.advance(state, input);
    const r = step(state, car, input, STEP);
    if (r.events.includes('fault')) log.push(`${r.state.message} @${car.s.toFixed(0)} u=${car.u.toFixed(1)} v=${(car.speed * 3.6).toFixed(0)}`);
    state = r.state;
    t += STEP;
    assert.ok(t < 300, `stuck at s=${car.s.toFixed(1)} u=${car.u.toFixed(1)} v=${car.speed.toFixed(2)} ${log}`);
  };
  const gear = (g) => { state = shift(state, g, car.speed); assert.equal(state.gear, g, `could not select ${g} at ${car.speed}`); };
  // Positive steer is right, which lowers u and yaw. Looking ahead handles the bends.
  const lane = () => clamp((car.u - LANE) * 0.3 + (car.yaw - (road.heading(car.s + 6) - road.heading(car.s))) * 2.2);
  const pace = (v) => {
    const gentle = car.mud ? 5 : v;
    return { steer: lane(), gas: car.speed < gentle && car.gap > 9, brake: car.speed > gentle + 0.6 || car.gap < 7 };
  };
  const slow = level.potholes || level.bumps ? 4.6 : 7;
  const cruise = (to, v = slow) => { while (car.s < to && !state.finished) tick(pace(v)); };
  const halt = () => { while (Math.abs(car.speed) > 0.05) tick({ steer: lane(), gas: false, brake: true }); };

  for (let i = 0; i < 120; i++) tick({ steer: 0, gas: false, brake: false });
  gear('D');
  if (level.stop) { cruise(level.stop - 12); cruise(level.stop - 5, 3); halt(); }
  if (level.light) {
    cruise(level.light - 28);
    cruise(level.light - 8, 4); halt();
    while (state.light === 'red') tick({ steer: 0, gas: false, brake: true });
  }
  if (level.bay) {
    const b = level.bay;
    cruise(b.minS + 8, level.potholes ? 4.6 : 6); cruise(b.minS + 12.5, 2); halt();
    gear('R');
    while (car.yaw < 0.78) tick({ steer: 1, gas: car.speed > -1.2, brake: false });
    while (car.yaw > 0.03) tick({ steer: -1, gas: car.speed > -1.2, brake: false });
    halt(); gear('P');
    for (let i = 0; i < 30; i++) tick({ steer: 0, gas: false, brake: true });
  } else cruise(level.finish + 1);
  sim.free();
  return { state, log, car };
}

for (const level of LEVELS) {
  test(`level ${level.id} (${level.name}) can be passed`, () => {
    const { state, log, car } = drive(level);
    assert.ok(state.finished && state.passed && state.faults === 0,
      `score ${state.score} parking ${state.parking} s=${car.s.toFixed(1)} u=${car.u.toFixed(2)} yaw=${car.yaw.toFixed(2)}\n${log.join('\n')}`);
  });
}
