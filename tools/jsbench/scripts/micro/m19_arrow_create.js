// expect: 1000000
function run() { var f; for (var i = 0; i < 1000000; i++) { f = () => i; } return f(); }
