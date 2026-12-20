// expect: 1500000
var G = 0; var K = 3;
function run() { G = 0; for (var i = 0; i < 500000; i++) { G = G + K; } return G; }
