// expect: 1500000.5
function run() { var s = 0.5; for (var i = 0; i < 1000000; i++) { s = s + 1.5; } return s; }
