import { Link } from 'react-router-dom';

function Logo() {
  return (
    <Link to="/" className="flex items-center gap-2 rounded-lg" aria-label="CiteWise home">
      <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand text-lg font-extrabold text-white" aria-hidden="true">
        “
      </span>
      <span className="text-lg font-bold tracking-tight text-brand-900">CiteWise</span>
    </Link>
  );
}

export default function Layout({ children }) {
  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-gray-200 bg-white">
        <div className="mx-auto flex max-w-4xl items-center justify-between px-4 py-3">
          <Logo />
          <a
            href="https://github.com/Devisri4/citewise"
            target="_blank"
            rel="noopener noreferrer"
            className="rounded-lg text-sm font-medium text-gray-600 hover:text-brand"
          >
            GitHub
          </a>
        </div>
      </header>
      <main className="mx-auto w-full max-w-4xl flex-1 px-4 py-10">{children}</main>
      <footer className="border-t border-gray-200 bg-white">
        <p className="mx-auto max-w-4xl px-4 py-5 text-center text-xs text-gray-500">
          Built by Devi as a portfolio project. Every claim is checked against the real source text in Java, not by the AI.
        </p>
      </footer>
    </div>
  );
}
