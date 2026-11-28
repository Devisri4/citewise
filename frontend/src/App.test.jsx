import { render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from './App.jsx';

afterEach(() => vi.unstubAllGlobals());

it('shows the backend status once /api/info answers', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => ({ status: 'ok' }) }));
  render(<App />);
  expect(screen.getByRole('heading', { name: 'CiteWise' })).toBeInTheDocument();
  expect(await screen.findByText('Backend: ok')).toBeInTheDocument();
});

it('shows offline when the backend cannot be reached', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('down')));
  render(<App />);
  expect(await screen.findByText('Backend: offline')).toBeInTheDocument();
});
