// Engine and tyre sound made with Web Audio, so there are no sound files to ship.
export function createAudio() {
  let ctx, engine, sub, high, engineGain, filter, tyreGain, windGain, skidGain, master;
  let muted = false;

  function start() {
    if (ctx) { ctx.resume(); return; }
    const Ctx = window.AudioContext || window.webkitAudioContext;
    if (!Ctx) return;
    ctx = new Ctx();
    master = ctx.createGain(); master.gain.value = muted ? 0 : 1; master.connect(ctx.destination);
    filter = ctx.createBiquadFilter(); filter.type = 'lowpass'; filter.frequency.value = 500;
    engineGain = ctx.createGain(); engineGain.gain.value = 0.05;
    engine = ctx.createOscillator(); engine.type = 'sawtooth';
    sub = ctx.createOscillator(); sub.type = 'square';
    engine.connect(filter); sub.connect(filter); filter.connect(engineGain); engineGain.connect(master);
    high = ctx.createOscillator(); high.type = 'triangle';
    const highGain = ctx.createGain(); highGain.gain.value = 0.35;
    high.connect(highGain); highGain.connect(filter);
    engine.start(); sub.start(); high.start();

    const buffer = ctx.createBuffer(1, ctx.sampleRate, ctx.sampleRate);
    const data = buffer.getChannelData(0);
    for (let i = 0; i < data.length; i++) data[i] = Math.random() * 2 - 1;
    const noise = (freq, q) => {
      const src = ctx.createBufferSource(); src.buffer = buffer; src.loop = true;
      const f = ctx.createBiquadFilter(); f.type = 'bandpass'; f.frequency.value = freq; f.Q.value = q;
      const g = ctx.createGain(); g.gain.value = 0;
      src.connect(f); f.connect(g); g.connect(master); src.start();
      return g;
    };
    tyreGain = noise(380, 0.6);
    skidGain = noise(1500, 9);
    windGain = noise(900, 0.3);
  }

  function update(rpm, speed, gas, skid) {
    if (!ctx) return;
    const t = ctx.currentTime;
    const hz = rpm / 30;
    engine.frequency.setTargetAtTime(hz, t, 0.05);
    sub.frequency.setTargetAtTime(hz / 2, t, 0.05);
    high.frequency.setTargetAtTime(hz * 2.01, t, 0.05);
    windGain.gain.setTargetAtTime(Math.min((speed * speed) / 280, 1) * 0.06, t, 0.2);
    filter.frequency.setTargetAtTime(350 + rpm * 0.25, t, 0.08);
    engineGain.gain.setTargetAtTime(gas ? 0.11 : 0.05, t, 0.08);
    tyreGain.gain.setTargetAtTime(Math.min(Math.abs(speed) / 14, 1) * 0.09, t, 0.1);
    skidGain.gain.setTargetAtTime(skid ? 0.25 : 0, t, 0.03);
  }

  function beep(ok) {
    if (!ctx || muted) return;
    const o = ctx.createOscillator(), g = ctx.createGain();
    o.frequency.value = ok ? 880 : 200;
    o.type = ok ? 'sine' : 'square';
    g.gain.setValueAtTime(0.12, ctx.currentTime);
    g.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.35);
    o.connect(g); g.connect(master); o.start(); o.stop(ctx.currentTime + 0.36);
  }

  function horn(on) {
    if (!ctx) return;
    if (on && !horn.nodes) {
      horn.nodes = [392, 494].map((f) => {
        const o = ctx.createOscillator(), g = ctx.createGain();
        o.type = 'square'; o.frequency.value = f; g.gain.value = 0.05;
        o.connect(g); g.connect(master); o.start();
        return o;
      });
    } else if (!on && horn.nodes) {
      horn.nodes.forEach((o) => o.stop());
      horn.nodes = null;
    }
  }

  return {
    start, update, beep, horn,
    pause: () => ctx?.suspend(),
    toggle() { muted = !muted; if (master) master.gain.value = muted ? 0 : 1; return muted; },
  };
}
