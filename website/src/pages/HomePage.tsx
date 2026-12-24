import { ArrowDown, Smartphone } from 'lucide-react';
import { SITE, type RoutePath } from '../config/site';
import { ContactSection } from '../components/ContactSection';
import { CounterEditorialBand } from '../components/CounterEditorialBand';
import { CounterPhoneDemo } from '../components/CounterPhoneDemo';
import { FaqSection } from '../components/FaqSection';
import { PricingSection } from '../components/PricingSection';
import { WorkflowShowcase } from '../components/WorkflowShowcase';

interface HomePageProps {
  onNavigate: (path: RoutePath, hash?: string) => void;
}

export function HomePage({ onNavigate }: HomePageProps) {
  return (
    <>
      <section className="counter-surface py-12 sm:py-16 lg:py-20">
        <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
          <div className="grid items-center gap-12 lg:grid-cols-12 lg:gap-10">
            <div className="lg:col-span-6">
              <h1 className="text-balance text-4xl font-extrabold leading-[1.08] tracking-[-0.03em] text-ink sm:text-5xl lg:text-[54px]">
                Fast counter billing and khata for Indian kirana shops.
              </h1>

              <p className="mt-5 max-w-xl text-base leading-relaxed text-muted sm:text-lg">
                Bill packaged and loose items offline on Android, scan barcodes with your phone
                camera, collect customer Udhaar, and print 58mm or 80mm thermal receipts—backed by
                simple prepaid UPI passes with zero AutoPay.
              </p>

              <div className="mt-8 flex flex-wrap items-center gap-3">
                <a
                  href={SITE.playStoreUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex min-h-[48px] items-center justify-center gap-2 rounded-full bg-emerald-deep px-6 text-sm font-bold text-white shadow-card transition-colors hover:bg-emerald-hover"
                >
                  <Smartphone className="h-4 w-4" aria-hidden="true" />
                  Get KiranaTap on Google Play
                </a>
                <a
                  href="/#pricing"
                  onClick={(e) => {
                    e.preventDefault();
                    onNavigate('/', 'pricing');
                  }}
                  className="inline-flex min-h-[48px] items-center justify-center gap-1.5 rounded-full border border-[#78716C] bg-surface px-5 text-sm font-bold text-ink transition-colors hover:border-ink"
                >
                  See UPI passes
                  <ArrowDown className="h-4 w-4 text-muted" aria-hidden="true" />
                </a>
              </div>

              <dl className="mt-9 grid grid-cols-3 gap-4 border-t border-border pt-6">
                <div>
                  <dt className="text-xs font-semibold text-muted">Platform</dt>
                  <dd className="tnum mt-0.5 text-sm font-extrabold text-ink">Android 8.0+</dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold text-muted">Printers</dt>
                  <dd className="tnum mt-0.5 text-sm font-extrabold text-ink">58mm &amp; 80mm BT</dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold text-muted">After trial</dt>
                  <dd className="tnum mt-0.5 text-sm font-extrabold text-ink">15 bills/day free</dd>
                </div>
              </dl>
            </div>

            <div className="lg:col-span-6">
              <CounterPhoneDemo />
            </div>
          </div>
        </div>
      </section>

      <CounterEditorialBand />
      <WorkflowShowcase />
      <PricingSection onNavigate={onNavigate} />
      <FaqSection />
      <ContactSection onNavigate={onNavigate} />
    </>
  );
}
