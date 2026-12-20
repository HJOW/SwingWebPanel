// expect: 1000
var U = new Uint8Array(1000);
function run() { var a = U, s = 0; for (var i = 0; i < 1000000; i++) { s = a.length; } return s; }
