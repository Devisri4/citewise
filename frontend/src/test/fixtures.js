const wiki = {
  noteId: 'N1',
  quote: 'Apache Kafka is a distributed event store and stream-processing platform',
  source: 'wikipedia',
  title: 'Apache Kafka',
  url: 'https://en.wikipedia.org/wiki/Apache_Kafka',
};
const hn1 = {
  noteId: 'N2',
  quote: 'Kafka needs a lot of operational care compared to RabbitMQ',
  source: 'hackernews',
  title: 'Comment on: Running Apache Kafka at Scale',
  url: 'https://news.ycombinator.com/item?id=1',
};
const hn2 = {
  noteId: 'N3',
  quote: 'operating it is easy with managed hosting',
  source: 'hackernews',
  title: 'Comment on: Kafka in production',
  url: 'https://news.ycombinator.com/item?id=2',
};

export function sampleReport(overrides = {}) {
  return {
    id: 'AbCd_fGh-JkL',
    question: 'Kafka vs RabbitMQ for event-driven systems?',
    title: 'Kafka or RabbitMQ',
    createdAt: '2026-03-04T05:06:07Z',
    bottomLine: { text: 'Kafka suits high-volume event streams.', confidence: 'HIGH', citations: [wiki, hn1] },
    claims: [
      { text: 'Kafka is a distributed event store.', confidence: 'LOW', citations: [wiki] },
      { text: 'Operating Kafka takes effort.', confidence: 'MEDIUM', citations: [hn1, hn2] },
    ],
    conflicts: [{ description: 'One comment finds Kafka hard to run, another finds it easy.', citations: [hn1, hn2] }],
    sources: [
      { source: 'wikipedia', title: 'Apache Kafka', url: wiki.url },
      { source: 'hackernews', title: hn1.title, url: hn1.url },
    ],
    stats: { claimsProposed: 4, claimsVerified: 3, verifiedRate: 0.75, notes: 3, sources: 2 },
    warnings: ['Could not read arxiv (it may be down or rate limited).'],
    saved: true,
    ...overrides,
  };
}
