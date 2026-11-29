import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { FakeEventSource } from '../test/fakeEventSource.js';
import { sampleReport } from '../test/fixtures.js';
import Home from './Home.jsx';

const QUESTION = 'Kafka vs RabbitMQ for event-driven systems?';

function renderHome() {
  return render(
    <MemoryRouter>
      <Home />
    </MemoryRouter>,
  );
}

beforeEach(() => {
  FakeEventSource.last = null;
  vi.stubGlobal('EventSource', FakeEventSource);
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true }));
});

describe('Home', () => {
  it('wakes the free server as soon as the page opens', () => {
    renderHome();

    expect(fetch).toHaveBeenCalledWith('/actuator/health');
  });

  it('only allows a question of at least 10 characters', async () => {
    const user = userEvent.setup();
    renderHome();
    const button = screen.getByRole('button', { name: 'Research' });

    expect(button).toBeDisabled();
    await user.type(screen.getByLabelText('Your technical question'), 'too short');
    expect(button).toBeDisabled();
    expect(screen.getByText(/at least 10 characters/)).toBeInTheDocument();
    await user.type(screen.getByLabelText('Your technical question'), ' now long enough');
    expect(button).toBeEnabled();
  });

  it('fills the box from an example question', async () => {
    const user = userEvent.setup();
    renderHome();

    await user.click(screen.getByRole('button', { name: 'Is event sourcing worth the complexity?' }));

    expect(screen.getByLabelText('Your technical question')).toHaveValue('Is event sourcing worth the complexity?');
    expect(screen.getByRole('button', { name: 'Research' })).toBeEnabled();
  });

  it('streams live progress and then shows the report', async () => {
    const user = userEvent.setup();
    renderHome();
    await user.type(screen.getByLabelText('Your technical question'), QUESTION);

    await user.click(screen.getByRole('button', { name: 'Research' }));

    expect(FakeEventSource.last.url).toBe(`/api/research/stream?question=${encodeURIComponent(QUESTION)}`);
    expect(screen.getByRole('button', { name: /Researching/ })).toBeDisabled();
    expect(screen.getByLabelText('Your technical question')).toBeDisabled();

    act(() => FakeEventSource.last.emit('progress', { stage: 'searching', message: 'Searching arxiv for: kafka' }));
    expect(await screen.findByText('Searching arxiv for: kafka')).toBeInTheDocument();

    act(() => FakeEventSource.last.emit('report', sampleReport()));
    expect(await screen.findByRole('heading', { name: 'Kafka or RabbitMQ' })).toBeInTheDocument();
    expect(screen.getByText('3 of 4 claims verified (75%)')).toBeInTheDocument();
    expect(screen.queryByLabelText('Your technical question')).not.toBeInTheDocument();
  });

  it('shows the server message when the research fails and lets the user try again', async () => {
    const user = userEvent.setup();
    renderHome();
    await user.type(screen.getByLabelText('Your technical question'), QUESTION);
    await user.click(screen.getByRole('button', { name: 'Research' }));

    act(() => FakeEventSource.last.emit('failure', { error: 'The free AI quota is used up for the moment.' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('The free AI quota is used up for the moment.');
    expect(screen.getByRole('button', { name: 'Research' })).toBeEnabled();
  });

  it('goes back to an empty form with "Ask another question"', async () => {
    const user = userEvent.setup();
    renderHome();
    await user.type(screen.getByLabelText('Your technical question'), QUESTION);
    await user.click(screen.getByRole('button', { name: 'Research' }));
    act(() => FakeEventSource.last.emit('report', sampleReport()));

    await user.click(await screen.findByRole('button', { name: 'Ask another question' }));

    expect(screen.getByLabelText('Your technical question')).toHaveValue('');
  });

  it('closes the stream when the page is left', async () => {
    const user = userEvent.setup();
    const { unmount } = renderHome();
    await user.type(screen.getByLabelText('Your technical question'), QUESTION);
    await user.click(screen.getByRole('button', { name: 'Research' }));
    const source = FakeEventSource.last;

    unmount();

    expect(source.closed).toBe(true);
  });
});
