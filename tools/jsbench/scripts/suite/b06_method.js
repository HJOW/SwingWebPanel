// expect: 600000
function Vec(x, y) { this.x = x; this.y = y; }
Vec.prototype.add = function (o) { return new Vec(this.x + o.x, this.y + o.y); };
function run() { var v = new Vec(0, 0); var d = new Vec(1, 2); for (var i = 0; i < 200000; i++) { v = v.add(d); } return v.x + v.y; }
