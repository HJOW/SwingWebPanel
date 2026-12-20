// expect: 333333
function run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = Math.floor(i / 3); } return s; }
