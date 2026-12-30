// A sky with clouds and a horizon. It is also what the car paint and glass reflect.
import * as THREE from 'three';

export function skyTexture() {
  const c = document.createElement('canvas');
  c.width = 1024; c.height = 512;
  const g = c.getContext('2d');
  const sky = g.createLinearGradient(0, 0, 0, 512);
  sky.addColorStop(0, '#3f7dc4'); sky.addColorStop(0.3, '#86b7e6'); sky.addColorStop(0.49, '#e4eef3');
  sky.addColorStop(0.53, '#9aa88c'); sky.addColorStop(1, '#4c4a42');
  g.fillStyle = sky; g.fillRect(0, 0, 1024, 512);
  let seed = 5;
  const rand = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
  for (let i = 0; i < 46; i++) {
    const cx = rand() * 1024, cy = 90 + rand() * 140, size = 18 + rand() * 40;
    for (let k = 0; k < 14; k++) {
      const x = cx + (rand() - 0.5) * size * 3.2, y = cy + (rand() - 0.5) * size * 0.6, r = size * (0.35 + rand() * 0.5);
      const puff = g.createRadialGradient(x, y, 0, x, y, r);
      puff.addColorStop(0, 'rgba(255,255,255,0.34)'); puff.addColorStop(1, 'rgba(255,255,255,0)');
      g.fillStyle = puff;
      g.beginPath(); g.arc(x, y, r, 0, 7); g.fill();
    }
  }
  const t = new THREE.CanvasTexture(c);
  t.colorSpace = THREE.SRGBColorSpace;
  t.mapping = THREE.EquirectangularReflectionMapping;
  return t;
}
