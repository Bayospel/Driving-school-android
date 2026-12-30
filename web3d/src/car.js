// Sedan bodywork and the driver's cockpit, built from code (no model files needed).
import * as THREE from 'three';
import { WHEELS, WHEEL_RADIUS } from './physics.js';
import { canvasTexture } from './world.js';

const std = (color, roughness = 0.6, metalness = 0, extra = {}) =>
  new THREE.MeshStandardMaterial({ color, roughness, metalness, ...extra });

const put = (parent, geo, mat, x = 0, y = 0, z = 0) => {
  const m = new THREE.Mesh(geo, mat);
  m.position.set(x, y, z);
  parent.add(m);
  return m;
};
const boxG = (w, h, d) => new THREE.BoxGeometry(w, h, d);

/** Extrudes a side profile (points are [z, y]) across the width of the car. */
function profile(points, width, bevel) {
  const shape = new THREE.Shape(points.map(([z, y]) => new THREE.Vector2(z, y)));
  const g = new THREE.ExtrudeGeometry(shape, {
    depth: width - bevel * 2, bevelEnabled: true, bevelSize: bevel, bevelThickness: bevel, bevelSegments: 4,
  });
  g.translate(0, 0, -(width - bevel * 2) / 2);
  g.rotateY(-Math.PI / 2);
  return g;
}

/** A bar running from a to b. */
function strut(parent, a, b, thickness, mat) {
  const va = new THREE.Vector3(...a), vb = new THREE.Vector3(...b);
  const m = put(parent, boxG(thickness, thickness, va.distanceTo(vb)), mat);
  m.position.copy(va).add(vb).multiplyScalar(0.5);
  m.lookAt(vb.clone().add(parent.getWorldPosition(new THREE.Vector3())));
  return m;
}

/** Narrows the cabin towards the roof, as real cars do. */
function taper(geometry) {
  const p = geometry.attributes.position;
  for (let i = 0; i < p.count; i++) {
    const height = Math.max(0, p.getY(i) - 0.56);
    p.setX(i, p.getX(i) * (1 - height * 0.34));
  }
  geometry.computeVertexNormals();
  return geometry;
}

/** The lower body, with rounded ends and cut-outs for the wheels. */
function bodyShell(width) {
  const s = new THREE.Shape();             // drawn as (z, y)
  const floor = -0.22;
  s.moveTo(-1.82, floor);
  s.absarc(-1.36, floor - 0.1, 0.47, Math.PI - 0.21, 0.21, true);
  s.lineTo(0.92, floor);
  s.absarc(1.38, floor - 0.1, 0.47, Math.PI - 0.21, 0.21, true);
  s.lineTo(2.08, floor);
  s.quadraticCurveTo(2.24, -0.16, 2.23, 0.12);
  s.quadraticCurveTo(2.22, 0.36, 1.92, 0.42);
  s.quadraticCurveTo(1.45, 0.52, 0.95, 0.56);
  s.lineTo(-1.45, 0.58);
  s.quadraticCurveTo(-2.05, 0.58, -2.18, 0.46);
  s.quadraticCurveTo(-2.27, 0.2, -2.2, -0.12);
  s.quadraticCurveTo(-2.12, floor, -1.82, floor);
  const bevel = 0.09;
  const g = new THREE.ExtrudeGeometry(s, {
    depth: width - bevel * 2, curveSegments: 16,
    bevelEnabled: true, bevelSize: bevel * 0.5, bevelThickness: bevel, bevelSegments: 5,
  });
  g.translate(0, 0, -(width - bevel * 2) / 2);
  g.rotateY(-Math.PI / 2);
  return g;
}

export function wheelMesh() {
  const g = new THREE.Group();
  const tyre = put(g, new THREE.CylinderGeometry(WHEEL_RADIUS, WHEEL_RADIUS, 0.26, 24), std('#141518', 0.9));
  tyre.rotation.z = Math.PI / 2;
  const rim = put(g, new THREE.CylinderGeometry(0.21, 0.21, 0.28, 20), std('#c9ced4', 0.3, 0.8));
  rim.rotation.z = Math.PI / 2;
  for (let i = 0; i < 5; i++) {
    const s = put(g, boxG(0.29, 0.05, 0.36), std('#5d636b', 0.4, 0.7));
    s.rotation.x = (i * Math.PI) / 5;
  }
  g.traverse((o) => (o.castShadow = true));
  return g;
}

export function sedan(color) {
  const root = new THREE.Group();
  const paint = new THREE.MeshPhysicalMaterial({ color, roughness: 0.32, metalness: 0.45, clearcoat: 1, clearcoatRoughness: 0.08 });
  const glass = std('#6d90ad', 0.03, 0.75);
  put(root, bodyShell(1.82), paint);
  put(root, taper(profile([[1.0, 0.53], [0.32, 1.05], [-0.1, 1.12], [-0.85, 1.07], [-1.55, 0.55]], 1.72, 0.09)), glass);
  put(root, taper(profile([[0.4, 1.03], [0.2, 1.13], [-0.35, 1.17], [-0.85, 1.12], [-1.0, 1.02]], 1.68, 0.07)), paint);
  // Door seams, handles and a chrome line under the windows.
  for (const x of [-0.915, 0.915]) {
    for (const z of [0.78, -0.28, -1.05]) put(root, boxG(0.006, 0.6, 0.012), std('#1b1d21', 0.6), x, 0.2, z);
    for (const z of [0.0, -0.82]) put(root, boxG(0.02, 0.035, 0.17), std('#d5dae0', 0.2, 0.9), x, 0.4, z);
    put(root, boxG(0.012, 0.02, 2.5), std('#d5dae0', 0.2, 0.9), x * 0.99, 0.57, -0.28);
  }
  for (const x of [-0.77, 0.77]) {
    put(root, boxG(0.06, 0.52, 0.1), paint, x * 0.99, 0.8, -0.28).rotation.z = Math.sign(x) * 0.27;
    put(root, boxG(0.2, 0.13, 0.12), paint, x * 1.3, 0.66, 0.85);
  }
  for (const x of [-0.6, 0.6]) {
    put(root, boxG(0.44, 0.13, 0.06), std('#b3121b', 0.3, 0.2, { emissive: '#5a0508' }), x, 0.34, -2.23);
    put(root, boxG(0.42, 0.13, 0.06), std('#eef4ff', 0.2, 0.2, { emissive: '#55606a' }), x, 0.24, 2.24);
  }
  put(root, boxG(0.5, 0.14, 0.03), std('#e9ecef'), 0, 0.14, -2.33);
  put(root, boxG(1.7, 0.16, 0.08), std('#2a2d32', 0.7), 0, -0.04, -2.29);
  put(root, boxG(1.3, 0.025, 0.05), std('#cfd4da', 0.3, 0.8), 0, 0.44, -2.23);
  put(root, boxG(1.84, 0.14, 4.1), std('#222529', 0.8), 0, -0.2, 0);
  root.traverse((o) => (o.castShadow = true));
  return root;
}

export function carWithWheels(color) {
  const g = sedan(color);
  for (const [x, , z] of WHEELS) {
    const w = wheelMesh();
    w.position.set(x, -0.42, z);
    g.add(w);
  }
  return g;
}

/** A yellow Lagos-style minibus. */
export function danfo(color) {
  const g = new THREE.Group();
  const paint = std(color, 0.45, 0.1), glass = std('#22303d', 0.15, 0.4), dark = std('#181a1d', 0.8);
  put(g, profile([[2.3, -0.2], [2.32, 0.5], [1.9, 1.35], [-2.25, 1.4], [-2.32, -0.2]], 1.9, 0.08), paint);
  for (const x of [-0.99, 0.99]) {
    for (const z of [-1.55, -0.5, 0.55]) put(g, boxG(0.02, 0.45, 0.9), glass, x, 0.85, z);
    for (const y of [0.22, 0.4]) put(g, boxG(0.02, 0.07, 4.5), dark, x * 1.005, y, 0);
  }
  put(g, boxG(1.6, 0.5, 0.02), glass, 0, 0.92, -2.4);
  const front = put(g, boxG(1.62, 0.72, 0.02), glass, 0, 0.93, 2.16);
  front.rotation.x = -0.44;
  for (const x of [-0.66, 0.66]) put(g, boxG(0.3, 0.18, 0.05), std('#b3121b', 0.3, 0.2, { emissive: '#5a0508' }), x, 0.2, -2.41);
  for (const [x, , z] of WHEELS) {
    const w = wheelMesh();
    w.position.set(x * 1.08, -0.42, z * 1.1);
    g.add(w);
  }
  g.traverse((o) => (o.castShadow = true));
  return g;
}

/** What the driver sees from the seat. The driver sits on the left (+x). */
export function cockpit(mirrorTexture) {
  const root = new THREE.Group();
  const dash = std('#4a5059', 0.85, 0, { emissive: '#15181d' });
  const trim = std('#24272d', 0.6, 0, { emissive: '#0b0c0f' });
  const soft = std('#353a42', 0.95, 0, { emissive: '#101216' });
  const chrome = std('#cfd5dd', 0.25, 0.9, { emissive: '#222428' });
  const lining = std('#8d8981', 0.95);
  const paint = std('#b0432c', 0.35, 0.18);
  const skin = std('#6b4430', 0.8, 0, { emissive: '#1c0f09' });
  const shirt = std('#00265f', 0.9);
  const glow = (color) => new THREE.MeshBasicMaterial({ color });

  put(root, profile([[2.15, 0.3], [2.1, 0.46], [1.0, 0.62], [0.95, 0.4]], 1.74, 0.07), paint);        // bonnet
  put(root, profile([[1.02, 0.2], [0.98, 0.64], [0.7, 0.71], [0.48, 0.66], [0.48, 0.2]], 1.78, 0.03), dash);
  put(root, boxG(1.76, 0.014, 0.014), chrome, 0, 0.605, 0.445);                                      // dash trim line
  put(root, boxG(0.5, 0.05, 0.14), trim, 0.38, 0.73, 0.55);                                          // instrument hood

  // Instrument cluster: rev counter, speedometer, fuel, temperature and gear.
  const clusterCanvas = document.createElement('canvas');
  clusterCanvas.width = 512; clusterCanvas.height = 192;
  const face = new THREE.CanvasTexture(clusterCanvas);
  face.colorSpace = THREE.SRGBColorSpace;
  const drawCluster = (gear) => {
    const g = clusterCanvas.getContext('2d');
    g.fillStyle = '#0b0c0e'; g.fillRect(0, 0, 512, 192);
    for (const [cx, max, stepBy, label] of [[118, 8, 1, 'x1000 rpm'], [394, 120, 20, 'km/h']]) {
      g.strokeStyle = '#6f8fb8'; g.lineWidth = 4; g.beginPath(); g.arc(cx, 96, 86, Math.PI * 0.72, Math.PI * 2.28); g.stroke();
      g.fillStyle = '#eef2f6'; g.font = 'bold 19px sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle';
      for (let v = 0; v <= max; v += stepBy) {
        const a = Math.PI * (0.75 + 1.5 * (v / max));
        g.fillText(String(v), cx + 64 * Math.cos(a), 96 + 64 * Math.sin(a));
      }
      g.font = '17px sans-serif'; g.fillText(label, cx, 150);
    }
    g.fillStyle = '#ffc010'; g.font = `bold ${gear.length > 1 ? 54 : 72}px sans-serif`; g.fillText(gear, 256, 82);
    g.fillStyle = '#9fb0c4'; g.font = '15px sans-serif';
    g.fillText('FUEL', 228, 148); g.fillText('TEMP', 286, 148);
    g.fillStyle = '#35c46a'; g.fillRect(208, 160, 30, 8); g.fillRect(268, 160, 18, 8);
    g.fillStyle = '#333a44'; g.fillRect(238, 160, 10, 8); g.fillRect(286, 160, 20, 8);
    face.needsUpdate = true;
  };
  const cluster = new THREE.Group();
  cluster.position.set(0.38, 0.64, 0.435);
  cluster.rotation.y = Math.PI;
  root.add(cluster);
  put(cluster, new THREE.PlaneGeometry(0.42, 0.158), new THREE.MeshBasicMaterial({ map: face }));
  const needle = (x) => {
    const pivot = new THREE.Group();
    pivot.position.set(x, 0, 0.005);
    put(pivot, boxG(0.062, 0.005, 0.002), glow('#ff4033'), 0.028);
    cluster.add(pivot);
    return pivot;
  };
  const rpmNeedle = needle(-0.11), speedNeedle = needle(0.11);

  // Centre stack: navigation screen, climate knobs, hazard button.
  const mapCanvas = document.createElement('canvas');
  mapCanvas.width = 256; mapCanvas.height = 128;
  const map = new THREE.CanvasTexture(mapCanvas);
  map.colorSpace = THREE.SRGBColorSpace;
  put(root, boxG(0.34, 0.2, 0.02), trim, -0.12, 0.54, 0.45);
  const screen = put(root, new THREE.PlaneGeometry(0.3, 0.165), new THREE.MeshBasicMaterial({ map }), -0.12, 0.54, 0.436);
  screen.rotation.y = Math.PI;
  for (const x of [-0.21, -0.12, -0.03]) {
    put(root, new THREE.CylinderGeometry(0.025, 0.025, 0.025, 16), chrome, x, 0.4, 0.44).rotation.x = Math.PI / 2;
  }
  put(root, boxG(0.05, 0.035, 0.02), glow('#d8362c'), -0.12, 0.665, 0.45);
  for (const x of [-0.74, -0.33, 0.09, 0.76]) {                                                     // air vents
    put(root, boxG(0.15, 0.065, 0.015), trim, x, 0.66, 0.447);
    for (const dy of [-0.018, 0, 0.018]) put(root, boxG(0.13, 0.005, 0.02), chrome, x, 0.66 + dy, 0.444);
  }
  put(root, boxG(0.34, 0.11, 0.012), soft, -0.6, 0.48, 0.446);                                      // glovebox
  put(root, boxG(0.08, 0.015, 0.015), chrome, -0.6, 0.51, 0.438);

  // Centre console with a gear lever that follows P, D and R, and the handbrake.
  put(root, boxG(0.3, 0.12, 0.62), soft, 0, 0.19, 0.1);
  const lever = new THREE.Group();
  lever.position.set(0, 0.25, 0.14);
  root.add(lever);
  put(lever, new THREE.CylinderGeometry(0.012, 0.012, 0.16, 10), chrome, 0, 0.08, 0);
  put(lever, new THREE.SphereGeometry(0.035, 16, 12), trim, 0, 0.17, 0);
  const brakeLever = put(root, boxG(0.035, 0.035, 0.2), trim, -0.09, 0.28, -0.06);
  brakeLever.rotation.x = -0.45;

  const column = new THREE.Group();
  column.position.set(0.38, 0.47, 0.3);
  column.rotation.x = 0.38;
  root.add(column);
  for (const s of [-1, 1]) {                                                                        // indicator and wiper stalks
    const stalk = put(column, new THREE.CylinderGeometry(0.008, 0.012, 0.13, 8), trim, 0.12 * s, 0.02, 0.05);
    stalk.rotation.z = Math.PI / 2 + 0.22 * s;
  }
  const wheel = new THREE.Group();
  column.add(wheel);
  put(wheel, new THREE.TorusGeometry(0.17, 0.022, 14, 48), trim);
  put(wheel, new THREE.CylinderGeometry(0.062, 0.062, 0.04, 24), soft).rotation.x = Math.PI / 2;
  put(wheel, new THREE.TorusGeometry(0.022, 0.005, 8, 20), chrome, 0, 0, -0.024);
  put(wheel, boxG(0.32, 0.035, 0.02), trim);
  put(wheel, boxG(0.035, 0.17, 0.02), trim, 0, -0.085, 0);
  for (const s of [-1, 1]) {
    for (const dx of [0.085, 0.11]) put(wheel, boxG(0.018, 0.018, 0.012), chrome, dx * s, 0, -0.016);
    // Hands at a quarter to three, with sleeves running back to the driver.
    const hand = new THREE.Group();
    hand.position.set(0.17 * s, 0.02, -0.012);
    wheel.add(hand);
    put(hand, new THREE.CapsuleGeometry(0.026, 0.05, 4, 10), skin);
    put(hand, new THREE.CapsuleGeometry(0.01, 0.035, 3, 8), skin, -0.028 * s, 0.022, -0.012).rotation.z = 1.1 * s;
    const arm = put(hand, new THREE.CylinderGeometry(0.026, 0.045, 0.3, 10), shirt, 0.045 * s, -0.11, -0.11);
    arm.rotation.set(0.75, 0, 0.35 * s);
  }
  put(wheel, boxG(0.02, 0.048, 0.052), std('#ffc010'), 0, 0.17, 0);

  // Windscreen frame, wipers, sun visors, roof, doors and door mirrors.
  for (const s of [-1, 1]) {
    strut(root, [0.86 * s, 0.66, 0.98], [0.7 * s, 1.3, 0.28], 0.07, trim);
    put(root, boxG(0.07, 0.5, 1.6), dash, 0.93 * s, 0.4, -0.05);
    put(root, boxG(0.09, 0.05, 1.6), trim, 0.91 * s, 0.67, -0.05);
    put(root, boxG(0.02, 0.035, 0.16), chrome, 0.885 * s, 0.53, 0.12);                               // door handle
    put(root, boxG(0.02, 0.12, 0.2), trim, 0.885 * s, 0.33, 0.25);                                   // speaker
    put(root, boxG(0.22, 0.12, 0.1), paint, 1.04 * s, 0.76, 0.72);
    put(root, boxG(0.42, 0.025, 0.14), lining, 0.42 * s, 1.31, 0.22);
    strut(root, [0.08 * s + 0.2, 0.69, 0.99], [0.08 * s - 0.33, 0.72, 0.99], 0.012, trim);
  }
  put(root, boxG(1.5, 0.05, 0.1), trim, 0, 1.32, 0.29);
  put(root, boxG(1.5, 0.04, 0.9), lining, 0, 1.36, -0.15);

  const mirror = (w, h, x, y, z) => {
    put(root, boxG(w + 0.03, h + 0.03, 0.03), trim, x, y, z + 0.018);
    const m = put(root, new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ map: mirrorTexture }), x, y, z);
    m.rotation.y = Math.PI;
    m.scale.x = -1; // a mirror image
    m.material.side = THREE.DoubleSide;
  };
  mirror(0.26, 0.08, -0.06, 1.17, 0.4);
  put(root, boxG(0.015, 0.09, 0.015), trim, -0.06, 1.25, 0.42);
  mirror(0.18, 0.1, 1.04, 0.77, 0.66);
  mirror(0.18, 0.1, -1.04, 0.77, 0.66);

  let shown = '';
  let frame = 0;
  root.userData.update = (steer, rpm, speed, gear, road, s) => {
    wheel.rotation.z = steer * 4.5;
    rpmNeedle.rotation.z = -Math.PI * (0.75 + 1.5 * Math.min(rpm / 8000, 1));
    speedNeedle.rotation.z = -Math.PI * (0.75 + 1.5 * Math.min((Math.abs(speed) * 3.6) / 120, 1));
    lever.rotation.x = { P: 0.3, D: -0.3, R: 0.02 }[gear[0]];
    if (gear !== shown) { shown = gear; drawCluster(gear); }
    if (frame++ % 12 === 0) {             // the road ahead, redrawn a few times a second
      const g = mapCanvas.getContext('2d');
      g.fillStyle = '#10243a'; g.fillRect(0, 0, 256, 128);
      g.strokeStyle = '#6f8fb8'; g.lineWidth = 12; g.beginPath();
      // The screen faces the driver, so the driver's right is the texture's right.
      for (let d = -10; d <= 70; d += 5) g.lineTo(128 - (road.center(s + d) - road.center(s)) * 2.4, 100 - d * 1.3);
      g.stroke();
      g.fillStyle = '#ffc010'; g.beginPath(); g.moveTo(128, 90); g.lineTo(137, 112); g.lineTo(119, 112); g.fill();
      g.fillStyle = '#dfe8f2'; g.font = 'bold 18px sans-serif'; g.fillText('E&U NAV', 8, 22);
      map.needsUpdate = true;
    }
  };
  return root;
}
