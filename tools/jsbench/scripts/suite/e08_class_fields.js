// expect: 5000550000
class A { x = 1; y = 2; constructor(k) { this.k = k; } sum() { return this.x + this.y + this.k; } }
class B extends A { z = 3; constructor(k) { super(k); } sum() { return super.sum() + this.z; } }
function run() { let s = 0; for (let i = 0; i < 100000; i++) { s += new B(i).sum(); } return s; }
