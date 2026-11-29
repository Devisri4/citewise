import { describe, expect, it, vi } from 'vitest';
import { FakeEventSource } from '../test/fakeEventSource.js';
import { fetchReport, streamReport } from './api.js';

function handlers() {
  return { onProgress: vi.fn(), onReport: vi.fn(), onFailure: vi.fn() };
}

describe('streamReport', () => {
  it('opens the stream with the question encoded in the URL', () => {
    streamReport('Is C++ faster than Rust? (really)', handlers(), FakeEventSource);

    expect(FakeEventSource.last.url).toBe('/api/research/stream?question=Is%20C%2B%2B%20faster%20than%20Rust%3F%20(really)');
  });

  it('passes progress and then the report, and closes the stream', () => {
    const h = handlers();
    streamReport('a long enough question', h, FakeEventSource);
    const es = FakeEventSource.last;

    es.emit('progress', { stage: 'planning', message: 'Planning the research...' });
    es.emit('report', { id: 'abc' });

    expect(h.onProgress).toHaveBeenCalledWith({ stage: 'planning', message: 'Planning the research...' });
    expect(h.onReport).toHaveBeenCalledWith({ id: 'abc' });
    expect(es.closed).toBe(true);
  });

  it('does not treat the stream closing after the report as an error', () => {
    const h = handlers();
    streamReport('a long enough question', h, FakeEventSource);
    const es = FakeEventSource.last;

    es.emit('report', { id: 'abc' });
    es.fail();

    expect(h.onFailure).not.toHaveBeenCalled();
  });

  it('reports a failure event with the server message', () => {
    const h = handlers();
    streamReport('a long enough question', h, FakeEventSource);

    FakeEventSource.last.emit('failure', { error: 'No usable evidence was found.' });

    expect(h.onFailure).toHaveBeenCalledWith('No usable evidence was found.');
    expect(FakeEventSource.last.closed).toBe(true);
  });

  it('reports a lost connection when the stream breaks before the report', () => {
    const h = handlers();
    streamReport('a long enough question', h, FakeEventSource);

    FakeEventSource.last.fail();

    expect(h.onFailure).toHaveBeenCalledWith(expect.stringContaining('Lost the connection'));
    expect(FakeEventSource.last.closed).toBe(true);
  });

  it('turns unreadable server data into a clear failure instead of crashing', () => {
    const h = handlers();
    streamReport('a long enough question', h, FakeEventSource);

    FakeEventSource.last.emit('report', 'this is not json');

    expect(h.onFailure).toHaveBeenCalledWith(expect.stringContaining('unreadable'));
    expect(h.onReport).not.toHaveBeenCalled();
  });

  it('returns a function that closes the stream', () => {
    const close = streamReport('a long enough question', handlers(), FakeEventSource);

    close();

    expect(FakeEventSource.last.closed).toBe(true);
  });
});

describe('fetchReport', () => {
  it('returns the report JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => ({ id: 'abc' }) }));

    await expect(fetchReport('abc')).resolves.toEqual({ id: 'abc' });
    expect(fetch).toHaveBeenCalledWith('/api/reports/abc');
  });

  it('says clearly when the report does not exist', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 404 }));

    await expect(fetchReport('nope')).rejects.toThrow('not found');
  });

  it('says clearly when the server cannot be reached or fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    await expect(fetchReport('abc')).rejects.toThrow('Lost the connection');

    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 500 }));
    await expect(fetchReport('abc')).rejects.toThrow('Could not load');
  });

  it('encodes the id so it cannot change the path', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => ({}) }));

    await fetchReport('../x');

    expect(fetch).toHaveBeenCalledWith('/api/reports/..%2Fx');
  });
});
