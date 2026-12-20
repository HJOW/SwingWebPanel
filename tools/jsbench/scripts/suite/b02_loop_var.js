// expect: -728379968
function run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = (s + i * 2) | 0; } return s; }
