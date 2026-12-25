import { useState } from 'react';
import { ArrowRight, Check, ShieldCheck } from 'lucide-react';
import {
  ALWAYS_FREE_ITEMS,
  PLAN_CATALOG,
  SITE,
  TIER_FEATURES,
  type BillingDuration,
  type RoutePath,
} from '../config/site';

interface PricingSectionProps {
  onNavigate: (path: RoutePath) => void;
}

export function PricingSection({ onNavigate }: PricingSectionProps) {
  const [duration, setDuration] = useState<BillingDuration>('annual');

  const soloPass = PLAN_CATALOG.find((p) => p.mode === 'solo' && p.duration === duration)!;
  const familyPass = PLAN_CATALOG.find((p) => p.mode === 'family' && p.duration === duration)!;

  return (
    <section id="pricing" className="border-t border-border bg-well/60 py-20 sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-6 md:flex-row md:items-end md:justify-between">
          <div className="max-w-2xl">
            <h2 className="text-3xl font-extrabold tracking-tight text-ink sm:text-4xl">
              Prepaid UPI passes. Zero AutoPay.
            </h2>
            <p className="mt-3 text-base leading-relaxed text-muted sm:text-lg">
              Start with a 15-day full Family Pro trial—no card or UPI required. Compare Solo Pro
              and Family Pro side by side, and buy or renew online anytime.
            </p>
          </div>

          {/* 1-Year vs 30-Day duration switcher */}
          <div
            role="group"
            aria-label="Pass duration"
            className="inline-flex self-start rounded-full border border-[#78716C] bg-surface p-1 shadow-sm"
          >
            <button
              type="button"
              aria-pressed={duration === 'annual'}
              onClick={() => setDuration('annual')}
              className={`min-h-[44px] rounded-full px-5 text-sm font-bold transition-colors ${
                duration === 'annual' ? 'bg-emerald-deep text-white' : 'text-muted hover:text-ink'
              }`}
            >
              1-Year Pass (Best value)
            </button>
            <button
              type="button"
              aria-pressed={duration === 'monthly'}
              onClick={() => setDuration('monthly')}
              className={`min-h-[44px] rounded-full px-5 text-sm font-bold transition-colors ${
                duration === 'monthly' ? 'bg-emerald-deep text-white' : 'text-muted hover:text-ink'
              }`}
            >
              30-Day Pass
            </button>
          </div>
        </div>

        {/* Side-by-side Solo Pro vs Family Pro cards */}
        <div className="mt-10 grid gap-6 lg:grid-cols-2">
          {[
            { pass: soloPass, features: TIER_FEATURES.solo, featured: false },
            { pass: familyPass, features: TIER_FEATURES.family, featured: true },
          ].map(({ pass, features, featured }) => (
            <div
              key={pass.code}
              className={`flex flex-col justify-between rounded-card p-6 sm:p-8 ${
                featured
                  ? 'border-2 border-emerald-deep bg-surface shadow-card'
                  : 'border border-border bg-surface'
              }`}
            >
              <div>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h3 className="text-2xl font-extrabold tracking-tight text-ink">
                      {pass.tierName}
                    </h3>
                    <p className="mt-0.5 text-xs font-bold text-muted">{pass.deviceSummary}</p>
                  </div>
                  {pass.savings && (
                    <span className="rounded-full bg-marigold-tint px-3 py-1 text-xs font-extrabold text-marigold-ink">
                      {pass.savings}
                    </span>
                  )}
                </div>

                <p className="mt-3 text-sm text-muted">{features.subtitle}</p>

                <div className="mt-6 flex items-baseline gap-2.5 border-y border-border py-5">
                  <span className="tnum text-4xl font-extrabold tracking-tight text-ink">
                    {pass.priceFormatted}
                  </span>
                  <span className="text-sm font-medium text-muted">
                    for {pass.durationDays} days
                  </span>
                  <span className="tnum ml-auto text-xs font-extrabold text-emerald-deep">
                    {pass.perDay}
                  </span>
                </div>

                <ul className="mt-6 space-y-3">
                  {features.items.map((item) => (
                    <li key={item} className="flex items-start gap-2.5 text-sm text-ink">
                      <Check
                        className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                        aria-hidden="true"
                      />
                      <span>{item}</span>
                    </li>
                  ))}
                </ul>
              </div>

              <div className="mt-8 flex flex-col gap-2.5 sm:flex-row">
                <a
                  href={SITE.playStoreUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`inline-flex min-h-[46px] flex-1 items-center justify-center rounded-full px-5 text-sm font-bold transition-colors ${
                    featured
                      ? 'bg-emerald-deep text-white hover:bg-emerald-hover'
                      : 'border border-[#78716C] bg-canvas text-ink hover:border-ink'
                  }`}
                >
                  Start 15-day free trial
                </a>
                <a
                  href="/manage-plan"
                  onClick={(e) => {
                    e.preventDefault();
                    onNavigate('/manage-plan');
                  }}
                  className="inline-flex min-h-[46px] items-center justify-center gap-1.5 rounded-full border border-emerald-deep bg-emerald-tint/60 px-5 text-sm font-bold text-emerald-ink transition-colors hover:bg-emerald-tint"
                >
                  Buy / Renew online
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </a>
              </div>
            </div>
          ))}
        </div>

        {/* Clean one-line stacking guarantee */}
        <p className="mt-4 flex flex-wrap items-center justify-center gap-2 text-center text-xs font-semibold text-muted">
          <ShieldCheck className="h-4 w-4 text-emerald-deep" aria-hidden="true" />
          <span>
            One-time Razorpay UPI checkout—renew early anytime and remaining pass days stack onto
            your expiry date automatically.
          </span>
        </p>

        {/* 3-Stage Trial → Grace → Free Forever Timeline */}
        <div className="mt-8 rounded-card border border-border bg-surface p-6 sm:p-8">
          <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
            <div>
              <h3 className="text-xl font-extrabold tracking-tight text-ink">
                Your shop data is never locked behind a paywall
              </h3>
              <p className="mt-1 text-sm text-muted">
                Here is exactly what happens from day one—with zero surprise charges.
              </p>
            </div>
            <span className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-deep">
              <ShieldCheck className="h-4 w-4" aria-hidden="true" />
              No automatic bank debit (AutoPay)
            </span>
          </div>

          <div className="mt-6 grid gap-4 md:grid-cols-3">
            <div className="rounded-field border border-emerald-deep/25 bg-emerald-tint/60 p-4">
              <p className="tnum text-xs font-extrabold text-emerald-ink">Days 1 to 15</p>
              <p className="mt-1 text-sm font-extrabold text-ink">Full Family Pro Trial</p>
              <p className="mt-1.5 text-xs leading-relaxed text-muted">
                Every feature unlocked—unlimited bills, Smart Scan, thermal print, WhatsApp PDF,
                reports, and multi-phone team sync. No card required.
              </p>
            </div>

            <div className="rounded-field border border-marigold/30 bg-marigold-tint/70 p-4">
              <p className="tnum text-xs font-extrabold text-marigold-ink">Days 16 to 22</p>
              <p className="mt-1 text-sm font-extrabold text-ink">7-Day Grace Period</p>
              <p className="mt-1.5 text-xs leading-relaxed text-muted">
                Unlimited billing, Smart Scan, and Bluetooth thermal printing stay active so your
                counter never stops. Multi-phone sync, CSV exports, and analytics pause.
              </p>
            </div>

            <div className="rounded-field border border-border bg-canvas p-4">
              <p className="tnum text-xs font-extrabold text-ink">Day 23 onward</p>
              <p className="mt-1 text-sm font-extrabold text-ink">Always Free Tier</p>
              <p className="mt-1.5 text-xs leading-relaxed text-muted">
                Keep 15 bills/day (midnight reset), full access to all past bills and stock, Udhaar
                khata collection, plain-text WhatsApp receipts, and encrypted on-device exports.
              </p>
            </div>
          </div>

          <ul className="mt-6 grid gap-2.5 border-t border-border pt-5 sm:grid-cols-2">
            {ALWAYS_FREE_ITEMS.map((item) => (
              <li key={item} className="flex items-start gap-2 text-xs font-semibold text-ink">
                <Check
                  className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-deep"
                  aria-hidden="true"
                />
                <span>{item}</span>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  );
}
