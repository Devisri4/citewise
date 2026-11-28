import { useState } from 'react';
import { confidenceInfo, formatDate, percent, safeUrl, sourceLabel } from '../lib/format.js';
import { Badge, Button, Card } from './ui.jsx';

function SourceLink({ citation }) {
  const href = safeUrl(citation.url);
  return href ? (
    <a href={href} target="_blank" rel="noopener noreferrer" className="font-medium text-brand-700 underline-offset-2 hover:underline">
      {citation.title}
    </a>
  ) : (
    <span className="font-medium">{citation.title}</span>
  );
}

/** One checked quote: it was found word-for-word in the source text. */
function Citation({ citation }) {
  return (
    <figure className="rounded-lg bg-gray-50 p-3 ring-1 ring-gray-200">
      <blockquote className="border-l-2 border-brand-300 pl-3 text-sm italic text-gray-700">“{citation.quote}”</blockquote>
      <figcaption className="mt-2 flex flex-wrap items-center gap-2 text-xs text-gray-600">
        <Badge className="bg-white text-gray-700 ring-gray-300">{sourceLabel(citation.source)}</Badge>
        <SourceLink citation={citation} />
        <span className="text-emerald-700">✓ quote found in source</span>
      </figcaption>
    </figure>
  );
}

function Citations({ citations }) {
  const count = citations.length;
  return (
    <details className="mt-3 group">
      <summary className="cursor-pointer select-none text-sm font-medium text-brand-700">
        {count} checked {count === 1 ? 'quote' : 'quotes'}
      </summary>
      <div className="mt-2 space-y-2">
        {citations.map((c) => (
          <Citation key={`${c.noteId}-${c.url}`} citation={c} />
        ))}
      </div>
    </details>
  );
}

function ConfidenceBadge({ level }) {
  const info = confidenceInfo(level);
  return (
    <Badge className={info.classes} title={info.hint}>
      {info.label}
    </Badge>
  );
}

function Claim({ claim, emphasis = false }) {
  return (
    <Card className={`p-5 ${emphasis ? 'bg-brand-50 ring-brand-200' : ''}`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <p className={`${emphasis ? 'text-lg font-semibold text-brand-900' : 'text-base text-gray-900'}`}>{claim.text}</p>
        <ConfidenceBadge level={claim.confidence} />
      </div>
      <Citations citations={claim.citations} />
    </Card>
  );
}

function ShareButton({ id }) {
  const [state, setState] = useState('idle');
  const link = `${window.location.origin}/r/${id}`;

  async function copy() {
    try {
      await navigator.clipboard.writeText(link);
      setState('copied');
    } catch {
      setState('failed');
    }
  }

  return (
    <div className="flex flex-wrap items-center gap-3">
      <Button variant="secondary" onClick={copy}>
        {state === 'copied' ? 'Link copied' : 'Copy share link'}
      </Button>
      {state === 'failed' && <span className="break-all text-xs text-gray-600">Copy this link: {link}</span>}
    </div>
  );
}

export default function ReportView({ report }) {
  const { stats } = report;
  return (
    <article className="space-y-6 animate-fade-in">
      <header className="space-y-3">
        <h2 className="text-2xl font-bold tracking-tight text-brand-900">{report.title}</h2>
        <p className="text-sm text-gray-600">
          <span className="font-medium">Question:</span> {report.question}
          {formatDate(report.createdAt) && <span className="text-gray-400"> · {formatDate(report.createdAt)}</span>}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          <Badge className="bg-emerald-50 text-emerald-800 ring-emerald-600/20">
            {stats.claimsVerified} of {stats.claimsProposed} claims verified ({percent(stats.verifiedRate)})
          </Badge>
          <Badge className="bg-gray-100 text-gray-700 ring-gray-500/20">
            {stats.sources} {stats.sources === 1 ? 'source' : 'sources'}
          </Badge>
          <span className="text-xs text-gray-500">Claims whose quote could not be found in its source were removed.</span>
        </div>
        {report.saved ? <ShareButton id={report.id} /> : <p className="text-xs text-gray-500">This report could not be saved, so it has no share link.</p>}
      </header>

      {report.bottomLine && (
        <section aria-labelledby="bottom-line">
          <h3 id="bottom-line" className="mb-2 text-sm font-semibold uppercase tracking-wide text-gray-500">
            Bottom line
          </h3>
          <Claim claim={report.bottomLine} emphasis />
        </section>
      )}

      {report.claims.length > 0 && (
        <section aria-labelledby="findings" className="space-y-3">
          <h3 id="findings" className="text-sm font-semibold uppercase tracking-wide text-gray-500">
            Findings
          </h3>
          {report.claims.map((claim) => (
            <Claim key={claim.text} claim={claim} />
          ))}
        </section>
      )}

      {report.conflicts.length > 0 && (
        <section aria-labelledby="conflicts" className="space-y-3">
          <h3 id="conflicts" className="text-sm font-semibold uppercase tracking-wide text-amber-700">
            Sources disagree
          </h3>
          {report.conflicts.map((conflict) => (
            <Card key={conflict.description} className="bg-amber-50 p-5 ring-amber-200">
              <p className="text-base text-gray-900">{conflict.description}</p>
              <Citations citations={conflict.citations} />
            </Card>
          ))}
        </section>
      )}

      {report.sources.length > 0 && (
        <section aria-labelledby="sources">
          <h3 id="sources" className="mb-2 text-sm font-semibold uppercase tracking-wide text-gray-500">
            Sources used
          </h3>
          <ul className="space-y-1 text-sm">
            {report.sources.map((s) => (
              <li key={s.url} className="flex flex-wrap items-center gap-2">
                <Badge className="bg-white text-gray-700 ring-gray-300">{sourceLabel(s.source)}</Badge>
                {safeUrl(s.url) ? (
                  <a href={s.url} target="_blank" rel="noopener noreferrer" className="text-brand-700 hover:underline">
                    {s.title}
                  </a>
                ) : (
                  <span>{s.title}</span>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}

      {report.warnings.length > 0 && (
        <section aria-label="Warnings" className="rounded-xl bg-gray-100 p-4 text-xs text-gray-600">
          <p className="font-semibold">Notes about this report</p>
          <ul className="mt-1 list-disc pl-5">
            {report.warnings.map((w) => (
              <li key={w}>{w}</li>
            ))}
          </ul>
        </section>
      )}
    </article>
  );
}
