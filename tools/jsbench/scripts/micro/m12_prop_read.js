// expect: 2
function run() { var o = { x: 1, y: 2 }, s = 0; for (var i = 0; i < 1000000; i++) { s = o.y; } return s; }
