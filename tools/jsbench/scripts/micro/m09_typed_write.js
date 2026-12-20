// expect: 5
var U = new Uint8Array(1000);
function run() { var a = U; for (var i = 0; i < 1000000; i++) { a[i & 511] = i; } return a[5]; }
