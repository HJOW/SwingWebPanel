// Minimal testharness.js subset for running WPT WebAssembly JS API tests in one realm.
// The Java runner evaluates this file, the META scripts and the test file, then calls
// __runTests() and drains the promise queue.
var __tests = [];
var __passed = [];
var __failures = [];
var __done = false;
var __setup;

var __harnessContext = {
  step_func: function (f) { return f; },
  add_cleanup: function () {
  },
  unreached_func: function (message) {
    return function () {
      throw new Error(message || 'unreached');
    };
  }
};

function test(fn, name) {
  __tests.push({ name: name || '', fn: fn, promise: false });
}

function promise_test(fn, name) {
  __tests.push({ name: name || '', fn: fn, promise: true });
}

function setup(fn) {
  __setup = fn;
}

function assert_true(actual, description) {
  if (actual !== true) {
    throw new Error('assert_true: ' + (description || '') + ' got ' + String(actual));
  }
}

function assert_false(actual, description) {
  if (actual !== false) {
    throw new Error('assert_false: ' + (description || '') + ' got ' + String(actual));
  }
}

function assert_equals(actual, expected, description) {
  if (!Object.is(actual, expected)) {
    throw new Error('assert_equals: ' + (description || '') + ' expected ' + String(expected) + ' got ' + String(actual));
  }
}

function assert_not_equals(actual, notExpected, description) {
  if (Object.is(actual, notExpected)) {
    throw new Error('assert_not_equals: ' + (description || '') + ' got ' + String(actual));
  }
}

function assert_unreached(description) {
  throw new Error('assert_unreached: ' + (description || ''));
}

function assert_throws_js(errorType, fn, description) {
  var threw = false;
  try {
    fn();
  } catch (e) {
    threw = true;
    if (!(e instanceof errorType)) {
      throw new Error('assert_throws_js: ' + (description || '') + ' wrong error ' + String(e));
    }
  }
  if (!threw) {
    throw new Error('assert_throws_js: ' + (description || '') + ' did not throw');
  }
}

function assert_throws(errorType, fn, description) {
  assert_throws_js(errorType, fn, description);
}

function assert_array_equals(actual, expected, description) {
  if (!actual || actual.length !== expected.length) {
    throw new Error('assert_array_equals: ' + (description || '') + ' length');
  }
  for (var i = 0; i < expected.length; i++) {
    if (!Object.is(actual[i], expected[i])) {
      throw new Error('assert_array_equals: ' + (description || '') + ' index ' + i);
    }
  }
}

function assert_less_than(actual, expected, description) {
  if (!(actual < expected)) {
    throw new Error('assert_less_than: ' + (description || ''));
  }
}

function assert_greater_than(actual, expected, description) {
  if (!(actual > expected)) {
    throw new Error('assert_greater_than: ' + (description || ''));
  }
}

function assert_class_string(object, expected, description) {
  var actual = Object.prototype.toString.call(object).slice(8, -1);
  if (actual !== expected) {
    throw new Error('assert_class_string: ' + (description || '') + ' got ' + actual);
  }
}

function assert_own_property(object, name, description) {
  if (!Object.prototype.hasOwnProperty.call(object, name)) {
    throw new Error('assert_own_property: ' + (description || '') + ' ' + name);
  }
}

function assert_implements(condition, description) {
  if (!condition) {
    throw new Error('assert_implements: ' + (description || ''));
  }
}

function format_value(value) {
  return String(value);
}

function promise_rejects_exactly(t, expected, promise, description) {
  return promise.then(function () {
    throw new Error('promise_rejects_exactly: fulfilled ' + (description || ''));
  }, function (reason) {
    if (reason !== expected) {
      throw new Error('promise_rejects_exactly: wrong reason ' + String(reason));
    }
  });
}

function promise_rejects_js(t, errorType, promise, description) {
  return promise.then(function () {
    throw new Error('promise_rejects_js: fulfilled ' + (description || ''));
  }, function (reason) {
    if (!(reason instanceof errorType)) {
      throw new Error('promise_rejects_js: wrong error ' + String(reason));
    }
  });
}

function promise_rejects_dom(t, name, promise, description) {
  return promise.then(function () {
    throw new Error('promise_rejects_dom: fulfilled ' + (description || ''));
  }, function (reason) {
    if (!reason || reason.name !== name) {
      throw new Error('promise_rejects_dom: wrong error ' + String(reason));
    }
  });
}

function step_func(f) {
  return f;
}

function subsetTestByKey() {
}

function __runTests() {
  var index = 0;
  if (typeof __setup === 'function') {
    try {
      __setup();
    } catch (e) {
      __failures.push('setup: ' + String(e));
    }
  }
  function next() {
    if (index >= __tests.length) {
      __done = true;
      return;
    }
    var current = __tests[index];
    index++;
    try {
      var result = current.fn(__harnessContext);
      if (current.promise) {
        if (!result || typeof result.then !== 'function') {
          __failures.push(current.name + ': promise_test did not return a promise');
          next();
          return;
        }
        result.then(function () {
          __passed.push(current.name);
          next();
        }, function (reason) {
          __failures.push(current.name + ': ' + String(reason));
          next();
        });
        return;
      }
      __passed.push(current.name);
    } catch (e) {
      __failures.push(current.name + ': ' + String(e));
    }
    next();
  }
  next();
}
