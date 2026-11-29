import { useState } from 'react';
import { MAX_QUESTION, MIN_QUESTION } from '../lib/api.js';
import { Button, Spinner } from './ui.jsx';

const EXAMPLES = [
  'Kafka vs RabbitMQ for event-driven systems?',
  'What is the current evidence on LLM hallucination detection?',
  'Is event sourcing worth the complexity?',
];

export default function QuestionForm({ onSubmit, busy }) {
  const [question, setQuestion] = useState('');
  const length = question.trim().length;
  const valid = length >= MIN_QUESTION && length <= MAX_QUESTION;

  function submit(event) {
    event.preventDefault();
    if (valid && !busy) onSubmit(question.trim());
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <label htmlFor="question" className="block text-sm font-semibold text-gray-800">
        Your technical question
      </label>
      <textarea
        id="question"
        rows={3}
        maxLength={MAX_QUESTION}
        value={question}
        disabled={busy}
        onChange={(e) => setQuestion(e.target.value)}
        placeholder="e.g. Kafka vs RabbitMQ for event-driven systems?"
        className="block w-full resize-none rounded-xl border-0 p-3 text-sm text-gray-900 ring-1 ring-gray-300 placeholder:text-gray-400 focus:ring-2 focus:ring-brand-500 disabled:bg-gray-50"
      />
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-2" aria-label="Example questions">
          {EXAMPLES.map((example) => (
            <button
              key={example}
              type="button"
              disabled={busy}
              onClick={() => setQuestion(example)}
              className="rounded-full bg-brand-50 px-3 py-1 text-xs font-medium text-brand-700 hover:bg-brand-100 disabled:opacity-50"
            >
              {example}
            </button>
          ))}
        </div>
        <div className="flex items-center gap-3">
          <span className="text-xs text-gray-500" aria-live="polite">
            {length}/{MAX_QUESTION}
          </span>
          <Button type="submit" disabled={!valid || busy}>
            {busy && <Spinner />}
            {busy ? 'Researching…' : 'Research'}
          </Button>
        </div>
      </div>
      {length > 0 && length < MIN_QUESTION && (
        <p className="text-xs text-gray-500">Please write at least {MIN_QUESTION} characters.</p>
      )}
    </form>
  );
}
