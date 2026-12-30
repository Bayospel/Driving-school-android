// The suburban course. Static pieces are merged into one mesh per material to stay fast on phones.
import * as THREE from 'three';
import { mergeGeometries } from 'three/examples/jsm/utils/BufferGeometryUtils.js';
import { LANE, ROAD_HALF, surfaceGrid } from './levels.js';

let seed = 7;
const rand = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);

export function canvasTexture(w, h, draw, repeat) {
  const c = document.createElement('canvas');
  c.width = w; c.height = h;
  draw(c.getContext('2d'), w, h);
  const t = new THREE.CanvasTexture(c);
  t.colorSpace = THREE.SRGBColorSpace;
  t.anisotropy = 8;
  if (repeat) { t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(...repeat); }
  return t;
}

const speckle = (base, dots, n) => (g, w, h) => {
  g.fillStyle = base; g.fillRect(0, 0, w, h);
  for (let i = 0; i < n; i++) {
    g.fillStyle = dots[(rand() * dots.length) | 0];
    g.fillRect(rand() * w, rand() * h, 1 + rand() * 2, 1 + rand() * 2);
  }
};

/** A lumpy, soft-edged clump of leaves. */
function foliage(radius) {
  const g = new THREE.SphereGeometry(radius, 12, 9);
  const p = g.attributes.position;
  for (let i = 0; i < p.count; i++) {
    const x = p.getX(i), y = p.getY(i), z = p.getZ(i);
    const lump = 1 + 0.16 * Math.sin(x * 11) * Math.sin(y * 13 + 1) * Math.sin(z * 9 + 2) + 0.09 * Math.sin((x + y + z) * 17);
    p.setXYZ(i, x * lump, y * lump * 0.9, z * lump);
  }
  g.computeVertexNormals();
  return g;
}

export function buildWorld(level, road) {
  seed = 7;
  const root = new THREE.Group();
  const bins = new Map();                       // colour -> geometries
  const add = (geo, color, x, y, z, ry = 0) => {
    const g = geo.index ? geo.toNonIndexed() : geo;
    g.deleteAttribute('uv');
    g.applyMatrix4(new THREE.Matrix4().compose(
      new THREE.Vector3(x, y, z),
      new THREE.Quaternion().setFromEuler(new THREE.Euler(0, ry, 0)),
      new THREE.Vector3(1, 1, 1),
    ));
    if (!bins.has(color)) bins.set(color, []);
    bins.get(color).push(g);
  };
  const box = (w, h, d, color, x, y, z, ry) => add(new THREE.BoxGeometry(w, h, d), color, x, y, z, ry);
  /** World position of a point beside the road. */
  const spot = (u, s, lift = 0) => [road.center(s) + u, road.height(s) + lift, s];

  // ---- Ground and road: the same mesh the car drives on, coloured by what is there.
  const grid = surfaceGrid(road);
  const count = grid.coords.length / 2;
  const colors = new Float32Array(count * 3);
  const uvs = new Float32Array(count * 2);
  const c = new THREE.Color();
  const bay = level.bay;
  for (let i = 0; i < count; i++) {
    const u = grid.coords[i * 2], s = grid.coords[i * 2 + 1];
    const au = Math.abs(u);
    const onRoad = au <= ROAD_HALF + 0.05 || (bay && u < 0 && u > -6.6 && s > bay.minS - 8 && s < bay.maxS + 8);
    if (onRoad) c.set(level.bad ? '#77726b' : '#63666b');
    else if (au < 6.2) c.set(level.bad ? '#a5603a' : '#b3b0a8');          // laterite shoulder or pavement
    else c.set(level.bad ? '#8a8a45' : '#6d8a47');
    const hole = road.potholeAt(s, u);
    if (hole >= 0) {
      const p = level.potholes[hole];
      const depth = 1 - Math.hypot(s - p.s, u - p.u) / p.r;
      c.set(depth > 0.55 ? '#6b5a3c' : depth > 0.2 ? '#22140c' : '#b06a3f');
    }
    if (road.bumpAt(s) >= 0 && au < ROAD_HALF) c.set(Math.floor((u + 10) / 0.8) % 2 ? '#e8b92f' : '#2b2b2b');
    if (road.mudAt(s, u)) c.set(rand() > 0.82 ? '#8d6a48' : rand() > 0.5 ? '#5c3d24' : '#4a301c');
    else c.offsetHSL(0, 0, (rand() - 0.5) * 0.05);
    colors.set([c.r, c.g, c.b], i * 3);
    uvs.set([u / 4, s / 4], i * 2);
  }
  const ground = new THREE.BufferGeometry();
  ground.setAttribute('position', new THREE.BufferAttribute(grid.positions, 3));
  ground.setAttribute('color', new THREE.BufferAttribute(colors, 3));
  ground.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));
  ground.setIndex(new THREE.BufferAttribute(grid.indices, 1));
  ground.computeVertexNormals();
  const grain = canvasTexture(256, 256, speckle('#e6e6e6', ['#bdbdbd', '#ffffff', '#cfcfcf', '#9f9f9f'], 4200), [1, 1]);
  const groundMesh = new THREE.Mesh(ground, new THREE.MeshStandardMaterial({ map: grain, bumpMap: grain, bumpScale: 0.9, vertexColors: true, roughness: 0.93 }));
  groundMesh.receiveShadow = true;
  root.add(groundMesh);

  // ---- Painted markings follow the bends and slopes.
  const paint = (color, opacity) => new THREE.MeshBasicMaterial({
    color, transparent: true, opacity, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -2,
  });
  const ribbon = (s0, s1, u0, u1, material) => {
    const n = Math.max(1, Math.ceil((s1 - s0) / 0.5));
    const pos = [], idx = [];
    for (let i = 0; i <= n; i++) {
      const s = s0 + ((s1 - s0) * i) / n;
      for (const u of [u0, u1]) pos.push(road.center(s) + u, road.surface(s, u) + 0.015, s);
      if (i < n) { const a = i * 2; idx.push(a, a + 2, a + 1, a + 1, a + 2, a + 3); }
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
    g.setIndex(idx);
    root.add(new THREE.Mesh(g, material));
  };
  const muddy = (s) => road.mudAt(s, 0);
  const yellow = [0.95, 0.75, 0.5].map((o) => paint('#e9b83a', level.bad ? o * 0.6 : o));
  const white = paint('#eeeee8', level.bad ? 0.45 : 0.85);
  for (let s = road.start; s < road.end - 6; s += 6) {
    if (!muddy(s) && !muddy(s + 3)) ribbon(s, s + 3, -0.09, 0.09, yellow[(rand() * 3) | 0]);
    for (const u of [-ROAD_HALF + 0.25, ROAD_HALF - 0.35]) {
      const inBay = bay && u < 0 && s + 6 > bay.minS - 6 && s < bay.maxS + 6;
      if (!inBay && !muddy(s) && !muddy(s + 6)) ribbon(s, s + 6, u, u + 0.12, white);
    }
  }
  const crossing = (at) => { for (let u = -3; u <= 3; u += 0.9) ribbon(at, at + 2.2, u - 0.22, u + 0.22, white); };
  const word = (text, s) => {
    const tex = canvasTexture(256, 256, (g) => {
      g.fillStyle = '#eeeeea'; g.font = 'bold 96px sans-serif'; g.textAlign = 'center';
      g.scale(1, 2.4); g.fillText(text, 128, 84);
    });
    const m = new THREE.Mesh(new THREE.PlaneGeometry(2.8, 4),
      new THREE.MeshBasicMaterial({ map: tex, transparent: true, opacity: 0.85, depthWrite: false }));
    m.rotation.set(-Math.PI / 2, 0, Math.PI);
    m.position.set(...spot(LANE, s, 0.03));
    root.add(m);
  };
  if (level.stop) { ribbon(level.stop, level.stop + 0.5, -3.4, -0.1, white); crossing(level.stop + 3); word('STOP', level.stop - 5); }
  if (level.light) { ribbon(level.light, level.light + 0.4, -3.4, -0.1, white); crossing(level.light + 4); }
  if (bay) {
    for (const s of [bay.minS, bay.maxS]) ribbon(s, s + 0.14, -6.3, -3.4, white);
    ribbon(bay.minS, bay.maxS, -6.35, -6.21, paint('#e9b83a', 0.9));
    word('P', bay.minS - 8);
  }
  if (!level.bay) {                              // chequered finish line
    const black = paint('#111111', 0.9), bright = paint('#ffffff', 0.95);
    for (let row = 0; row < 2; row++) {
      for (let k = 0; k < 8; k++) {
        const u = -3.6 + k * 0.45;
        ribbon(level.finish + row * 0.5, level.finish + row * 0.5 + 0.5, u, u + 0.45, (row + k) % 2 ? black : bright);
      }
    }
  }

  // ---- Kerbs (good roads only), laid in short pieces so they follow the road.
  if (!level.bad) {
    for (let s = road.start; s < road.end; s += 2) {
      const yaw = road.heading(s + 1);
      for (const side of [-1, 1]) {
        if (level.stop && Math.abs(s - level.stop - 7) < 4) continue;
        const inBay = side < 0 && bay && s > bay.minS - 9 && s < bay.maxS + 7;
        box(0.22, 0.16, 2.06, (s / 2) % 2 ? '#c9c7c0' : '#b3b0a8', ...spot(side * (inBay ? 6.75 : 3.8), s + 1, 0.06), yaw);
      }
    }
  }

  const house = (u, s, face) => {
    const wall = ['#e4ded0', '#c9d3d6', '#d8c2a4', '#efe9df', '#b98d75', '#e8c872'][(rand() * 6) | 0];
    const roof = level.bad ? ['#8d5a44', '#9aa3a8', '#4f6b52'][(rand() * 3) | 0] : ['#5b4a44', '#3f4a55', '#7a4b3a'][(rand() * 3) | 0];
    const w = 6 + rand() * 2.5, h = 3 + rand() * 2.4, d = 7 + rand() * 3;
    const [x, y, z] = spot(u, s);
    box(w, h + 1, d, wall, x, y + h / 2 - 0.5, z);
    const tri = new THREE.Shape([new THREE.Vector2(-w / 2 - 0.4, 0), new THREE.Vector2(w / 2 + 0.4, 0), new THREE.Vector2(0, 2.2)]);
    add(new THREE.ExtrudeGeometry(tri, { depth: d + 0.6, bevelEnabled: false }), roof, x, y + h, z - (d + 0.6) / 2);
    const fx = x + face * (w / 2 + 0.03);
    for (let wz = -d / 2 + 1.4; wz < d / 2 - 1; wz += 2.4) {
      for (let wy = 1.6; wy < h - 0.4; wy += 1.8) {
        box(0.06, 1.15, 1.2, '#f4f2ec', fx, y + wy, z + wz);
        box(0.08, 0.95, 1.0, '#3c5266', fx, y + wy, z + wz);
      }
    }
    box(0.1, 2.1, 1.0, '#6b4632', fx + face * 0.02, y + 1.05, z + d / 2 - 0.9);
  };

  const tree = (u, s) => {
    const h = 2 + rand() * 1.2;
    const [x, y, z] = spot(u, s);
    add(new THREE.CylinderGeometry(0.13, 0.2, h, 7), '#6a4a33', x, y + h / 2, z);
    const green = ['#3f6b34', '#4d7c3b', '#5d8a41'][(rand() * 3) | 0];
    for (let i = 0; i < 5; i++) {
      add(foliage(0.75 + rand() * 0.55), green,
        x + (rand() - 0.5) * 1.5, y + h + 0.4 + rand() * 1.3, z + (rand() - 0.5) * 1.5);
    }
  };

  /** Roadside stall with an umbrella, as seen on Nigerian streets. */
  const stall = (u, s) => {
    const [x, y, z] = spot(u, s);
    const shade = ['#d92f2f', '#f2c315', '#1f7a4d', '#1d5fb0'][(rand() * 4) | 0];
    add(new THREE.CylinderGeometry(0.04, 0.04, 2.2, 6), '#888888', x, y + 1.1, z);
    add(new THREE.ConeGeometry(1.25, 0.55, 10), shade, x, y + 2.35, z);
    box(1.2, 0.75, 0.7, '#8a6036', x, y + 0.38, z + 0.5);
    for (let i = 0; i < 5; i++) add(new THREE.IcosahedronGeometry(0.11, 0), i % 2 ? '#e8791a' : '#c8d13a', x - 0.45 + i * 0.22, y + 0.86, z + 0.5);
    add(new THREE.CapsuleGeometry(0.2, 0.7, 3, 8), '#2f5d8a', x + 0.8, y + 0.62, z);
    add(new THREE.SphereGeometry(0.16, 10, 8), '#5a3b28', x + 0.8, y + 1.33, z);
  };

  const junction = level.stop ? level.stop + 7 : -999;
  for (let s = -10; s < road.end - 6; s += 14) {
    for (const side of [-1, 1]) {
      if (Math.abs(s - junction) < 8) continue;
      const nearBay = side < 0 && bay && Math.abs(s - bay.minS - 5) < 18;
      house(side * (15 + rand() * 4), s + rand() * 3, -side);
      tree(side * (nearBay ? 8.6 : 7), s + 7 + rand() * 2);
      if (level.market && rand() > 0.35) stall(side * (nearBay ? 8.6 : 6), s + rand() * 4);
      else add(new THREE.IcosahedronGeometry(0.6, 1), '#4a7238', ...spot(side * 8.5, s + rand() * 8, 0.35));
    }
    for (let i = 0; i < 3; i++) tree((rand() > 0.5 ? 1 : -1) * (26 + rand() * 30), s + rand() * 14);
  }
  // Warning boards before bends, hills and mud.
  const distant = road.end + 50;
  for (let i = 0; i < 16; i++) {
    add(new THREE.IcosahedronGeometry(30 + rand() * 25, 1), '#6f8a72', road.center(road.end) - 220 + i * 29, -16, distant + rand() * 40);
  }
  for (let s = 10; s < road.end; s += 45) {
    add(new THREE.CylinderGeometry(0.08, 0.11, 6, 6), '#777d84', ...spot(5.4, s, 3));
    box(1.6, 0.08, 0.08, '#777d84', ...spot(4.6, s, 5.95));
    box(0.5, 0.14, 0.25, '#d9dde0', ...spot(3.8, s, 5.88));
  }

  for (const [color, geos] of bins) {
    const mesh = new THREE.Mesh(mergeGeometries(geos), new THREE.MeshStandardMaterial({ color, roughness: 0.85 }));
    mesh.castShadow = mesh.receiveShadow = true;
    root.add(mesh);
  }

  // ---- Signs, on the right-hand side and facing the driver.
  const sign = (s, tex, geo, u = -4.6) => {
    const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.05, 0.05, 2.4, 8), new THREE.MeshStandardMaterial({ color: '#8d9298' }));
    pole.position.set(...spot(u, s, 1.2));
    const face = new THREE.Mesh(geo, new THREE.MeshBasicMaterial({ map: tex, transparent: true }));
    face.position.set(...spot(u, s - 0.07, 2.6));
    face.rotation.y = Math.PI;
    root.add(pole, face);
  };
  const triangle = (draw) => canvasTexture(256, 256, (g) => {
    g.fillStyle = '#fff'; g.strokeStyle = '#c4161c'; g.lineWidth = 22; g.lineJoin = 'round';
    g.beginPath(); g.moveTo(128, 18); g.lineTo(242, 228); g.lineTo(14, 228); g.closePath(); g.fill(); g.stroke();
    g.fillStyle = '#111'; g.textAlign = 'center'; g.font = 'bold 56px sans-serif';
    draw(g);
  });
  const warn = (s, label) => sign(s, triangle((g) => g.fillText(label, 128, 190)), new THREE.PlaneGeometry(1.2, 1.2));
  if (level.bends) warn(level.bends[0][0] - 16, 'BEND');
  if (level.hills) warn(level.hills[0].up[0] - 14, 'HILL');
  if (level.mud) warn(level.mud[0][0] - 12, 'MUD');
  if (level.potholes) warn(level.potholes[0].s - 14, 'BAD');
  if (level.bumps) for (const b of level.bumps) warn(b - 10, 'BUMP');
  if (level.stop) {
    sign(level.stop, canvasTexture(256, 256, (g) => {
      const oct = (r) => { g.beginPath(); for (let i = 0; i < 8; i++) { const a = (i + 0.5) * Math.PI / 4; g.lineTo(128 + r * Math.cos(a), 128 + r * Math.sin(a)); } g.fill(); };
      g.fillStyle = '#fff'; oct(126); g.fillStyle = '#c4161c'; oct(112);
      g.fillStyle = '#fff'; g.font = 'bold 72px sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText('STOP', 128, 132);
    }), new THREE.PlaneGeometry(1.3, 1.3), -4.4);
  }
  if (bay) {
    sign(bay.minS - 10, canvasTexture(256, 256, (g) => {
      g.fillStyle = '#1456b8'; g.fillRect(0, 0, 256, 256);
      g.fillStyle = '#fff'; g.font = 'bold 190px sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText('P', 128, 138);
    }), new THREE.PlaneGeometry(0.9, 0.9), -7.2);
  }
  sign(18, canvasTexture(256, 256, (g) => {
    g.fillStyle = '#fff'; g.beginPath(); g.arc(128, 128, 124, 0, 7); g.fill();
    g.strokeStyle = '#c4161c'; g.lineWidth = 28; g.beginPath(); g.arc(128, 128, 108, 0, 7); g.stroke();
    g.fillStyle = '#111'; g.font = 'bold 110px sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(String(level.limit ?? 50), 128, 134);
  }), new THREE.CircleGeometry(0.55, 32));

  let red, green;
  if (level.light) {
    const metal = new THREE.MeshStandardMaterial({ color: '#2b2f33' });
    const s = level.light + 1;
    const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.09, 0.09, 4.2, 8), metal);
    pole.position.set(...spot(-4.3, s, 2.1));
    const head = new THREE.Mesh(new THREE.BoxGeometry(0.46, 1.25, 0.35), metal);
    head.position.set(...spot(-4.3, s, 4.4));
    const lamp = (color, y) => {
      const m = new THREE.Mesh(new THREE.CircleGeometry(0.15, 20), new THREE.MeshBasicMaterial({ color }));
      m.position.set(...spot(-4.3, s - 0.2, y));
      m.rotation.y = Math.PI;
      root.add(m);
      return m;
    };
    red = lamp('#ff3028', 4.78); green = lamp('#2ee66b', 4.02);
    lamp('#3a3018', 4.4);
    root.add(pole, head);
  }
  root.userData.setLight = (state) => {
    red?.material.color.set(state === 'red' ? '#ff3028' : '#3b1412');
    green?.material.color.set(state === 'green' ? '#2ee66b' : '#10301c');
  };
  return root;
}

export function dispose(root) {
  root.traverse((o) => {
    o.geometry?.dispose();
    if (o.material) { o.material.map?.dispose(); o.material.dispose(); }
  });
}
