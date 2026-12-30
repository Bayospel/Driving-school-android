import React, { useEffect, useMemo, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import * as THREE from 'three';
import { initPhysics, createSim, trafficPlan, STEP, WHEELS } from './physics.js';
import { LEVELS, makeRoad } from './levels.js';
import { newTest, shift, step, instruction, PARK_WARNING } from './rules.js';
import { createProgress } from './progress.js';
import { buildWorld, dispose } from './world.js';
import { carWithWheels, danfo, sedan, wheelMesh, cockpit } from './car.js';
import { createAudio } from './audio.js';
import { skyTexture } from './sky.js';

// Provided by the Android app; missing when the page is opened in a browser.
const bridge = window.EUBridge;
const audio = createAudio();
// Levels unlock one by one for students. Set to false to open them all while testing.
const LOCK_LEVELS = false;
const progress = createProgress(bridge);
const controls = { steer: 0, gas: false, brake: false };
const wheelAngle = { value: 0, held: false };

/** Camera poses in the car's own space: position, look-at point, field of view. */
const VIEWS = {
  inside: { pos: new THREE.Vector3(0.36, 1.1, -0.5), look: new THREE.Vector3(0.18, 0.46, 2.4), fov: 66 },
  follow: { pos: new THREE.Vector3(0, 3.1, -7.8), look: new THREE.Vector3(0, 0.7, 4), fov: 52 },
};

function Game({ game, inside, running, onHud }) {
  const { scene, camera, gl, setDpr } = useThree();
  const speedCheck = useRef({ time: 0, frames: 0, lowered: false });
  const { level, road } = game.current;
  const world = useMemo(() => buildWorld(level, road), [level, road]);
  useEffect(() => () => dispose(world), [world]);
  const mirrorTarget = useMemo(() => new THREE.WebGLRenderTarget(320, 120), []);
  const mirrorCamera = useMemo(() => new THREE.PerspectiveCamera(32, 320 / 120, 0.5, 250), []);
  const rig = useMemo(() => {
    const car = new THREE.Group();
    const body = sedan('#b0432c');
    const wheels = WHEELS.map(() => { const w = wheelMesh(); car.add(w); return w; });
    const interior = cockpit(mirrorTarget.texture);
    car.add(body, interior);
    const traffic = trafficPlan(level).map((t) => (t.kind === 'danfo' ? danfo(t.color) : carWithWheels(t.color)));
    return { car, body, wheels, interior, traffic };
  }, [mirrorTarget]);
  const sun = useRef();
  const blend = useRef(inside ? 1 : 0);
  const clock = useRef({ acc: 0, frame: 0, hud: 0 });
  const background = useMemo(skyTexture, []);

  useEffect(() => {
    scene.background = background;
    scene.environment = background;
    scene.environmentIntensity = 0.55;
    scene.fog = new THREE.Fog('#dbe7ee', 90, 380);
  }, [scene, background]);

  useFrame((_, delta) => {
    const g = game.current;
    // A new level was just loaded; this scene is about to be replaced.
    if (g.road !== road) return;
    const c = clock.current;
    // Fixed physics steps, so the car behaves the same on slow and fast phones.
    // Nothing moves while the level menu is open.
    c.acc = running ? Math.min(c.acc + delta, 0.1) : 0;
    while (c.acc >= STEP) {
      c.acc -= STEP;
      // Like a real car, the wheel only swings back on its own while the car is moving.
      if (!wheelAngle.held) wheelAngle.value *= Math.exp(-Math.min(Math.abs(g.car.speed), 8) * 0.7 * STEP);
      controls.steer = wheelAngle.value / 135;
      g.car = g.sim.advance(g.state, controls);
      const r = step(g.state, g.car, controls, STEP);
      g.state = r.state;
      for (const e of r.events) {
        if (e === 'fault') audio.beep(false);
        if (e === 'pass') audio.beep(true);
        if (e === 'done') progress.record(level.id, g.state.score, g.state.passed);
      }
    }
    const car = g.car;
    rig.car.position.set(car.x, car.y, car.z);
    rig.car.quaternion.set(car.q.x, car.q.y, car.q.z, car.q.w);
    car.wheels.forEach((w, i) => {
      const [x, y, z] = WHEELS[i];
      rig.wheels[i].position.set(x, y - w.length, z);
      rig.wheels[i].rotation.set(w.spin, i < 2 ? car.steer : 0, 0, 'YXZ');
    });
    car.traffic.forEach((p, i) => {
      rig.traffic[i].position.set(p.x, p.y, p.z);
      rig.traffic[i].rotation.y = p.yaw;
    });
    // The body and cabin move on the springs; the wheels stay on the road.
    rig.body.rotation.set(car.pitch, 0, car.roll);
    rig.interior.rotation.set(car.pitch, 0, car.roll);
    const gearName = g.state.gear === 'D' && car.ratio ? `D${car.ratio}` : g.state.gear;
    rig.interior.userData.update(car.steer, g.state.rpm, car.speed, gearName, road, car.s);
    world.userData.setLight(g.state.light);
    audio.update(g.state.rpm, car.speed, controls.gas, controls.brake && Math.abs(car.speed) > 7);

    // Smooth move between the two views.
    blend.current += ((inside ? 1 : 0) - blend.current) * Math.min(1, delta * 6);
    const k = THREE.MathUtils.smoothstep(blend.current, 0, 1);
    const isInside = blend.current > 0.7;
    rig.interior.visible = isInside;
    rig.body.visible = !isInside;
    rig.wheels.forEach((w) => (w.visible = !isInside));

    rig.car.updateMatrixWorld();
    const local = VIEWS.follow.pos.clone().lerp(VIEWS.inside.pos, k);
    const look = VIEWS.follow.look.clone().lerp(VIEWS.inside.look, k);
    const tilt = new THREE.Euler(car.pitch * 0.8 * k, 0, car.roll * 0.8 * k);
    local.applyEuler(tilt);
    look.applyEuler(tilt);
    // Road texture through the seat: rougher on broken roads and mud.
    const rough = car.mud ? 0.0022 : level.bad ? 0.0014 : 0.00035;
    const shake = Math.min(Math.abs(car.speed), 12) * rough;
    local.y += Math.sin(car.time * 71) * shake;
    local.x += Math.sin(car.time * 47) * shake * 0.5;
    camera.position.copy(rig.car.localToWorld(local));
    camera.up.set(Math.sin(-car.roll * 0.8 * k), Math.cos(car.roll * 0.8 * k), 0);
    camera.lookAt(rig.car.localToWorld(look));
    camera.fov = THREE.MathUtils.lerp(VIEWS.follow.fov, VIEWS.inside.fov, k);
    camera.updateProjectionMatrix();

    sun.current.position.set(car.x - 18, car.y + 30, car.z - 12);
    sun.current.target.position.set(car.x, car.y, car.z + 8);
    sun.current.target.updateMatrixWorld();

    if (isInside && c.frame++ % 2 === 0) {
      mirrorCamera.position.copy(rig.car.localToWorld(new THREE.Vector3(0, 1.25, -2.4)));
      mirrorCamera.lookAt(rig.car.localToWorld(new THREE.Vector3(0, 0.9, -20)));
      gl.setRenderTarget(mirrorTarget);
      gl.render(scene, mirrorCamera);
      gl.setRenderTarget(null);
    }

    // Slower phones get a slightly softer picture instead of a jerky one.
    const check = speedCheck.current;
    check.time += delta; check.frames++;
    if (running && check.time > 4) {
      if (!check.lowered && check.frames / check.time < 34) { check.lowered = true; setDpr(1); }
      check.time = 0; check.frames = 0;
    }

    if ((c.hud += delta) > 0.1) {
      c.hud = 0;
      onHud({ ...g.state, speed: Math.round(Math.abs(car.speed) * 3.6), car });
    }
    window.__sim = g; // used by the screenshot check
  });

  return (
    <>
      <hemisphereLight args={['#dcecff', '#59603f', 0.8]} />
      <directionalLight
        ref={sun} intensity={2.3} color="#fff1da" castShadow
        shadow-mapSize={[2048, 2048]} shadow-camera-left={-30} shadow-camera-right={30}
        shadow-camera-top={30} shadow-camera-bottom={-30} shadow-camera-far={90} shadow-bias={-0.0005}
      />
      <primitive object={world} />
      <primitive object={rig.car} />
      {rig.traffic.map((o, i) => <primitive key={i} object={o} />)}
    </>
  );
}

/** A button that stays pressed for as long as a finger is on it. */
function Hold({ className, onChange, children }) {
  const [down, setDown] = useState(false);
  const set = (v) => { setDown(v); onChange(v); };
  return (
    <button
      className={`${className} ${down ? 'down' : ''}`}
      onPointerDown={(e) => { e.currentTarget.setPointerCapture(e.pointerId); audio.start(); set(true); }}
      onPointerUp={() => set(false)} onPointerCancel={() => set(false)} onLostPointerCapture={() => set(false)}
    >{children}</button>
  );
}

function SteeringWheel() {
  const el = useRef(), grab = useRef(null);
  useEffect(() => {
    let id;
    const paint = () => { el.current.style.transform = `rotate(${wheelAngle.value}deg)`; id = requestAnimationFrame(paint); };
    paint();
    return () => cancelAnimationFrame(id);
  }, []);
  const angle = (e) => {
    const r = e.currentTarget.getBoundingClientRect();
    return (Math.atan2(e.clientY - r.top - r.height / 2, e.clientX - r.left - r.width / 2) * 180) / Math.PI;
  };
  const release = () => { grab.current = null; wheelAngle.held = false; };
  return (
    <div
      className="wheel"
      onPointerDown={(e) => { e.currentTarget.setPointerCapture(e.pointerId); audio.start(); grab.current = angle(e); wheelAngle.held = true; }}
      onPointerMove={(e) => {
        if (grab.current === null) return;
        const a = angle(e);
        const turn = ((a - grab.current + 540) % 360) - 180;
        grab.current = a;
        wheelAngle.value = Math.max(-135, Math.min(135, wheelAngle.value + turn));
      }}
      onPointerUp={release} onPointerCancel={release}
    >
      <svg ref={el} viewBox="0 0 200 200">
        <circle cx="100" cy="100" r="86" fill="none" stroke="#1b1d21" strokeWidth="20" />
        <circle cx="100" cy="100" r="95" fill="none" stroke="#4a4f57" strokeWidth="2" />
        <path d="M22 100 H178 M100 100 V178" stroke="#2b2e34" strokeWidth="18" />
        <circle cx="100" cy="100" r="30" fill="#24272c" />
        <rect x="93" y="5" width="14" height="19" rx="3" fill="#ffc010" />
      </svg>
      <Hold className="horn" onChange={(v) => audio.horn(v)}>HORN</Hold>
    </div>
  );
}

const TABS = [['dashboard', 'Home'], ['attendance', 'Classes'], ['books', 'Books'], ['exams', 'Exams'], ['simulator', 'Drive']];

function newGame(level, road = makeRoad(level)) {
  const sim = createSim(level, road);
  return { level, road, sim, state: newTest(level), car: sim.read() };
}

function Menu({ current, onPick, onClose }) {
  return (
    <div className="menu">
      <header>
        <b>Choose a level</b>
        <button onClick={onClose}>Close</button>
      </header>
      <div className="cards">
        {LEVELS.map((level) => {
          const locked = LOCK_LEVELS && level.id > 1 && !progress.passed(level.id - 1);
          const best = progress.best(level.id);
          return (
            <button key={level.id} disabled={locked} className={level.id === current ? 'on' : ''} onClick={() => onPick(level)}>
              <small>Level {level.id}</small>
              <b>{level.name}</b>
              <span>{locked ? `Pass level ${level.id - 1} to unlock` : level.about}</span>
              <em>{progress.passed(level.id) ? `Passed · best ${best}` : best !== null ? `Best ${best}` : locked ? 'Locked' : 'Not passed yet'}</em>
            </button>
          );
        })}
      </div>
    </div>
  );
}

function App() {
  const game = useRef(null);
  if (!game.current) {
    const next = LEVELS.find((l) => !progress.passed(l.id)) ?? LEVELS[0];
    game.current = newGame(next);
  }
  const snapshot = () => ({ ...game.current.state, speed: 0, car: game.current.car });
  const [inside, setInside] = useState(true);
  const [menu, setMenu] = useState(true);
  const [run, setRun] = useState(0);
  const [hud, setHud] = useState(snapshot);
  const [muted, setMuted] = useState(false);

  useEffect(() => {
    // Let go of everything when the app goes to the background.
    const stop = () => {
      controls.gas = controls.brake = false;
      wheelAngle.held = false;
      audio.horn(false);
      audio.pause();
    };
    const hidden = () => document.hidden && stop();
    // The Android app sends "eu-pause" when it leaves the foreground.
    window.addEventListener('eu-pause', stop);
    document.addEventListener('visibilitychange', hidden);
    return () => { window.removeEventListener('eu-pause', stop); document.removeEventListener('visibilitychange', hidden); };
  }, []);

  const select = (gear) => { audio.start(); game.current.state = shift(game.current.state, gear, game.current.car.speed); };
  const load = (level) => {
    const { road, sim, level: old } = game.current;
    sim.free();
    game.current = newGame(level, level === old ? road : makeRoad(level));
    wheelAngle.value = 0;
    controls.gas = controls.brake = false;
    setRun((n) => n + (level === old ? 0 : 1));   // a new road rebuilds the scenery
    setHud(snapshot());
  };
  const restart = () => load(game.current.level);
  const { level } = game.current;
  const line = instruction(hud, hud.car);
  const next = LEVELS.find((l) => l.id === level.id + 1);

  return (
    <div className="app">
      <div className="stage">
        <Canvas shadows="soft" dpr={[1, 1.75]} camera={{ near: 0.08, far: 900 }} gl={{ antialias: true, powerPreference: 'high-performance' }}>
          <Game key={run} game={game} inside={inside} running={!menu} onHud={setHud} />
        </Canvas>

        <div className="panel stats">
          <div className="modes">
            <button className="badge gold" onClick={() => setMenu(true)}>Level {level.id} ▾</button>
            <button className="badge" onClick={() => bridge?.openChase()}>Night Chase</button>
          </div>
          <div className="numbers">
            <span>SCORE <b className="gold-text">{hud.score}</b></span>
            <span><b>{hud.speed}</b> km/h</span>
            <span>FAULTS: <b className="red-text">{hud.faults}</b></span>
          </div>
        </div>

        <button className="panel cam" onClick={() => setInside(!inside)}>
          <b>CAM: {inside ? 'INSIDE' : 'THIRD-PERSON'}</b>
          <small>Tap for {inside ? 'third-person' : 'inside'} view</small>
        </button>

        <div className="panel instruction">
          <b>{line.title}</b>
          <span>{line.hint}</span>
          {hud.message && <em className={hud.message === PARK_WARNING || hud.message.includes('ault') ? 'warn' : ''}>{hud.message}</em>}
        </div>

        <div className="right">
          <button className="small" onClick={() => { audio.start(); setMuted(audio.toggle()); }}>{muted ? 'Sound off' : 'Sound on'}</button>
          <button className="small" onClick={restart}>Restart</button>
        </div>

        <SteeringWheel />

        <div className="gears">
          {['P', 'D', 'R'].map((g) => (
            <button key={g} className={hud.gear === g ? 'on' : ''} onPointerDown={() => select(g)}>{g}</button>
          ))}
        </div>

        <div className="pedals">
          <Hold className="brake" onChange={(v) => (controls.brake = v)}>BRAKE</Hold>
          <Hold className="gas" onChange={(v) => (controls.gas = v)}>GAS</Hold>
        </div>

        {hud.finished && !menu && (
          <div className="panel result">
            <h2>{hud.passed ? 'You passed' : 'Try again'}</h2>
            <p>Score <b>{hud.score}</b> · Faults <b>{hud.faults}</b></p>
            {!hud.passed && <p>You need {70} points{level.bay ? ' and a good park' : ''}.</p>}
            <button onClick={restart}>Drive again</button>
            {hud.passed && next && <button onClick={() => load(next)}>Level {next.id}</button>}
            <button onClick={() => setMenu(true)}>Levels</button>
          </div>
        )}
        {menu && <Menu current={level.id} onClose={() => setMenu(false)} onPick={(l) => { audio.start(); load(l); setMenu(false); }} />}
      </div>

      <nav>
        {TABS.map(([route, label]) => (
          <button key={route} className={route === 'simulator' ? 'on' : ''} onClick={() => bridge?.openTab(route)}>{label}</button>
        ))}
      </nav>
    </div>
  );
}

class Guard extends React.Component {
  state = { failed: false };
  static getDerivedStateFromError() { return { failed: true }; }
  componentDidCatch(error) { window.showProblem(String(error.stack || error)); }
  render() { return this.state.failed ? null : this.props.children; }
}

initPhysics()
  .then(() => createRoot(document.getElementById('root')).render(<Guard><App /></Guard>))
  .catch((error) => window.showProblem(String(error.stack || error)));
