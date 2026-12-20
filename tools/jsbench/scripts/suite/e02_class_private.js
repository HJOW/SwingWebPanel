// expect: 46605800592
class P { #x = 0; #y = 1; step(d) { this.#x = this.#x + this.#y + d; return this.#x; } get x() { return this.#x; } }
function run() { const p = new P(); let s = 0; for (let i = 0; i < 300000; i++) { s = (s + p.step(i)) | 0; } return s + p.x; }
