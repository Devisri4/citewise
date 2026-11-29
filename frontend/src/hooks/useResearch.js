import { useCallback, useEffect, useRef, useState } from 'react';
import { streamReport } from '../lib/api.js';

const IDLE = { phase: 'idle', steps: [], report: null, error: null };

/** Runs one research at a time and keeps what the page needs: phase, progress steps, report, error. */
export function useResearch() {
  const [state, setState] = useState(IDLE);
  const closeRef = useRef(null);

  const stop = useCallback(() => {
    if (closeRef.current) {
      closeRef.current();
      closeRef.current = null;
    }
  }, []);

  const start = useCallback(
    (question) => {
      stop();
      setState({ phase: 'running', steps: [], report: null, error: null });
      closeRef.current = streamReport(question, {
        onProgress: (step) => setState((s) => ({ ...s, steps: [...s.steps, step] })),
        onReport: (report) => setState((s) => ({ ...s, phase: 'done', report })),
        onFailure: (error) => setState((s) => ({ ...s, phase: 'failed', error })),
      });
    },
    [stop],
  );

  const reset = useCallback(() => {
    stop();
    setState(IDLE);
  }, [stop]);

  useEffect(() => stop, [stop]);

  return { ...state, start, reset };
}
