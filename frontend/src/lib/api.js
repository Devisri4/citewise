// In development Vite forwards /api to the Spring Boot backend, so the base is empty.
// In production set VITE_API_URL to the backend address (e.g. https://citewise-api.onrender.com).
export const API_BASE = (import.meta.env.VITE_API_URL || '').replace(/\/$/, '');

export const MIN_QUESTION = 10;
export const MAX_QUESTION = 500;

const LOST_CONNECTION =
  'Lost the connection to the server. The free server may be waking up, so please try again in a minute.';

/** Opens the progress stream for a question. Returns a function that closes it. */
export function streamReport(question, handlers, EventSourceImpl = globalThis.EventSource) {
  const url = `${API_BASE}/api/research/stream?question=${encodeURIComponent(question)}`;
  const source = new EventSourceImpl(url);
  let finished = false;

  const finish = () => {
    finished = true;
    source.close();
  };
  // Reads one server event; a broken event ends the stream with a clear message instead of a crash.
  const listen = (name, handle) => {
    source.addEventListener(name, (event) => {
      if (finished) return;
      let data;
      try {
        data = JSON.parse(event.data);
      } catch {
        finish();
        handlers.onFailure('The server sent something unreadable. Please try again.');
        return;
      }
      handle(data);
    });
  };

  listen('progress', (data) => handlers.onProgress(data));
  listen('report', (data) => {
    finish();
    handlers.onReport(data);
  });
  listen('failure', (data) => {
    finish();
    handlers.onFailure(data.error || 'Something went wrong. Please try again.');
  });
  // The browser also raises "error" when the server closes the stream after the report, hence the finished flag.
  source.onerror = () => {
    if (finished) return;
    finish();
    handlers.onFailure(LOST_CONNECTION);
  };

  return finish;
}

/** A saved report for a share link. Throws an Error whose message is safe to show. */
export async function fetchReport(id) {
  let response;
  try {
    response = await fetch(`${API_BASE}/api/reports/${encodeURIComponent(id)}`);
  } catch {
    throw new Error(LOST_CONNECTION);
  }
  if (response.status === 404) {
    throw new Error('This report was not found. It may have been deleted.');
  }
  if (!response.ok) {
    throw new Error('Could not load this report. Please try again.');
  }
  return response.json();
}

/** The free server sleeps when idle; a quick request on page load starts waking it. Failures are ignored. */
export function wakeServer() {
  fetch(`${API_BASE}/actuator/health`).catch(() => {});
}
