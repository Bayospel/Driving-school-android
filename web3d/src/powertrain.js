// Engine, 4-speed automatic gearbox and pedals. No 3D code, so it can be tested on its own.
import { CAR } from './rules.js';

const RATIOS = [3.6, 2.1, 1.4, 1.0];
const REVERSE = 3.4;
const FINAL = 3.9;
const WHEEL = 0.34;                       // metres
export const IDLE = 800;

/** Engine torque in newton-metres: modest at idle, strongest around 4000 rpm. */
export const torque = (rpm) => Math.max(60, 150 - ((rpm - 4000) / 3200) ** 2 * 85);

const approach = (value, target, up, down, dt) =>
  target > value ? Math.min(target, value + up * dt) : Math.max(target, value - down * dt);

export function createPowertrain() {
  let throttle = 0, brake = 0, ratio = 0, shifting = 0, rpm = IDLE;

  return {
    /** gear is P, D or R; speed in m/s, positive forwards. Returns the force at the driven wheels. */
    update(gear, pedals, speed, dt) {
      // A foot takes a moment to press a pedal; a touch button should not slam it.
      throttle = approach(throttle, pedals.gas && !pedals.brake ? 1 : 0, 1.8, 6, dt);
      brake = approach(brake, pedals.brake ? 1 : 0, 2.8, 9, dt);
      if (gear === 'P') {
        ratio = 0; shifting = 0;
        rpm += ((pedals.gas ? 4200 : IDLE) - rpm) * Math.min(1, dt * 4);
        return { force: 0, brake: 1, locked: true, rpm, ratio: 0, throttle };
      }
      const forward = gear === 'D';
      const along = forward ? speed : -speed;
      if (!forward) ratio = 0;
      const gearing = (forward ? RATIOS[ratio] : REVERSE) * FINAL;
      const wheelRpm = (Math.max(0, along) / (2 * Math.PI * WHEEL)) * 60 * gearing;
      // The torque converter lets the engine rev above wheel speed when pulling away.
      const target = Math.max(wheelRpm, IDLE + throttle * 1500);
      rpm += (target - rpm) * Math.min(1, dt * 7);

      shifting = Math.max(0, shifting - dt);
      if (forward && shifting === 0) {
        if (ratio < 3 && wheelRpm > 1900 + throttle * 1200) { ratio++; shifting = 0.45; }
        else if (ratio > 0 && wheelRpm < 1050 + throttle * 600) { ratio--; shifting = 0.45; }
      }

      let force = (torque(rpm) * gearing * throttle * 0.9) / WHEEL;
      if (shifting > 0.2) force *= 0.35;
      // Automatic cars creep when the brake is released.
      if (!pedals.brake) force += Math.min(1500, Math.max(0, (1.8 - along) * 1200)) * (1 - throttle);
      // Governor: the training car will not go past its top speed.
      const limit = forward ? CAR.maxForward : CAR.maxReverse;
      force *= Math.min(1, Math.max(0, (limit - along) / 1.5));
      return { force: forward ? force : -force, brake, locked: false, rpm, ratio: forward ? ratio + 1 : 0, throttle };
    },
  };
}

/** Air drag and rolling resistance in newtons. */
export const resistance = (speed) => 0.45 * speed * speed + (Math.abs(speed) > 0.3 ? 170 : 0);
