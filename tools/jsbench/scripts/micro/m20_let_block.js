// expect: 999999
function run() { var s = 0; for (var i = 0; i < 1000000; i++) { let t = i; s = t; } return s; }
