import { useCallback, useEffect, useState } from 'react';
import { Footer } from './components/Footer';
import { Header } from './components/Header';
import { ROUTE_META, type RoutePath } from './config/site';
import { HomePage } from './pages/HomePage';
import { LegalPage } from './pages/LegalPages';
import { ManagePlanPage } from './pages/ManagePlanPage';

const VALID_ROUTES = new Set<RoutePath>([
  '/',
  '/manage-plan',
  '/privacy',
  '/terms',
  '/refund',
  '/delete-account',
]);

function normalizePath(raw: string): RoutePath {
  const cleaned = raw.replace(/\/+$/, '') || '/';
  return VALID_ROUTES.has(cleaned as RoutePath) ? (cleaned as RoutePath) : '/';
}

function getInitialRoute(): RoutePath {
  if (typeof window === 'undefined') return '/';
  const hashRoute = window.location.hash.replace(/^#/, '');
  if (hashRoute.startsWith('/') && VALID_ROUTES.has(normalizePath(hashRoute))) {
    return normalizePath(hashRoute);
  }
  return normalizePath(window.location.pathname);
}

export function App() {
  const [route, setRoute] = useState<RoutePath>(getInitialRoute);

  useEffect(() => {
    const meta = ROUTE_META[route];
    document.title = meta.title;
    const url = route === '/' ? 'https://kiranatap.com/' : `https://kiranatap.com${route}`;

    const setMeta = (selector: string, content: string) => {
      const el = document.querySelector(selector);
      if (el) el.setAttribute('content', content);
    };

    setMeta('meta[name="description"]', meta.description);
    setMeta('meta[property="og:title"]', meta.title);
    setMeta('meta[property="og:description"]', meta.description);
    setMeta('meta[property="og:url"]', url);
    setMeta('meta[name="twitter:title"]', meta.title);
    setMeta('meta[name="twitter:description"]', meta.description);

    const canonical = document.querySelector('link[rel="canonical"]');
    if (canonical) canonical.setAttribute('href', url);
  }, [route]);

  useEffect(() => {
    const onPopState = () => {
      setRoute(getInitialRoute());
    };
    window.addEventListener('popstate', onPopState);
    window.addEventListener('hashchange', onPopState);
    return () => {
      window.removeEventListener('popstate', onPopState);
      window.removeEventListener('hashchange', onPopState);
    };
  }, []);

  const navigate = useCallback((path: RoutePath, hash?: string) => {
    setRoute(path);

    try {
      const targetUrl = hash ? `${path}#${hash}` : path;
      if (window.location.protocol === 'http:' || window.location.protocol === 'https:') {
        window.history.pushState({}, '', targetUrl);
      }
    } catch {
      // Sandboxed preview iframe: state-only navigation still works cleanly
    }

    if (hash) {
      window.requestAnimationFrame(() => {
        const el = document.getElementById(hash);
        if (el) {
          el.scrollIntoView({ behavior: 'smooth' });
        }
      });
    } else {
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }, []);

  return (
    <div className="flex min-h-screen flex-col bg-canvas text-ink">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-field focus:bg-emerald-deep focus:px-4 focus:py-2 focus:text-sm focus:font-bold focus:text-white"
      >
        Skip to content
      </a>

      <Header currentPath={route} onNavigate={navigate} />

      <main id="main-content" className="flex-1">
        {route === '/' ? (
          <HomePage onNavigate={navigate} />
        ) : route === '/manage-plan' ? (
          <ManagePlanPage onNavigate={navigate} />
        ) : (
          <LegalPage route={route} onNavigate={navigate} />
        )}
      </main>

      <Footer onNavigate={navigate} />
    </div>
  );
}

export default App;
