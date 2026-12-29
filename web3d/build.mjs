// Bundles the 3D test into the Android app's assets. The output is committed, so CI needs no Node.
import { build } from 'esbuild';
import { copyFileSync, mkdirSync } from 'node:fs';

const out = '../app/src/main/assets/drive3d';
mkdirSync(out, { recursive: true });
await build({
  entryPoints: ['src/main.jsx'],
  outfile: `${out}/app.js`,
  bundle: true,
  format: 'iife',
  minify: true,
  target: 'chrome90',
  jsx: 'automatic',
  define: { 'process.env.NODE_ENV': '"production"' },
  logLevel: 'warning',
});
copyFileSync('src/index.html', `${out}/index.html`);
console.log('Built', out);
