// expect: 999999
class A { m(a) { return a; } }
function run() { var o = new A(), s = 0; for (var i = 0; i < 1000000; i++) { s = o.m(i); } return s; }
