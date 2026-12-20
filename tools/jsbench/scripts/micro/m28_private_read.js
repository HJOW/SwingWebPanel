// expect: 7
class A { #v = 7; run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = this.#v; } return s; } }
var OA = new A();
function run() { return OA.run(); }
