// expect: 999999
function run() { var o = { x: 1, y: 2 }; for (var i = 0; i < 1000000; i++) { o.y = i; } return o.y; }
