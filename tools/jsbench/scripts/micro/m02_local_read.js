// expect: 1
function run() { var a = 1, s = 0; for (var i = 0; i < 1000000; i++) { s = a; } return s; }
