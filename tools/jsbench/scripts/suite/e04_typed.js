// expect: 1422118080
function run() { const n = 200000; const u = new Uint8Array(n); for (let i = 0; i < n; i++) u[i] = i & 255; const dv = new DataView(u.buffer); let s = 0; for (let i = 0; i + 4 <= n; i += 4) { s = (s + dv.getUint32(i, true)) | 0; } for (let i = 0; i < n; i++) s = (s + u[i]) | 0; return s; }
