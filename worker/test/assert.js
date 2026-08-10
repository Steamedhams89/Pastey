// Minimal assert helpers used by worker.test.js

export function assert(condition, message) {
  if (!condition) {
    throw new Error(`Assertion failed: ${message}`);
  }
}

export function assertEquals(expected, actual, message) {
  if (expected !== actual) {
    throw new Error(`Assertion failed: ${message} — expected <${expected}> but got <${actual}>`);
  }
}

export function assertThrows(fn, messageFragment) {
  let threw = false;
  try {
    fn();
  } catch (e) {
    threw = true;
    if (messageFragment && !e.message.includes(messageFragment)) {
      throw new Error(`Expected error containing "${messageFragment}" but got "${e.message}"`);
    }
  }
  assert(threw, 'Expected function to throw');
}
