// The seven levels, and the shape of each road. Positions use road coordinates:
// s = distance along the road, u = sideways from the centre line (the right-hand lane is u < 0).
export const LANE = -1.75;
export const ROAD_HALF = 3.6;

const smooth = (a, b, v) => { const t = Math.min(1, Math.max(0, (v - a) / (b - a))); return t * t * (3 - 2 * t); };

let seed = 11;
const rand = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
/** Potholes in the right-hand lane. Sides alternate, so there is always a way round. */
function potholes(from, to, every) {
  const out = [];
  for (let s = from, i = 0; s < to; s += every, i++) {
    out.push({ s: s + rand() * 2, u: i % 2 ? -0.9 : -2.6, r: 0.7 + rand() * 0.35, d: 0.09 });
    out.push({ s: s + 3 + rand() * 3, u: 0.6 + rand() * 2.4, r: 0.6 + rand() * 0.6, d: 0.09 });
  }
  return out;
}
const bay = (from) => ({ minU: -6.3, maxU: -3.0, minS: from, maxS: from + 10, timer: 75 });

export const LEVELS = [
  { id: 1, name: 'Beginner', about: 'Start, steer and stop fully at the STOP sign',
    finish: 110, stop: 60 },
  { id: 2, name: 'Learner', about: 'STOP sign, traffic light and reverse parking',
    finish: 222, stop: 60, light: 130, bay: bay(188) },
  { id: 3, name: 'Turning roads', about: 'Stay in your lane through left and right bends',
    finish: 280, limit: 40, stop: 40, light: 250,
    bends: [[60, 100, 14], [115, 155, -22], [170, 205, 16]] },
  { id: 4, name: 'Sloping roads', about: 'Climb, descend and start again on a hill',
    finish: 270, limit: 40, stop: 72, light: 220,
    hills: [{ up: [40, 80], down: [100, 140], h: 3.2 }, { up: [160, 190], down: [230, 260], h: 2.4 }] },
  { id: 5, name: 'Nigerian bad roads', about: 'Potholes and speed bumps: go slowly and pick your line',
    finish: 250, limit: 40, bad: true, market: true,
    potholes: potholes(35, 205, 17), bumps: [28, 112, 220] },
  { id: 6, name: 'Muddy road', about: 'Mud is slippery. Gentle pedals, low speed',
    finish: 250, limit: 40, bad: true,
    bends: [[90, 140, 9], [165, 215, -12]], hills: [{ up: [70, 100], down: [120, 150], h: 1.6 }],
    mud: [[35, 75], [100, 165], [185, 225]], potholes: potholes(80, 100, 10) },
  { id: 7, name: 'Advanced: city traffic', about: 'Heavy traffic, bends, potholes, lights and parking',
    finish: 300, limit: 50, light: 110, bay: bay(262), traffic: true, market: true,
    bends: [[130, 170, 10], [190, 225, -10]], potholes: potholes(150, 180, 14), bumps: [70] },
];

export function makeRoad(level) {
  const center = (s) => (level.bends ?? []).reduce((x, [a, b, d]) => x + d * smooth(a, b, s), 0);
  const height = (s) => (level.hills ?? []).reduce((y, h) => y + h.h * (smooth(...h.up, s) - smooth(...h.down, s)), 0);
  const holes = level.potholes ?? [];
  const bumps = level.bumps ?? [];
  const potholeAt = (s, u) => holes.findIndex((p) => Math.hypot(s - p.s, u - p.u) < p.r);
  const bumpAt = (s) => bumps.findIndex((b) => Math.abs(s - b) < 0.6);
  const surface = (s, u) => {
    let y = height(s);
    const i = potholeAt(s, u);
    if (i >= 0) y -= holes[i].d * (1 - (Math.hypot(s - holes[i].s, u - holes[i].u) / holes[i].r) ** 2);
    const b = bumpAt(s);
    if (b >= 0 && Math.abs(u) < ROAD_HALF) y += 0.09 * Math.cos(((s - bumps[b]) / 0.6) * (Math.PI / 2));
    return y;
  };
  return {
    center, height, surface, potholeAt, bumpAt,
    mudAt: (s, u) => Math.abs(u) < 4.5 && (level.mud ?? []).some(([a, b]) => s >= a && s <= b),
    /** Direction of the road, as a yaw angle. */
    heading: (s) => Math.atan((center(s + 0.5) - center(s - 0.5)) / 1),
    start: -20, end: level.finish + 60,
  };
}

/** The mesh shared by physics (to drive on) and graphics (to look at). */
export function surfaceGrid(road) {
  const us = [-60, -30, -14, -8];
  for (let u = -7.2; u <= 7.21; u += 0.4) us.push(Math.round(u * 10) / 10);
  us.push(8, 14, 30, 60);
  const rows = Math.ceil((road.end - road.start) / 0.5) + 1;
  const positions = new Float32Array(rows * us.length * 3);
  const coords = new Float32Array(rows * us.length * 2);
  const indices = new Uint32Array((rows - 1) * (us.length - 1) * 6);
  let p = 0, c = 0, n = 0;
  for (let r = 0; r < rows; r++) {
    const s = road.start + r * 0.5;
    for (const u of us) {
      positions[p++] = road.center(s) + u; positions[p++] = road.surface(s, u); positions[p++] = s;
      coords[c++] = u; coords[c++] = s;
    }
  }
  const w = us.length;
  for (let r = 0; r < rows - 1; r++) {
    for (let i = 0; i < w - 1; i++) {
      const a = r * w + i, b = a + w;
      indices.set([a, b, a + 1, a + 1, b, b + 1], n); n += 6;
    }
  }
  return { positions, coords, indices };
}
