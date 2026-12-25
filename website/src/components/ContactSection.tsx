import { useEffect, useRef, useState } from 'react';
import { Check, Clock, Copy, Mail, MapPin, Phone } from 'lucide-react';
import { SITE, type RoutePath } from '../config/site';

interface ContactSectionProps {
  onNavigate?: (path: RoutePath) => void;
}

export function ContactSection(_props: ContactSectionProps) {
  const [copyEmailState, setCopyEmailState] = useState<'idle' | 'copied' | 'failed'>('idle');
  const emailTimerRef = useRef<number | null>(null);

  useEffect(
    () => () => {
      if (emailTimerRef.current) window.clearTimeout(emailTimerRef.current);
    },
    []
  );

  const handleCopyEmail = async () => {
    try {
      await navigator.clipboard.writeText(SITE.supportEmail);
      setCopyEmailState('copied');
      if (emailTimerRef.current) window.clearTimeout(emailTimerRef.current);
      emailTimerRef.current = window.setTimeout(() => setCopyEmailState('idle'), 2500);
    } catch {
      setCopyEmailState('failed');
    }
  };

  return (
    <section id="contact" className="border-t border-border bg-well/60 py-20 sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
        <div className="grid gap-10 lg:grid-cols-12 lg:items-start">
          <div className="lg:col-span-5">
            <h2 className="text-3xl font-extrabold tracking-tight text-ink sm:text-4xl">
              Direct shop &amp; billing support
            </h2>
            <p className="mt-3 text-base leading-relaxed text-muted">
              Reach us directly for Android setup, Bluetooth printer pairing, plan activation,
              refund requests, or account questions.
            </p>
            <a
              href={`mailto:${SITE.supportEmail}`}
              className="mt-6 inline-flex min-h-[46px] items-center justify-center gap-2 rounded-full bg-ink px-6 text-sm font-bold text-surface transition-colors hover:bg-[#2A3329]"
            >
              <Mail className="h-4 w-4" aria-hidden="true" />
              Email support
            </a>
          </div>

          <div className="lg:col-span-7">
            <div className="rounded-card border border-border bg-surface p-6 shadow-card sm:p-7">
              <dl className="space-y-4 text-sm">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-start gap-3">
                    <Mail
                      className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                      aria-hidden="true"
                    />
                    <div>
                      <dt className="font-bold text-ink">Support &amp; Billing Email</dt>
                      <dd className="mt-0.5">
                        <a
                          href={`mailto:${SITE.supportEmail}`}
                          className="font-semibold text-emerald-deep hover:underline"
                        >
                          {SITE.supportEmail}
                        </a>
                      </dd>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={handleCopyEmail}
                    aria-label="Copy support email address"
                    className="inline-flex min-h-[44px] shrink-0 items-center gap-1.5 rounded-lg border border-outline bg-canvas px-3 text-xs font-bold text-ink hover:border-emerald-deep hover:text-emerald-deep"
                  >
                    {copyEmailState === 'copied' ? (
                      <>
                        <Check className="h-3.5 w-3.5 text-emerald-deep" aria-hidden="true" />
                        Copied
                      </>
                    ) : (
                      <>
                        <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                        Copy email
                      </>
                    )}
                  </button>
                </div>

                {copyEmailState === 'failed' && (
                  <p role="status" className="text-xs font-semibold text-udhaar-ink">
                    Clipboard blocked by browser — select and copy {SITE.supportEmail} manually.
                  </p>
                )}

                <div className="flex items-start gap-3 border-t border-border pt-4">
                  <Phone
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <div>
                    <dt className="font-bold text-ink">Phone</dt>
                    <dd className="tnum mt-0.5 text-muted">{SITE.supportPhone}</dd>
                  </div>
                </div>

                <div className="flex items-start gap-3 border-t border-border pt-4">
                  <Clock
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <div>
                    <dt className="font-bold text-ink">Support Hours &amp; Response Time</dt>
                    <dd className="mt-0.5 text-muted">
                      {SITE.supportHours} · {SITE.responseWindow}
                    </dd>
                  </div>
                </div>

                <div className="flex items-start gap-3 border-t border-border pt-4">
                  <MapPin
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <div>
                    <dt className="font-bold text-ink">Location</dt>
                    <dd className="mt-0.5 text-muted">{SITE.location}</dd>
                  </div>
                </div>
              </dl>

              <p className="mt-5 border-t border-border pt-4 text-xs leading-relaxed text-muted">
                When emailing about a payment or refund, include your registered email address, shop
                name, payment date, and payment reference / UTR so we can help you faster.
              </p>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
