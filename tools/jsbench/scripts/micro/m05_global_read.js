// expect: 1
var GA = 1;
function run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = GA; } return s; }
