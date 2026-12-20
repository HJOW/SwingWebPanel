// expect: 20000100000
function make(k) { return function (x) { return x + k; }; }
function run() { var s = 0; for (var i = 0; i < 200000; i++) { var f = make(i); s += f(1); } return s; }
