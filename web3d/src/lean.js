// How the body pitches and rolls on its springs as the car brakes, accelerates and corners.
export function createLean() {
  let pitch = 0, roll = 0, pitchRate = 0, rollRate = 0;
  return (accel, lateral, dt) => {
    const clamp = (v) => Math.max(-0.055, Math.min(0.055, v));
    // Positive pitch is nose down; positive roll leans the body to the right.
    pitchRate += ((clamp(-accel * 0.0055) - pitch) * 90 - pitchRate * 11) * dt;
    rollRate += ((clamp(lateral * 0.0075) - roll) * 70 - rollRate * 10) * dt;
    pitch += pitchRate * dt;
    roll += rollRate * dt;
    return { pitch, roll };
  };
}
