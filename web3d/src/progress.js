// Best score and pass mark for each level, kept on the phone separately for each student.
export function createProgress(bridge) {
  const key = `eu-drive-${bridge?.studentId?.() ?? 'preview'}`;
  let data = {};
  try { data = JSON.parse(localStorage.getItem(key)) ?? {}; } catch { /* start fresh */ }
  return {
    best: (id) => data[id]?.best ?? null,
    passed: (id) => !!data[id]?.passed,
    record(id, score, passed) {
      const old = data[id] ?? {};
      data[id] = { best: Math.max(score, old.best ?? 0), passed: passed || !!old.passed };
      try { localStorage.setItem(key, JSON.stringify(data)); } catch { /* kept for this session only */ }
    },
  };
}
