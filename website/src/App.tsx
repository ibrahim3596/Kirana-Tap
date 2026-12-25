import { Suspense, lazy, useCallback, useEffect, useState } from 'react';
import { CookieNotice } from './components/CookieNotice';
import { Footer } from './components/Footer';
import { Header } from './components/Header';
import { ROUTE_META, SITE, type RoutePath } from './config/site';
import { HomePage } from './pages/HomePage';

const LegalPage = lazy(() =>
  import('./pages/LegalPages').then((m) => ({ default: m.LegalPage }))
);
const ManagePlanPage = lazy(() =>
  import('./pages/ManagePlanPage').then((m) => ({ default: m.ManagePlanPage }))
);

const VALID_ROUTES = new Set<RoutePath>([
  '/',
  '/about',
  '/pricing',
  '/contact',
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

function isHomeSectionRoute(route: RoutePath): route is '/' | '/pricing' | '/contact' {
  return route === '/' || route === '/pricing' || route === '/contact';
}

export function App() {
  const [route, setRoute] = useState<RoutePath>(getInitialRoute);

  useEffect(() => {
    const meta = ROUTE_META[route];
    document.title = meta.title;
    const base = SITE.siteUrl.replace(/\/+$/, '');
    const url = route === '/' ? `${base}/` : `${base}${route}`;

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

  // Scroll to section when landing on /pricing, /contact, or /#section directly
  useEffect(() => {
    if (route === '/pricing' || route === '/contact') {
      const targetId = route.slice(1);
      window.requestAnimationFrame(() => {
        document.getElementById(targetId)?.scrollIntoView({ behavior: 'smooth' });
      });
      return;
    }

    if (route === '/' && window.location.hash && !window.location.hash.startsWith('#/')) {
      const targetId = window.location.hash.slice(1);
      window.requestAnimationFrame(() => {
        document.getElementById(targetId)?.scrollIntoView({ behavior: 'smooth' });
      });
    }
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
    } else if (path !== '/pricing' && path !== '/contact') {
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
        {isHomeSectionRoute(route) ? (
          <HomePage onNavigate={navigate} />
        ) : (
          <Suspense
            fallback={
              <div
                aria-busy="true"
                aria-label="Loading page"
                className="mx-auto max-w-5xl animate-pulse space-y-4 px-4 py-14 sm:px-6 lg:px-8"
              >
                <div className="h-4 w-32 rounded bg-well" />
                <div className="h-9 w-72 rounded-md bg-well" />
                <div className="h-4 w-96 max-w-full rounded bg-well" />
                <div className="mt-6 h-64 rounded-card border border-border bg-surface" />
              </div>
            }
          >
            {route === '/manage-plan' ? (
              <ManagePlanPage onNavigate={navigate} />
            ) : (
              <LegalPage route={route} onNavigate={navigate} />
            )}
          </Suspense>
        )}
      </main>

      <Footer onNavigate={navigate} />
      <CookieNotice onNavigate={navigate} />
    </div>
  );
}

export default App;
