// Tracks open modals so only the topmost one reacts to Escape, backdrop
// clicks, and Tab trapping. Register in an effect and return the cleanup.
let stack = [];

export function registerModal(id) {
  stack = stack.filter((entry) => entry !== id);
  stack.push(id);
  return () => {
    stack = stack.filter((entry) => entry !== id);
  };
}

export function isTopModal(id) {
  return stack.length > 0 && stack[stack.length - 1] === id;
}
