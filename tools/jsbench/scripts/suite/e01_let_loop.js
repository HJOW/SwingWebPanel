// expect: -728379968
function run() { let s = 0; for (let i = 0; i < 1000000; i++) { s = (s + i * 2) | 0; } return s; }
