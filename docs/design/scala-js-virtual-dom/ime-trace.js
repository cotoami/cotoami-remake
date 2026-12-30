// Paste into the Desktop Web Inspector console on a disposable test database.
// Records typed text and keys in memory. See webview-checks.md before use.
(() => {
  const events = [
    "focusin", "focusout", "keydown", "keyup", "compositionstart",
    "compositionupdate", "compositionend", "beforeinput", "input", "change"
  ];
  const name = "cotoamiImeTrace";
  window[name]?.stop();
  const ids = new WeakMap();
  let nextId = 1;
  let selector;
  let started;
  const rows = [];

  function id(node) {
    if (!node) return null;
    if (!ids.has(node)) ids.set(node, nextId++);
    return ids.get(node);
  }

  function field(css = selector) {
    const matches = document.querySelectorAll(css);
    const node = matches[0];
    if (matches.length !== 1 ||
        !node.matches('textarea, input:is([type="text"], [type="search"], :not([type]))')) {
      return null;
    }
    return node;
  }

  function record(type, node, event) {
    rows.push({
      ms: Math.round((performance.now() - started) * 10) / 10,
      type, node: id(node), active: id(document.activeElement),
      key: event?.key, keyCode: event?.keyCode,
      ctrl: event?.ctrlKey, meta: event?.metaKey,
      isComposing: event?.isComposing, inputType: event?.inputType,
      value: node?.value, start: node?.selectionStart, end: node?.selectionEnd
    });
  }

  function listen(event) {
    if (event.target === field()) record(event.type, event.target, event);
  }

  function stop() {
    if (selector) {
      record("stop", field());
      events.forEach(type => document.removeEventListener(type, listen, true));
      selector = undefined;
    }
    return rows.slice();
  }

  function clear() {
    stop();
    rows.length = 0;
  }

  window[name] = {
    start(css) {
      clear();
      const node = field(css);
      if (!node) {
        throw new Error("Select exactly one text or search input or textarea.");
      }
      selector = css;
      started = performance.now();
      record("start", node);
      events.forEach(type => document.addEventListener(type, listen, true));
    },
    mark(label) {
      if (!selector) throw new Error("Start a trace first.");
      record(label, field());
    },
    stop, clear
  };
})();
