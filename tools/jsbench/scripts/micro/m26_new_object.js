// expect: 999999
class P { constructor(a) { this.a = a; } }
function run() { var o; for (var i = 0; i < 1000000; i++) { o = new P(i); } return o.a; }
