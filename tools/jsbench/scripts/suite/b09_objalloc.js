// expect: 90000000000
function run() { var s = 0; for (var i = 0; i < 300000; i++) { var o = { a: i, b: i + 1, c: null }; s += o.a + o.b; } return s; }
