import { useEffect } from 'react';
import ProgressPanel from '../components/ProgressPanel.jsx';
import QuestionForm from '../components/QuestionForm.jsx';
import ReportView from '../components/ReportView.jsx';
import { Button, Card, ErrorNotice } from '../components/ui.jsx';
import { useResearch } from '../hooks/useResearch.js';
import { wakeServer } from '../lib/api.js';

const STEPS = [
  ['Plan', 'AI splits your question into focused sub-questions.'],
  ['Research', 'Six free sources are searched in parallel and read.'],
  ['Write', 'AI writes a report from the quoted notes only.'],
  ['Verify', 'Java checks every quote against the real source text. Unproven claims are dropped.'],
];

export default function Home() {
  const { phase, steps, report, error, start, reset } = useResearch();

  useEffect(() => {
    wakeServer();
  }, []);

  return (
    <div className="space-y-8">
      {phase === 'idle' && (
        <section className="space-y-3 text-center">
          <h1 className="text-4xl font-extrabold tracking-tight text-brand-900">Research you can check.</h1>
          <p className="mx-auto max-w-2xl text-gray-600">
            Ask a technical question. CiteWise reads Wikipedia, arXiv, OpenAlex, Hacker News, GitHub and Stack Overflow, then
            writes a report where every claim comes with a quote that was verified word-for-word in the source.
          </p>
        </section>
      )}

      {phase !== 'done' && (
        <Card className="p-5">
          <QuestionForm onSubmit={start} busy={phase === 'running'} />
        </Card>
      )}

      {phase === 'running' && <ProgressPanel steps={steps} />}

      {phase === 'failed' && (
        <div className="space-y-3">
          <ErrorNotice>{error}</ErrorNotice>
        </div>
      )}

      {phase === 'done' && report && (
        <div className="space-y-6">
          <Button variant="secondary" onClick={reset}>
            Ask another question
          </Button>
          <ReportView report={report} />
        </div>
      )}

      {phase === 'idle' && (
        <section aria-label="How it works">
          <ol className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {STEPS.map(([title, text], index) => (
              <li key={title}>
                <Card className="h-full p-4">
                  <p className="text-xs font-semibold text-brand-600">Step {index + 1}</p>
                  <p className="mt-1 font-semibold text-gray-900">{title}</p>
                  <p className="mt-1 text-sm text-gray-600">{text}</p>
                </Card>
              </li>
            ))}
          </ol>
        </section>
      )}
    </div>
  );
}
