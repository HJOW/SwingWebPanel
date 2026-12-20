// expect: -910800736
function run() { var parts = []; for (var i = 0; i < 2000; i++) { parts.push(String.fromCharCode(65 + (i % 26))); } var s = parts.join(''); var h = 0; for (var k = 0; k < 100; k++) { for (var j = 0; j < s.length; j++) { h = (h * 31 + s.charCodeAt(j)) | 0; } } return h; }
