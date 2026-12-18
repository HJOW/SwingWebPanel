// Result reporter used instead of WPT's testharnessreport.js. It posts one line per
// test to the loopback runner: status, URI-encoded name and URI-encoded message.
(function (scope) {
  if (typeof scope.document === 'undefined') {
    return;
  }
  setup({ output: false });
  var key = scope.location.pathname + scope.location.search;
  add_completion_callback(function (tests, harness) {
    var lines = [['H', harness.status, encodeURIComponent(String(harness.message || ''))].join('\t')];
    for (var i = 0; i < tests.length; i++) {
      lines.push(['T', tests[i].status, encodeURIComponent(String(tests[i].name)),
        encodeURIComponent(String(tests[i].message || ''))].join('\t'));
    }
    fetch('/__report?key=' + encodeURIComponent(key), { method: 'POST', body: lines.join('\n') });
  });
})(self);
