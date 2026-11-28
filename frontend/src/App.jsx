import { useEffect, useState } from 'react';

// Step 1 skeleton: proves the page can reach the backend. The real UI comes in step 7.
export default function App() {
  const [status, setStatus] = useState('checking');

  useEffect(() => {
    fetch('/api/info')
      .then((res) => (res.ok ? res.json() : Promise.reject(new Error('bad status'))))
      .then((data) => setStatus(data.status))
      .catch(() => setStatus('offline'));
  }, []);

  return (
    <main style={{ fontFamily: 'system-ui, sans-serif', maxWidth: 640, margin: '4rem auto', padding: '0 1rem' }}>
      <h1>CiteWise</h1>
      <p>Research reports where every claim is backed by a verified quote.</p>
      <p data-testid="backend-status">Backend: {status}</p>
    </main>
  );
}
