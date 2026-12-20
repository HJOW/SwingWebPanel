// expect: 63
var U = new Uint8Array(1000); for (var q = 0; q < 1000; q++) U[q] = q;
function run() { var a = U, s = 0; for (var i = 0; i < 1000000; i++) { s = a[i & 511]; } return s; }
