import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import ReportView from '../components/ReportView.jsx';
import { Card, ErrorNotice, Spinner } from '../components/ui.jsx';
import { fetchReport } from '../lib/api.js';

/** A saved report opened from a share link (/r/:id). */
export default function ReportPage() {
  const { id } = useParams();
  const [state, setState] = useState({ status: 'loading', report: null, error: null });

  useEffect(() => {
    let cancelled = false;
    setState({ status: 'loading', report: null, error: null });
    fetchReport(id)
      .then((report) => !cancelled && setState({ status: 'ready', report, error: null }))
      .catch((e) => !cancelled && setState({ status: 'error', report: null, error: e.message }));
    return () => {
      cancelled = true;
    };
  }, [id]);

  return (
    <div className="space-y-6">
      <Link to="/" className="inline-block rounded-lg text-sm font-medium text-brand-700 hover:underline">
        ← Ask your own question
      </Link>
      {state.status === 'loading' && (
        <Card className="flex items-center gap-3 p-5 text-sm text-gray-600" role="status">
          <Spinner /> Loading report… (the free server may take a few seconds to wake up)
        </Card>
      )}
      {state.status === 'error' && <ErrorNotice>{state.error}</ErrorNotice>}
      {state.status === 'ready' && <ReportView report={state.report} />}
    </div>
  );
}
