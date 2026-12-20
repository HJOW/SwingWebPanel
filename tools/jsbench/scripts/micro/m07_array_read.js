// expect: 63
var A = []; for (var q = 0; q < 1000; q++) A[q] = q;
function run() { var a = A, s = 0; for (var i = 0; i < 1000000; i++) { s = a[i & 1023 & 511]; } return s; }
