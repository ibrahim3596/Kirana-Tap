import { SITE, type RoutePath } from '../config/site';
import { KiranaTapMark } from './KiranaTapMark';

interface FooterProps {
  onNavigate: (path: RoutePath, hash?: string) => void;
}

export function Footer({ onNavigate }: FooterProps) {
  const handleRoute = (path: RoutePath, hash?: string) => (e: React.MouseEvent) => {
    e.preventDefault();
    onNavigate(path, hash);
  };

  return (
    <footer className="border-t border-border bg-surface">
      <div className="mx-auto max-w-6xl px-4 py-12 sm:px-6 lg:px-8">
        <div className="grid gap-10 md:grid-cols-12">
          <div className="md:col-span-5">
            <a
              href="/"
              onClick={handleRoute('/')}
              className="inline-flex min-h-[44px] items-center gap-2.5 text-ink"
            >
              <KiranaTapMark size={28} />
              <span className="text-base font-extrabold tracking-tight">{SITE.name}</span>
            </a>
            <p className="mt-2 max-w-sm text-sm leading-relaxed text-muted">
              {SITE.tagline} Built for Android counters that stay fast even when shop internet
              drops.
            </p>
            <p className="mt-4 text-xs font-medium text-muted">
              Android app ID:{' '}
              <code className="rounded bg-well px-1.5 py-0.5 text-ink">{SITE.packageId}</code>
            </p>
          </div>

          <div className="md:col-span-2">
            <h2 className="text-xs font-bold uppercase tracking-wider text-ink">Product</h2>
            <ul className="mt-3 space-y-2.5 text-sm text-muted">
              <li>
                <a href="/about" onClick={handleRoute('/about')} className="hover:text-ink">
                  About KiranaTap
                </a>
              </li>
              <li>
                <a href="/#features" onClick={handleRoute('/', 'features')} className="hover:text-ink">
                  How it works
                </a>
              </li>
              <li>
                <a href="/#pricing" onClick={handleRoute('/', 'pricing')} className="hover:text-ink">
                  Pricing
                </a>
              </li>
              <li>
                <a
                  href="/manage-plan"
                  onClick={handleRoute('/manage-plan')}
                  className="font-semibold text-emerald-deep hover:underline"
                >
                  Manage / Renew pass
                </a>
              </li>
              <li>
                <a href="/#faq" onClick={handleRoute('/', 'faq')} className="hover:text-ink">
                  FAQ
                </a>
              </li>
              <li>
                <a
                  href={SITE.playStoreUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="hover:text-ink"
                >
                  Google Play
                </a>
              </li>
            </ul>
          </div>

          <div className="md:col-span-2">
            <h2 className="text-xs font-bold uppercase tracking-wider text-ink">Policies</h2>
            <ul className="mt-3 space-y-2.5 text-sm text-muted">
              <li>
                <a href="/privacy" onClick={handleRoute('/privacy')} className="hover:text-ink">
                  Privacy Policy
                </a>
              </li>
              <li>
                <a href="/terms" onClick={handleRoute('/terms')} className="hover:text-ink">
                  Terms of Service
                </a>
              </li>
              <li>
                <a href="/refund" onClick={handleRoute('/refund')} className="hover:text-ink">
                  Refund &amp; Cancellation
                </a>
              </li>
              <li>
                <a
                  href="/delete-account"
                  onClick={handleRoute('/delete-account')}
                  className="hover:text-ink"
                >
                  Account Deletion
                </a>
              </li>
            </ul>
          </div>

          <div className="md:col-span-3">
            <h2 className="text-xs font-bold uppercase tracking-wider text-ink">Support</h2>
            <ul className="mt-3 space-y-2.5 text-sm text-muted">
              <li>
                <a
                  href={`mailto:${SITE.supportEmail}`}
                  className="font-semibold text-emerald-deep hover:underline"
                >
                  {SITE.supportEmail}
                </a>
              </li>
              <li>{SITE.location}</li>
              <li>{SITE.responseWindow}</li>
            </ul>
          </div>
        </div>

        <div className="mt-10 flex flex-col gap-2 border-t border-border pt-6 text-xs text-muted sm:flex-row sm:items-center sm:justify-between">
          <p>
            © {new Date().getFullYear()} {SITE.name}. All rights reserved.
          </p>
          <p>Prepaid UPI passes processed via Razorpay. Zero AutoPay mandates.</p>
        </div>
      </div>
    </footer>
  );
}
