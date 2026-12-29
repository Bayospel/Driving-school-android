// Test rules: gears, park lock, signs, road conditions, parking and scoring.
// No 3D or physics code here, so it can be tested on its own.
import { ROAD_HALF } from './levels.js';

export const CAR = { length: 4.4, width: 1.8, maxForward: 60 / 3.6, maxReverse: 12 / 3.6 };
export const PARK_WARNING = 'Vehicle cannot move while in PARK (P). Shift to D first!';
export const PASS_MARK = 70;
const STOPPED = 0.5 / 3.6;
const kmh = (v) => v / 3.6;

export function newTest(level) {
  return {
    level, gear: 'P', score: 100, faults: 0, rpm: 800,
    stop: level.stop ? 'pending' : 'none', light: 'green', lightTimer: 0, lightDone: !level.light,
    parking: level.bay ? 'pending' : 'none', parkTime: level.bay?.timer ?? 0,
    wrongSide: 0, speeding: 0, tail: 0, offRoad: false, touching: false, hole: -1, bump: -1, mudFast: false,
    finished: false, passed: false, message: '', messageTime: 0,
  };
}

const say = (s, message) => ({ ...s, message, messageTime: 3 });

/** P, D and R can only be selected when the car is (almost) still. */
export function shift(s, gear, speed) {
  if (gear === s.gear) return s;
  if (Math.abs(speed) > kmh(1.5)) return say(s, 'Stop the car before changing gear');
  return { ...s, gear, message: '', messageTime: 0 };
}

/** What the pedals do to the wheels. speed is in m/s, positive forwards. */
export function drivetrain(s, { gas, brake }, speed) {
  if (s.gear === 'P') return { force: 0, brake: 1, locked: true };
  if (brake) return { force: 0, brake: 0.55, locked: false };
  const forward = s.gear === 'D';
  const limit = forward ? CAR.maxForward : CAR.maxReverse;
  const along = forward ? speed : -speed;
  if (gas && along < limit) return { force: forward ? 1 : -0.6, brake: 0, locked: false };
  return { force: 0, brake: gas ? 0 : 0.03, locked: false }; // light engine braking
}

export function nextRpm(s, gas, speed, dt) {
  let target = 800;
  if (gas) target = s.gear === 'P' ? 4200 : 1600 + Math.min(Math.abs(speed) / CAR.maxForward, 1) * 2800;
  else if (s.gear !== 'P') target = 800 + Math.abs(speed) * 120;
  return s.rpm + (target - s.rpm) * Math.min(1, dt * 4);
}

export function corners(u, s, yaw) {
  const hl = CAR.length / 2, hw = CAR.width / 2;
  const fu = Math.sin(yaw), fs = Math.cos(yaw);
  return [[1, 1], [1, -1], [-1, 1], [-1, -1]].map(([a, b]) => [
    u + fu * hl * a + fs * hw * b,
    s + fs * hl * a - fu * hw * b,
  ]);
}

/**
 * car = { s, u, yaw (relative to the road), speed, touching, hole, bump, mud, gap }.
 * hole and bump are the index of the one under a wheel, or -1. gap is metres to the car ahead.
 */
export function step(prev, car, input, dt) {
  const events = [];
  const level = prev.level;
  let s = { ...prev, rpm: nextRpm(prev, input.gas, car.speed, dt) };
  if (s.messageTime > 0) {
    s.messageTime = Math.max(0, s.messageTime - dt);
    if (s.messageTime === 0) s.message = '';
  }
  if (input.gas && s.gear === 'P') { s.message = PARK_WARNING; s.messageTime = 2; }
  if (s.finished) return { state: s, events };

  const fault = (points, message) => {
    s = { ...s, score: Math.max(0, s.score - points), faults: s.faults + 1, message, messageTime: 3.5 };
    events.push('fault');
  };
  const pass = (message) => { s = { ...s, message, messageTime: 3 }; events.push('pass'); };
  const finish = () => {
    s.finished = true;
    s.passed = s.score >= PASS_MARK && s.parking !== 'failed';
    events.push('done');
  };
  const front = car.s + Math.cos(car.yaw) * (CAR.length / 2);
  const speed = Math.abs(car.speed);
  const still = speed <= STOPPED;

  if (s.stop === 'pending') {
    if (front >= level.stop - 10 && front <= level.stop + 0.3 && still) {
      s.stop = 'passed'; pass('Good full stop');
    } else if (front > level.stop + 0.6) {
      s.stop = 'failed'; fault(20, 'Fault: you did not stop at the STOP sign');
    }
  }

  if (!s.lightDone) {
    if (s.light === 'green' && s.lightTimer === 0 && front >= level.light - 30) {
      s.light = 'red'; s.lightTimer = 7;
    } else if (s.light === 'red') {
      s.lightTimer = Math.max(0, s.lightTimer - dt);
      // -1 marks the cycle as used, so the light does not turn red a second time.
      if (s.lightTimer === 0) { s.light = 'green'; s.lightTimer = -1; }
    }
    if (front > level.light + 0.4) {
      s.lightDone = true;
      if (s.light === 'red') fault(20, 'Fault: you drove through a red light');
      else pass('Light cleared');
    }
  }

  if (car.touching && !s.touching) fault(15, 'Fault: collision');
  s.touching = car.touching;

  if (car.hole >= 0 && car.hole !== s.hole && speed > kmh(20)) fault(5, 'Fault: too fast into a pothole');
  s.hole = car.hole;
  if (car.bump >= 0 && car.bump !== s.bump && speed > kmh(20)) fault(10, 'Fault: slow down for speed bumps');
  s.bump = car.bump;
  const mudFast = car.mud && speed > kmh(30);
  if (mudFast && !s.mudFast) fault(10, 'Fault: too fast on mud');
  // Re-arms only once the driver has slowed down or left the mud.
  s.mudFast = mudFast || (s.mudFast && car.mud && speed > kmh(25));

  const limit = level.limit ?? 50;
  s.speeding = speed > kmh(limit + 4) ? s.speeding + dt : 0;
  if (prev.speeding < 1.5 && s.speeding >= 1.5) fault(10, `Fault: speed limit is ${limit} km/h`);

  s.tail = car.gap < 3.5 && speed > kmh(12) ? s.tail + dt : 0;
  if (prev.tail < 1 && s.tail >= 1) fault(10, 'Fault: too close to the vehicle ahead');

  // Going round a pothole on the other side is allowed for a few seconds.
  const patience = level.potholes ? 4 : 1.5;
  s.wrongSide = car.u > 0.4 ? s.wrongSide + dt : 0;
  if (prev.wrongSide < patience && s.wrongSide >= patience) fault(10, 'Fault: keep to the right-hand lane');

  const b = level.bay;
  const inBayArea = b && car.s > b.minS - 6 && car.s < b.maxS + 6 && car.u < 0;
  const off = Math.abs(car.u) > ROAD_HALF + (inBayArea ? 3 : 0.3);
  if (off && !s.offRoad) fault(10, 'Fault: you left the road');
  s.offRoad = off;

  if (b) {
    if (s.parking === 'pending' && car.s >= b.minS - 18) s.parking = 'active';
    if (s.parking === 'active') {
      s.parkTime = Math.max(0, s.parkTime - dt);
      const inside = corners(car.u, car.s, car.yaw)
        .every(([u, at]) => u >= b.minU && u <= b.maxU && at >= b.minS && at <= b.maxS);
      if (inside && s.gear === 'P' && still && Math.abs(Math.sin(car.yaw)) < 0.18 && Math.cos(car.yaw) > 0) {
        s.parking = 'passed'; pass('Parking passed'); finish();
      } else if (s.parkTime === 0 || car.s > level.finish) {
        s.parking = 'failed';
        fault(20, s.parkTime === 0 ? 'Parking failed: time ran out' : 'Parking failed: you drove past the bay');
        finish();
      }
    }
  } else if (front >= level.finish) {
    pass('Finish line reached'); finish();
  }
  return { state: s, events };
}

/** The line shown at the top, so the driver always knows what to do next. */
export function instruction(s, car) {
  const level = s.level;
  if (s.finished) return { title: 'Level complete', hint: `Score ${s.score} with ${s.faults} fault(s)` };
  if (s.parking === 'active') {
    return { title: `Park in the bay: ${Math.ceil(s.parkTime)}s`, hint: 'Reverse in, stop, then select P' };
  }
  const go = s.gear === 'P' ? 'Shift to D, then hold GAS' : null;
  const at = car?.s ?? 0;
  if (s.stop === 'pending') return { title: 'Stop sign ahead', hint: go ?? 'Brake and stop fully at the line' };
  if (!s.lightDone && at > level.light - 60) {
    return s.light === 'red'
      ? { title: 'Red light', hint: 'Wait behind the line for green' }
      : { title: 'Traffic light ahead', hint: go ?? 'Be ready to stop' };
  }
  if (level.traffic) return { title: 'Heavy traffic', hint: go ?? 'Keep your distance' };
  if (car?.mud) return { title: 'Mud', hint: go ?? 'Under 30 km/h, gentle steering' };
  if (level.potholes || level.bumps) return { title: 'Bad road', hint: go ?? 'Under 20 km/h over holes and bumps' };
  return { title: level.name, hint: go ?? `Speed limit ${level.limit ?? 50} km/h` };
}
