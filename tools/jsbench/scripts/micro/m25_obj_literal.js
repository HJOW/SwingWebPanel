// expect: 999999
function run() { var o; for (var i = 0; i < 1000000; i++) { o = { a: i, b: 2 }; } return o.a; }
