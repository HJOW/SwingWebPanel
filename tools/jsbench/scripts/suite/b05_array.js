// expect: 24999750000
function run() { var a = []; var n = 100000; for (var i = 0; i < n; i++) { a[i] = i; } var s = 0; for (var k = 0; k < 5; k++) { for (var j = 0; j < n; j++) { s += a[j]; } } return s; }
