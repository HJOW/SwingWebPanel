// expect: 4999950000
function* gen(n) { for (let i = 0; i < n; i++) { yield i; } }
function run() { let s = 0; for (const v of gen(100000)) { s += v; } return s; }
