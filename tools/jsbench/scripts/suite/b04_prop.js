// expect: 500004
function run() { var o = { x: 1, y: 2, z: 3 }; for (var i = 0; i < 500000; i++) { o.x = o.y + o.z + i; } return o.x; }
