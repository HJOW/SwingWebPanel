// expect: 446198416
function add3(a, b, c) { return a + b + c; }
function run() { var s = 0; for (var i = 0; i < 500000; i++) { s = add3(s, i, 1) | 0; } return s; }
