// expect: 1
function run() { var a = 1; return (function () { return (function () { return (function () { return (function () { return (function () { return (function () { var s = 0; for (var i = 0; i < 1000000; i++) { s = a; } return s; })(); })(); })(); })(); })(); })(); }
