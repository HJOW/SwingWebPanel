// expect: 20000500000
function run() { let s = 0; const base = { a: 1, b: { c: 2 } }; for (let i = 0; i < 200000; i++) { const o = { ...base, i }; s += (o?.b?.c ?? 0) + (o.missing?.x ?? 1) + o.i; } return s; }
