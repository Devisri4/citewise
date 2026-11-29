/** A stand-in for the browser's EventSource: tests push server events into it with emit(). */
export class FakeEventSource {
  static last = null;

  constructor(url) {
    this.url = url;
    this.listeners = {};
    this.closed = false;
    this.onerror = null;
    FakeEventSource.last = this;
  }

  addEventListener(name, handler) {
    (this.listeners[name] ||= []).push(handler);
  }

  close() {
    this.closed = true;
  }

  emit(name, data) {
    const payload = typeof data === 'string' ? data : JSON.stringify(data);
    (this.listeners[name] || []).forEach((handler) => handler({ data: payload }));
  }

  fail() {
    if (this.onerror) this.onerror(new Event('error'));
  }
}
