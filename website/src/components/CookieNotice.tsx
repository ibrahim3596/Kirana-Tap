import { useEffect, useState } from 'react';
import { type RoutePath } from '../config/site';

interface CookieNoticeProps {
  onNavigate: (path: RoutePath) => void;
}

const COOKIE_NAME = 'kiranatap_cookie_ack';

function hasAckCookie(): boolean {
  if (typeof document === 'undefined') return true;
  return document.cookie.split(';').some((part) => part.trim().startsWith(`${COOKIE_NAME}=1`));
}

export function CookieNotice({ onNavigate }: CookieNoticeProps) {
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    if (!hasAckCookie()) {
      setVisible(true);
    }
  }, []);

  if (!visible) return null;

  const handleDismiss = () => {
    try {
      document.cookie = `${COOKIE_NAME}=1; max-age=31536000; path=/; SameSite=Lax`;
    } catch {
      // Ignore cookie write errors in restricted preview contexts
    }
    setVisible(false);
  };

  return (
    <aside
      aria-label="Cookie notice"
      className="fixed bottom-4 left-4 right-4 z-40 mx-auto max-w-2xl rounded-card border border-border bg-surface/95 p-4 shadow-card backdrop-blur-md sm:flex sm:items-center sm:justify-between sm:gap-4"
    >
      <p className="text-xs leading-relaxed text-muted">
        <strong className="font-bold text-ink">Essential cookies only.</strong> KiranaTap uses no
        ad trackers or third-party analytics—only essential session cookies for signing in and
        Razorpay UPI checkout.{' '}
        <a
          href="/privacy"
          onClick={(e) => {
            e.preventDefault();
            onNavigate('/privacy');
          }}
          className="font-bold text-emerald-deep hover:underline"
        >
          Privacy Policy
        </a>
      </p>
      <button
        type="button"
        onClick={handleDismiss}
        className="mt-3 inline-flex min-h-[40px] shrink-0 items-center justify-center rounded-full bg-emerald-deep px-5 text-xs font-bold text-white transition-colors hover:bg-emerald-hover sm:mt-0"
      >
        Got it
      </button>
    </aside>
  );
}
