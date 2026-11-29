import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { sampleReport } from '../test/fixtures.js';
import ReportPage from './ReportPage.jsx';

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/r/:id" element={<ReportPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('ReportPage', () => {
  it('loads and shows the saved report for the id in the link', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => sampleReport() }));

    renderAt('/r/AbCd_fGh-JkL');

    expect(screen.getByRole('status')).toHaveTextContent('Loading report');
    expect(await screen.findByRole('heading', { name: 'Kafka or RabbitMQ' })).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledWith('/api/reports/AbCd_fGh-JkL');
    expect(screen.getByRole('link', { name: /Ask your own question/ })).toHaveAttribute('href', '/');
  });

  it('shows a clear message when the report does not exist', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 404 }));

    renderAt('/r/doesnotexist');

    expect(await screen.findByRole('alert')).toHaveTextContent('This report was not found.');
  });

  it('shows a clear message when the server cannot be reached', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));

    renderAt('/r/AbCd_fGh-JkL');

    expect(await screen.findByRole('alert')).toHaveTextContent('Lost the connection');
  });
});
