// Rapier rigid body with four ray-cast wheels (suspension spring, damper and tyre friction).
import RAPIER from '@dimforge/rapier3d-compat';
import { LANE, surfaceGrid } from './levels.js';
import { CAR, drivetrain } from './rules.js';

export const STEP = 1 / 60;
const MAX_STEER = 0.58;
const ENGINE = 2600;            // newtons per driven wheel
const BRAKE = 55;               // braking impulse per wheel per step
export const WHEELS = [         // front-left, front-right, rear-left, rear-right
  [0.82, -0.15, 1.38], [-0.82, -0.15, 1.38], [0.82, -0.15, -1.36], [-0.82, -0.15, -1.36],
];
export const WHEEL_RADIUS = 0.34;

export async function initPhysics() { await RAPIER.init(); }

/** Other vehicles on this level. Parked cars do not move; "lead" cars queue ahead of you. */
export function trafficPlan(level) {
  const cars = [];
  if (level.bay) {
    cars.push({ type: 'parked', u: -4.6, s: level.bay.minS - 4, kind: 'car', color: '#4c5157' });
    cars.push({ type: 'parked', u: -4.6, s: level.bay.maxS + 4.3, kind: 'car', color: '#33558f' });
  }
  cars.push({ type: 'oncoming', u: 1.75, s: level.finish - 10, v: 7, kind: 'car', color: '#d7dce2' });
  if (level.traffic) {
    cars.push({ type: 'lead', u: LANE, s: 26, v: 4.2, kind: 'danfo', color: '#f2b90f', phase: 0 });
    cars.push({ type: 'lead', u: LANE, s: 44, v: 5.5, kind: 'car', color: '#2f6d4f', phase: 4 });
    cars.push({ type: 'lead', u: LANE, s: 66, v: 6, kind: 'car', color: '#7d2f86', phase: 9 });
    const oncoming = [['danfo', '#f2b90f'], ['car', '#20242b'], ['car', '#b9bec5'], ['danfo', '#f2b90f'], ['car', '#8c2f2f']];
    oncoming.forEach(([kind, color], i) =>
      cars.push({ type: 'oncoming', u: 1.75, s: 40 + i * 52, v: 6, kind, color }));
  }
  return cars;
}

export function createSim(level, road) {
  const world = new RAPIER.World({ x: 0, y: -9.81, z: 0 });
  world.timestep = STEP;
  const grid = surfaceGrid(road);
  world.createCollider(RAPIER.ColliderDesc.trimesh(grid.positions, grid.indices).setFriction(1));

  const startS = 6;
  const body = world.createRigidBody(
    RAPIER.RigidBodyDesc.dynamic()
      .setTranslation(road.center(startS) + LANE, road.height(startS) + 0.9, startS)
      .setCanSleep(false),
  );
  // Mass properties are set explicitly so the centre of gravity sits low.
  const chassis = world.createCollider(
    RAPIER.ColliderDesc.cuboid(CAR.width / 2, 0.34, CAR.length / 2)
      .setTranslation(0, 0.22, 0)
      .setMassProperties(1300, { x: 0, y: -0.3, z: 0 }, { x: 2100, y: 2400, z: 650 }, { x: 0, y: 0, z: 0, w: 1 }),
    body,
  );

  const vehicle = world.createVehicleController(body);
  vehicle.indexUpAxis = 1;
  vehicle.setIndexForwardAxis = 2;
  WHEELS.forEach(([x, y, z], i) => {
    vehicle.addWheel({ x, y, z }, { x: 0, y: -1, z: 0 }, { x: -1, y: 0, z: 0 }, 0.32, WHEEL_RADIUS);
    vehicle.setWheelSuspensionStiffness(i, 28);
    vehicle.setWheelSuspensionCompression(i, 3.2);
    vehicle.setWheelSuspensionRelaxation(i, 4.0);
    vehicle.setWheelMaxSuspensionTravel(i, 0.22);
    vehicle.setWheelMaxSuspensionForce(i, 20000);
  });

  const traffic = trafficPlan(level).map((plan) => {
    const desc = plan.type === 'parked' ? RAPIER.RigidBodyDesc.fixed() : RAPIER.RigidBodyDesc.kinematicPositionBased();
    const b = world.createRigidBody(desc);
    const half = plan.kind === 'danfo' ? [0.95, 0.95, 2.3] : [0.9, 0.6, 2.2];
    const collider = world.createCollider(RAPIER.ColliderDesc.cuboid(...half), b);
    const t = { ...plan, body: b, collider };
    place(t, true);
    return t;
  });

  function pose(t) {
    const yaw = road.heading(t.s) + (t.type === 'oncoming' ? Math.PI : 0);
    return { x: road.center(t.s) + t.u, y: road.height(t.s) + 0.75, z: t.s, yaw };
  }
  function place(t, now) {
    const p = pose(t);
    const q = { x: 0, y: Math.sin(p.yaw / 2), z: 0, w: Math.cos(p.yaw / 2) };
    if (now) { t.body.setTranslation(p, false); t.body.setRotation(q, false); }
    else { t.body.setNextKinematicTranslation(p); t.body.setNextKinematicRotation(q); }
  }

  let time = 0;
  let steer = 0;

  function touching() {
    return traffic.some((t) => {
      let hit = false;
      world.contactPair(chassis, t.collider, (m) => {
        for (let i = 0; i < m.numContacts(); i++) if (m.contactDist(i) < 0.02) hit = true;
      });
      return hit;
    });
  }

  /** Position, speed and road conditions, both in the world and relative to the road. */
  function read() {
    const p = body.translation();
    const q = body.rotation();
    const v = body.linvel();
    const fx = 2 * (q.x * q.z + q.w * q.y);
    const fy = 2 * (q.y * q.z - q.w * q.x);
    const fz = 1 - 2 * (q.x * q.x + q.y * q.y);
    const worldYaw = Math.atan2(fx, fz);
    const roadYaw = road.heading(p.z);
    const u = p.x - road.center(p.z);
    const sin = Math.sin(worldYaw), cos = Math.cos(worldYaw);
    let hole = -1, bump = -1, mud = false;
    const wheels = WHEELS.map(([wx, , wz], i) => {
      const s = p.z - wx * sin + wz * cos;
      const side = p.x + wx * cos + wz * sin - road.center(s);
      const h = road.potholeAt(s, side);
      if (h >= 0) hole = h;
      const b = road.bumpAt(s);
      if (b >= 0) bump = b;
      const inMud = road.mudAt(s, side);
      mud = mud || inMud;
      return { spin: vehicle.wheelRotation(i) ?? 0, length: vehicle.wheelSuspensionLength(i) ?? 0.32, mud: inMud };
    });
    const gap = traffic.reduce((best, t) => {
      const ahead = t.s - p.z - CAR.length;
      return t.type === 'lead' && Math.abs(t.u - u) < 1.6 && ahead > -1 ? Math.min(best, ahead) : best;
    }, Infinity);
    return {
      x: p.x, y: p.y, z: p.z, q, s: p.z, u, yaw: worldYaw - roadYaw,
      speed: v.x * fx + v.y * fy + v.z * fz,
      steer, time, wheels, hole, bump, mud, gap, touching: touching(),
      traffic: traffic.map(pose),
    };
  }

  function moveTraffic(state) {
    const span = road.end - road.start;
    for (const t of traffic) {
      if (t.type === 'oncoming') {
        t.s -= t.v * STEP;
        if (t.s < road.start) t.s += span;
      } else if (t.type === 'lead') {
        // Stop-and-go, waiting at a red light and behind the car in front.
        const stopped = (time + t.phase) % 16 > 11;
        const red = state.light === 'red' && t.s + 2.4 < state.level.light && t.s + 3 > state.level.light;
        const queued = traffic.some((o) => o !== t && o.type === 'lead' && o.s > t.s && o.s - t.s < 8);
        if (!stopped && !red && !queued && t.s < road.end - 4) t.s += t.v * STEP;
      } else continue;
      place(t, false);
    }
  }

  /** input = { steer: -1..1 (positive is right), gas, brake } */
  function advance(state, input) {
    const before = read();
    const cmd = drivetrain(state, input, before.speed);
    // Less steering lock at speed keeps the car controllable with a thumb.
    const lock = MAX_STEER / (1 + Math.abs(before.speed) / 14);
    steer += (-input.steer * lock - steer) * Math.min(1, STEP * 8);
    for (let i = 0; i < 4; i++) {
      const mud = before.wheels[i].mud;
      vehicle.setWheelFrictionSlip(i, mud ? 0.55 : 2.4);
      vehicle.setWheelSideFrictionStiffness(i, mud ? 0.35 : 1);
      vehicle.setWheelSteering(i, i < 2 ? steer : 0);
      vehicle.setWheelEngineForce(i, i < 2 ? cmd.force * ENGINE * (mud ? 0.75 : 1) : 0);
      vehicle.setWheelBrake(i, cmd.brake * BRAKE * (mud ? 0.45 : 1));
    }
    body.setLinearDamping(before.mud ? 0.18 : 0);
    time += STEP;
    moveTraffic(state);
    vehicle.updateVehicle(STEP, undefined, undefined, (c) => c.handle !== chassis.handle);
    world.step();

    // Park pawl and a held brake: a standing car stays exactly where it is, even on a slope.
    const v = body.linvel();
    const slow = Math.hypot(v.x, v.z) < (cmd.locked ? 0.6 : 0.12);
    if (slow && (cmd.locked || (input.brake && !input.gas))) {
      body.setLinvel({ x: 0, y: Math.min(v.y, 0), z: 0 }, true);
      body.setAngvel({ x: 0, y: 0, z: 0 }, true);
    }
    return read();
  }

  return {
    advance, read,
    plan: traffic,
    free: () => { world.removeVehicleController(vehicle); world.free(); },
  };
}
