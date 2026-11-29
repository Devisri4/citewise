const SOURCE_LABELS = {
  wikipedia: 'Wikipedia',
  arxiv: 'arXiv',
  openalex: 'OpenAlex',
  hackernews: 'Hacker News',
  github: 'GitHub',
  stackexchange: 'Stack Overflow',
};

export function sourceLabel(name) {
  return SOURCE_LABELS[name] || name;
}

export const CONFIDENCE = {
  HIGH: {
    label: 'High confidence',
    hint: 'Backed by quotes from two or more kinds of source.',
    classes: 'bg-emerald-50 text-emerald-800 ring-emerald-600/20',
  },
  MEDIUM: {
    label: 'Medium confidence',
    hint: 'Backed by two or more different pages of the same kind of source.',
    classes: 'bg-amber-50 text-amber-800 ring-amber-600/20',
  },
  LOW: {
    label: 'Single source',
    hint: 'Backed by one page only. Treat it with care.',
    classes: 'bg-gray-100 text-gray-700 ring-gray-500/20',
  },
};

export function confidenceInfo(level) {
  return CONFIDENCE[level] || CONFIDENCE.LOW;
}

/** Only real web links are ever turned into <a href>; anything else is shown as plain text. */
export function safeUrl(url) {
  return typeof url === 'string' && /^https:\/\//i.test(url) ? url : null;
}

export function percent(rate) {
  return `${Math.round((rate || 0) * 100)}%`;
}

export function formatDate(iso) {
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? ''
    : date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
}
