// expect: 110
function run() { var t = 'abcdefghijklmnopqrstuvwxyz', s = 0; for (var i = 0; i < 1000000; i++) { s = t.charCodeAt(i % 26); } return s; }
