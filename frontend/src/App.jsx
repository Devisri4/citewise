import { Link, Route, Routes } from 'react-router-dom';
import Layout from './components/Layout.jsx';
import Home from './pages/Home.jsx';
import ReportPage from './pages/ReportPage.jsx';

function NotFound() {
  return (
    <div className="space-y-3 text-center">
      <h1 className="text-2xl font-bold text-brand-900">Page not found</h1>
      <Link to="/" className="text-brand-700 hover:underline">
        Back to CiteWise
      </Link>
    </div>
  );
}

export default function App() {
  return (
    <Layout>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/r/:id" element={<ReportPage />} />
        <Route path="*" element={<NotFound />} />
      </Routes>
    </Layout>
  );
}
