// expect: 10000099998
function run() { const a = []; for (let i = 0; i < 100000; i++) a.push(i); let s = 0; for (let k = 0; k < 3; k++) { s += a.map(x => x * 2).filter(x => x % 3 === 0).reduce((p, c) => p + c, 0); } return s; }
