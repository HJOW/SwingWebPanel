// expect: 999999
function f(a, b, c) { return a; }
function run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = f(i, 2, 3); } return s; }
