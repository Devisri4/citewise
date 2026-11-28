import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { sampleReport } from '../test/fixtures.js';
import ReportView from './ReportView.jsx';

describe('ReportView', () => {
  it('shows the title, the question and how many claims were verified', () => {
    render(<ReportView report={sampleReport()} />);

    expect(screen.getByRole('heading', { name: 'Kafka or RabbitMQ' })).toBeInTheDocument();
    expect(screen.getByText('Kafka vs RabbitMQ for event-driven systems?')).toBeInTheDocument();
    expect(screen.getByText('3 of 4 claims verified (75%)')).toBeInTheDocument();
    expect(screen.getByText('2 sources')).toBeInTheDocument();
  });

  it('shows the bottom line and every finding with its confidence', () => {
    render(<ReportView report={sampleReport()} />);

    const bottom = screen.getByRole('region', { name: 'Bottom line' });
    expect(within(bottom).getByText('Kafka suits high-volume event streams.')).toBeInTheDocument();
    expect(within(bottom).getByText('High confidence')).toBeInTheDocument();

    const findings = screen.getByRole('region', { name: 'Findings' });
    expect(within(findings).getByText('Kafka is a distributed event store.')).toBeInTheDocument();
    expect(within(findings).getByText('Single source')).toBeInTheDocument();
    expect(within(findings).getByText('Medium confidence')).toBeInTheDocument();
  });

  it('shows each checked quote with its source and a safe link', () => {
    render(<ReportView report={sampleReport()} />);
    const findings = screen.getByRole('region', { name: 'Findings' });

    expect(within(findings).getByText('1 checked quote')).toBeInTheDocument();
    expect(within(findings).getByText('2 checked quotes')).toBeInTheDocument();
    const quote = within(findings).getByText(/Apache Kafka is a distributed event store and stream-processing platform/);
    expect(quote.tagName).toBe('BLOCKQUOTE');
    const link = within(findings).getByRole('link', { name: 'Apache Kafka', hidden: true });
    expect(link).toHaveAttribute('href', 'https://en.wikipedia.org/wiki/Apache_Kafka');
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    expect(within(findings).getAllByText('✓ quote found in source').length).toBeGreaterThan(0);
  });

  it('never turns a non-https URL into a link', () => {
    const bad = {
      noteId: 'N9',
      quote: 'a quote that is definitely long enough',
      source: 'github',
      title: 'Evil page',
      url: 'javascript:alert(1)',
    };
    render(<ReportView report={sampleReport({ claims: [{ text: 'A claim with a bad link.', confidence: 'LOW', citations: [bad] }], sources: [{ source: 'github', title: 'Evil page', url: 'javascript:alert(1)' }] })} />);

    expect(screen.queryByRole('link', { name: 'Evil page', hidden: true })).not.toBeInTheDocument();
    expect(screen.getAllByText('Evil page').length).toBeGreaterThan(0);
  });

  it('shows disagreements between sources', () => {
    render(<ReportView report={sampleReport()} />);

    const conflicts = screen.getByRole('region', { name: 'Sources disagree' });
    expect(within(conflicts).getByText(/One comment finds Kafka hard to run/)).toBeInTheDocument();
  });

  it('lists the sources used and any warnings', () => {
    render(<ReportView report={sampleReport()} />);

    const sources = screen.getByRole('region', { name: 'Sources used' });
    expect(within(sources).getByText('Wikipedia')).toBeInTheDocument();
    expect(within(sources).getByText('Hacker News')).toBeInTheDocument();
    expect(screen.getByText('Could not read arxiv (it may be down or rate limited).')).toBeInTheDocument();
  });

  it('leaves out sections that have nothing in them', () => {
    render(<ReportView report={sampleReport({ bottomLine: null, conflicts: [], warnings: [] })} />);

    expect(screen.queryByRole('region', { name: 'Bottom line' })).not.toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Sources disagree' })).not.toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Warnings' })).not.toBeInTheDocument();
  });

  it('copies the share link when the report was saved', async () => {
    const user = userEvent.setup();
    const writeText = vi.fn().mockResolvedValue();
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    render(<ReportView report={sampleReport()} />);

    await user.click(screen.getByRole('button', { name: 'Copy share link' }));

    expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/r/AbCd_fGh-JkL`);
    expect(await screen.findByRole('button', { name: 'Link copied' })).toBeInTheDocument();
  });

  it('shows the link to copy by hand when the clipboard is blocked', async () => {
    const user = userEvent.setup();
    Object.defineProperty(navigator, 'clipboard', { value: { writeText: vi.fn().mockRejectedValue(new Error('no')) }, configurable: true });
    render(<ReportView report={sampleReport()} />);

    await user.click(screen.getByRole('button', { name: 'Copy share link' }));

    expect(await screen.findByText(/Copy this link:.*\/r\/AbCd_fGh-JkL/)).toBeInTheDocument();
  });

  it('says so when the report could not be saved', () => {
    render(<ReportView report={sampleReport({ saved: false })} />);

    expect(screen.queryByRole('button', { name: 'Copy share link' })).not.toBeInTheDocument();
    expect(screen.getByText(/could not be saved/)).toBeInTheDocument();
  });
});
