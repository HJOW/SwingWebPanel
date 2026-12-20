// expect: 10000000000
function run() { const pairs = []; for (let i = 0; i < 100000; i++) pairs.push([i, i + 1]); let s = 0; for (const [a, b] of pairs) { s += a + b; } return s; }
