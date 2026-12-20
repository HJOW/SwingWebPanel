// expect: 1000000
function f() { }
function run() { for (var i = 0; i < 1000000; i++) { f(); } return i; }
