// expect: 0
class A { constructor() { this.v = 0; } run() { var s = 0; for (var i = 0; i < 1000000; i++) { s = this.v; } return s; } }
var OA = new A();
function run() { return OA.run(); }
