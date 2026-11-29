import { Card, Spinner } from './ui.jsx';

export const STAGES = [
  { id: 'planning', label: 'Planning' },
  { id: 'searching', label: 'Searching sources' },
  { id: 'reading', label: 'Reading' },
  { id: 'writing', label: 'Writing' },
  { id: 'verifying', label: 'Verifying quotes' },
];

/** Live progress while a report is being made: a step list plus the latest messages. */
export default function ProgressPanel({ steps }) {
  const currentStage = steps.length ? steps[steps.length - 1].stage : 'planning';
  const currentIndex = Math.max(0, STAGES.findIndex((s) => s.id === currentStage));
  const recent = steps.slice(-5);

  return (
    <Card className="p-5" aria-live="polite" aria-label="Research progress">
      <ol className="flex flex-wrap gap-x-6 gap-y-2">
        {STAGES.map((stage, index) => {
          const done = index < currentIndex;
          const active = index === currentIndex;
          return (
            <li
              key={stage.id}
              data-state={done ? 'done' : active ? 'active' : 'waiting'}
              className={`flex items-center gap-2 text-sm font-medium ${
                done ? 'text-emerald-700' : active ? 'text-brand-800' : 'text-gray-400'
              }`}
            >
              {done ? <span aria-hidden="true">✓</span> : active ? <Spinner /> : <span aria-hidden="true">○</span>}
              {stage.label}
            </li>
          );
        })}
      </ol>
      {recent.length > 0 && (
        <ul className="mt-4 space-y-1 border-t border-gray-100 pt-3 text-sm text-gray-600">
          {recent.map((step, i) => (
            <li key={`${i}-${step.message}`}>{step.message}</li>
          ))}
        </ul>
      )}
      <p className="mt-3 text-xs text-gray-400">This usually takes under a minute. Free AI limits can make it slower.</p>
    </Card>
  );
}
