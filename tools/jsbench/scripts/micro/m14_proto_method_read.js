// expect: 1
class A { m() { return 1; } } class B extends A { } class C extends B { }
function run() { var o = new C(), s = 0; for (var i = 0; i < 1000000; i++) { s = o.m; } return typeof s === 'function' ? 1 : 0; }
