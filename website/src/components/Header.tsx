import { useEffect, useState } from 'react';
import { Menu, X } from 'lucide-react';
import { SITE, type RoutePath } from '../config/site';
import { KiranaTapMark } from './KiranaTapMark';

interface HeaderProps {
  currentPath: RoutePath;
  onNavigate: (path: RoutePath, hash?: string) => void;
}

const SECTION_LINKS = [
  { label: 'How it works', hash: 'features' },
  { label: 'Pricing', hash: 'pricing' },
  { label: 'FAQ', hash: 'faq' },
  { label: 'Contact', hash: 'contact' },
] as const;

export function Header({ currentPath, onNavigate }: HeaderProps) {
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    if (!menuOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMenuOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [menuOpen]);

  const handleSectionClick = (hash: string) => {
    setMenuOpen(false);
    onNavigate('/', hash);
  };

  return (
    <header className="sticky top-0 z-40 border-b border-border bg-canvas/95 backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <a
          href="/"
          onClick={(e) => {
            e.preventDefault();
            setMenuOpen(false);
            onNavigate('/');
          }}
          className="inline-flex min-h-[44px] items-center gap-2.5 text-ink transition-opacity hover:opacity-90"
          aria-label="KiranaTap home"
        >
          <KiranaTapMark size={32} />
          <span className="text-[17px] font-extrabold tracking-tight text-ink">{SITE.name}</span>
        </a>

        <nav aria-label="Primary navigation" className="hidden items-center gap-1 md:flex">
          {SECTION_LINKS.map((item) => (
            <a
              key={item.hash}
              href={`/#${item.hash}`}
              onClick={(e) => {
                e.preventDefault();
                handleSectionClick(item.hash);
              }}
              className="inline-flex min-h-[44px] items-center rounded-field px-3.5 text-sm font-semibold text-muted transition-colors hover:bg-well hover:text-ink"
            >
              {item.label}
            </a>
          ))}
          <a
            href="/about"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/about');
            }}
            aria-current={currentPath === '/about' ? 'page' : undefined}
            className={`inline-flex min-h-[44px] items-center rounded-field px-3.5 text-sm font-semibold transition-colors ${
              currentPath === '/about'
                ? 'bg-well text-ink'
                : 'text-muted hover:bg-well hover:text-ink'
            }`}
          >
            About
          </a>
          <a
            href="/manage-plan"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/manage-plan');
            }}
            aria-current={currentPath === '/manage-plan' ? 'page' : undefined}
            className={`inline-flex min-h-[44px] items-center rounded-field px-3.5 text-sm font-bold transition-colors ${
              currentPath === '/manage-plan'
                ? 'bg-emerald-tint text-emerald-ink'
                : 'text-emerald-deep hover:bg-emerald-tint/70'
            }`}
          >
            Manage plan
          </a>
        </nav>

        <div className="hidden items-center gap-2.5 md:flex">
          <a
            href={SITE.playStoreUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex min-h-[44px] items-center justify-center rounded-full bg-emerald-deep px-5 text-sm font-bold text-white transition-colors hover:bg-emerald-hover"
          >
            Get on Google Play
          </a>
        </div>

        <button
          type="button"
          onClick={() => setMenuOpen((prev) => !prev)}
          aria-expanded={menuOpen}
          aria-controls="mobile-nav-menu"
          aria-label={menuOpen ? 'Close navigation menu' : 'Open navigation menu'}
          className="inline-flex h-11 w-11 items-center justify-center rounded-field border border-outline bg-surface text-ink transition-colors hover:bg-well md:hidden"
        >
          {menuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
      </div>

      {menuOpen && (
        <div
          id="mobile-nav-menu"
          className="border-t border-border bg-surface px-4 pb-5 pt-3 shadow-card md:hidden"
        >
          <nav aria-label="Mobile navigation" className="flex flex-col gap-1">
            {currentPath !== '/' && (
              <a
                href="/"
                onClick={(e) => {
                  e.preventDefault();
                  setMenuOpen(false);
                  onNavigate('/');
                }}
                className="flex min-h-[44px] items-center rounded-field px-3 text-[15px] font-bold text-emerald-deep hover:bg-well"
              >
                Back to home
              </a>
            )}
            {SECTION_LINKS.map((item) => (
              <a
                key={item.hash}
                href={`/#${item.hash}`}
                onClick={(e) => {
                  e.preventDefault();
                  handleSectionClick(item.hash);
                }}
                className="flex min-h-[44px] items-center rounded-field px-3 text-[15px] font-semibold text-ink hover:bg-well"
              >
                {item.label}
              </a>
            ))}
            <a
              href="/about"
              aria-current={currentPath === '/about' ? 'page' : undefined}
              onClick={(e) => {
                e.preventDefault();
                setMenuOpen(false);
                onNavigate('/about');
              }}
              className="flex min-h-[44px] items-center rounded-field px-3 text-[15px] font-semibold text-ink hover:bg-well"
            >
              About
            </a>
            <a
              href="/manage-plan"
              aria-current={currentPath === '/manage-plan' ? 'page' : undefined}
              onClick={(e) => {
                e.preventDefault();
                setMenuOpen(false);
                onNavigate('/manage-plan');
              }}
              className="flex min-h-[44px] items-center rounded-field bg-emerald-tint/60 px-3 text-[15px] font-bold text-emerald-ink hover:bg-emerald-tint"
            >
              Manage / Renew pass
            </a>
            <a
              href={SITE.playStoreUrl}
              target="_blank"
              rel="noopener noreferrer"
              onClick={() => setMenuOpen(false)}
              className="mt-2 inline-flex min-h-[46px] items-center justify-center rounded-full bg-emerald-deep px-5 text-sm font-bold text-white hover:bg-emerald-hover"
            >
              Get on Google Play
            </a>
          </nav>
        </div>
      )}
    </header>
  );
}
