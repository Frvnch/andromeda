// Smoothly paces chat message batches (especially polled feeds like YouTube)
// so messages glide upward one by one at a natural Twitch-like cadence
// instead of jumping in large chunks.

export function createChatPacer({
  onEmit,
  maxQueue = 45,
  minIntervalMs = 95,
  maxIntervalMs = 360,
} = {}) {
  const queue = [];
  let timer = null;
  let stopped = false;
  let windowMs = 2400;

  function computeDelay() {
    const count = queue.length;
    if (count <= 0) return maxIntervalMs;
    const raw = Math.round(windowMs / count);
    return Math.max(minIntervalMs, Math.min(maxIntervalMs, raw));
  }

  function tick() {
    timer = null;
    if (stopped || !queue.length) return;
    const next = queue.shift();
    onEmit(next);
    if (queue.length && !stopped) {
      timer = setTimeout(tick, computeDelay());
    }
  }

  return {
    seed(items) {
      if (stopped || !Array.isArray(items) || !items.length) return;
      for (const item of items.slice(-18)) onEmit(item);
    },
    enqueue(items, pollWindowMs = 2400) {
      if (stopped) return;
      const list = Array.isArray(items) ? items : [items];
      if (!list.length) return;
      if (Number.isFinite(pollWindowMs) && pollWindowMs >= 400) {
        windowMs = Math.min(pollWindowMs, 6000);
      }
      for (const item of list) queue.push(item);
      if (queue.length > maxQueue) {
        queue.splice(0, queue.length - maxQueue);
      }
      if (!timer) {
        // Emit the first message quickly if queue was idle, then pace the rest smoothly.
        timer = setTimeout(tick, Math.min(60, computeDelay()));
      }
    },
    remove(predicate) {
      for (let i = queue.length - 1; i >= 0; i--) {
        if (predicate(queue[i])) queue.splice(i, 1);
      }
    },
    clear() {
      queue.length = 0;
      if (timer) {
        clearTimeout(timer);
        timer = null;
      }
    },
    stop() {
      stopped = true;
      queue.length = 0;
      if (timer) {
        clearTimeout(timer);
        timer = null;
      }
    },
  };
}
