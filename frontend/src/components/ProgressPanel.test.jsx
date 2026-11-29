import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import ProgressPanel from './ProgressPanel.jsx';

function stateOf(label) {
  return screen.getByText(label).closest('li').getAttribute('data-state');
}

describe('ProgressPanel', () => {
  it('starts at planning when nothing has happened yet', () => {
    render(<ProgressPanel steps={[]} />);

    expect(stateOf('Planning')).toBe('active');
    expect(stateOf('Verifying quotes')).toBe('waiting');
  });

  it('marks earlier stages done, the current one active and later ones waiting', () => {
    render(<ProgressPanel steps={[
      { stage: 'planning', message: 'Planned 4 sub-questions.' },
      { stage: 'searching', message: 'Searching arxiv for: kafka' },
      { stage: 'reading', message: 'Reading 6 sources for: kafka' },
    ]} />);

    expect(stateOf('Planning')).toBe('done');
    expect(stateOf('Searching sources')).toBe('done');
    expect(stateOf('Reading')).toBe('active');
    expect(stateOf('Writing')).toBe('waiting');
  });

  it('shows the latest messages, at most five', () => {
    const steps = Array.from({ length: 8 }, (_, i) => ({ stage: 'searching', message: `message ${i + 1}` }));
    render(<ProgressPanel steps={steps} />);

    expect(screen.queryByText('message 3')).not.toBeInTheDocument();
    expect(screen.getByText('message 4')).toBeInTheDocument();
    expect(screen.getByText('message 8')).toBeInTheDocument();
  });
});
