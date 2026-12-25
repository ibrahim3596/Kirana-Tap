import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Check, Clock, Copy, Mail, MapPin } from 'lucide-react';
import { SITE, type RoutePath } from '../config/site';

interface ContactSectionProps {
  onNavigate: (path: RoutePath) => void;
}

const TOPICS = [
  'Prepaid UPI Pass / Payment',
  '58mm / 80mm Thermal Printer Setup',
  'Family Pro Multi-Phone Sync',
  'Account & General Help',
] as const;

export function ContactSection({ onNavigate }: ContactSectionProps) {
  const [copyEmailState, setCopyEmailState] = useState<'idle' | 'copied' | 'failed'>('idle');
  const [copyMsgState, setCopyMsgState] = useState<'idle' | 'copied' | 'failed'>('idle');
  const [shopName, setShopName] = useState('');
  const [topic, setTopic] = useState<string>(TOPICS[0]);
  const [paymentRef, setPaymentRef] = useState('');
  const [message, setMessage] = useState('');
  const [consentChecked, setConsentChecked] = useState(false);
  const [draftNotice, setDraftNotice] = useState<string | null>(null);
  const emailTimerRef = useRef<number | null>(null);
  const msgTimerRef = useRef<number | null>(null);

  useEffect(() => () => {
    if (emailTimerRef.current) window.clearTimeout(emailTimerRef.current);
    if (msgTimerRef.current) window.clearTimeout(msgTimerRef.current);
  }, []);

  const buildTicketText = () => {
    const subject = `[KiranaTap] ${topic}${shopName.trim() ? ` — ${shopName.trim()}` : ''}`;
    const bodyLines = [
      `Shop Name: ${shopName.trim() || 'Not specified'}`,
      `Topic: ${topic}`,
      paymentRef.trim() ? `Razorpay Payment ID / UPI Reference (UTR): ${paymentRef.trim()}` : null,
      '',
      message.trim() || 'Hi KiranaTap team,',
    ].filter((line): line is string => line !== null);
    return { subject, body: bodyLines.join('\n') };
  };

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

  const handleCopyMessage = async () => {
    const { subject, body } = buildTicketText();
    try {
      await navigator.clipboard.writeText(`To: ${SITE.supportEmail}\nSubject: ${subject}\n\n${body}`);
      setCopyMsgState('copied');
      if (msgTimerRef.current) window.clearTimeout(msgTimerRef.current);
      msgTimerRef.current = window.setTimeout(() => setCopyMsgState('idle'), 2500);
    } catch {
      setCopyMsgState('failed');
    }
  };

  const handleOpenEmailDraft = (e: FormEvent) => {
    e.preventDefault();
    const { subject, body } = buildTicketText();
    const mailtoUrl = `mailto:${SITE.supportEmail}?subject=${encodeURIComponent(
      subject
    )}&body=${encodeURIComponent(body)}`;

    window.location.href = mailtoUrl;
    setDraftNotice(
      `If your email app didn't open automatically, click "Copy message" and send it to ${SITE.supportEmail}.`
    );
  };

  return (
    <section id="contact" className="border-t border-border bg-well/60 py-20 sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
        <div className="grid gap-10 lg:grid-cols-12 lg:items-start">
          {/* Left column: Direct KYC & Support Details */}
          <div className="lg:col-span-5">
            <h2 className="text-3xl font-extrabold tracking-tight text-ink sm:text-4xl">
              Direct shop &amp; billing support
            </h2>
            <p className="mt-3 text-base leading-relaxed text-muted">
              Reach us for printer pairing, pass activation, duplicate UPI refund requests, or
              account questions.
            </p>

            <div className="mt-6 rounded-card border border-border bg-surface p-5 shadow-card">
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
                    className="inline-flex min-h-[44px] shrink-0 items-center gap-1.5 rounded-lg border border-[#78716C] bg-canvas px-3 text-xs font-bold text-ink hover:border-emerald-deep hover:text-emerald-deep"
                  >
                    {copyEmailState === 'copied' ? (
                      <>
                        <Check className="h-3.5 w-3.5 text-emerald-deep" aria-hidden="true" />
                        Copied
                      </>
                    ) : (
                      <>
                        <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                        Copy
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
                  <MapPin
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <div>
                    <dt className="font-bold text-ink">Location</dt>
                    <dd className="mt-0.5 text-muted">{SITE.location}</dd>
                  </div>
                </div>

                <div className="flex items-start gap-3 border-t border-border pt-4">
                  <Clock
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <div>
                    <dt className="font-bold text-ink">Response Window</dt>
                    <dd className="mt-0.5 text-muted">{SITE.responseWindow}</dd>
                  </div>
                </div>
              </dl>

              <div className="mt-5 flex flex-wrap gap-x-4 gap-y-2 border-t border-border pt-4 text-xs font-semibold text-muted">
                {(
                  [
                    ['/privacy', 'Privacy Policy'],
                    ['/terms', 'Terms of Service'],
                    ['/refund', 'Refund & Cancellation'],
                    ['/delete-account', 'Account Deletion'],
                  ] as const
                ).map(([path, label]) => (
                  <a
                    key={path}
                    href={path}
                    onClick={(e) => {
                      e.preventDefault();
                      onNavigate(path);
                    }}
                    className="inline-flex min-h-[36px] items-center hover:text-emerald-deep hover:underline"
                  >
                    {label}
                  </a>
                ))}
              </div>
            </div>
          </div>

          {/* Right column: Honest Email Draft Helper */}
          <div className="lg:col-span-7">
            <form
              onSubmit={handleOpenEmailDraft}
              className="rounded-card border border-border bg-surface p-6 shadow-card sm:p-7"
            >
              <h3 className="text-lg font-extrabold text-ink">Prepare a support email</h3>
              <p className="mt-1 text-xs text-muted">
                Fill this in to pre-fill your email app—or copy the formatted message and send it
                to {SITE.supportEmail}.
              </p>

              <div className="mt-5 grid gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="contact-shop" className="block text-xs font-bold text-ink">
                    Shop name
                  </label>
                  <input
                    id="contact-shop"
                    type="text"
                    value={shopName}
                    onChange={(e) => setShopName(e.target.value)}
                    placeholder="e.g. Balaji Kirana Store"
                    className="mt-1.5 min-h-[44px] w-full rounded-field border border-[#78716C] bg-canvas px-3.5 text-sm text-ink placeholder:text-muted"
                  />
                </div>

                <div>
                  <label htmlFor="contact-topic" className="block text-xs font-bold text-ink">
                    Topic
                  </label>
                  <select
                    id="contact-topic"
                    value={topic}
                    onChange={(e) => setTopic(e.target.value)}
                    className="mt-1.5 min-h-[44px] w-full rounded-field border border-[#78716C] bg-canvas px-3.5 text-sm font-medium text-ink"
                  >
                    {TOPICS.map((t) => (
                      <option key={t} value={t}>
                        {t}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              {topic === TOPICS[0] && (
                <div className="mt-4">
                  <label htmlFor="contact-ref" className="block text-xs font-bold text-ink">
                    Razorpay Payment ID or 12-digit UPI Reference (UTR) — optional
                  </label>
                  <input
                    id="contact-ref"
                    type="text"
                    value={paymentRef}
                    onChange={(e) => setPaymentRef(e.target.value)}
                    placeholder="e.g. pay_Q8x... or 4356..."
                    className="mt-1.5 min-h-[44px] w-full rounded-field border border-[#78716C] bg-canvas px-3.5 font-mono text-sm text-ink placeholder:font-sans placeholder:text-muted"
                  />
                </div>
              )}

              <div className="mt-4">
                <label htmlFor="contact-message" className="block text-xs font-bold text-ink">
                  How can we help?
                </label>
                <textarea
                  id="contact-message"
                  rows={3}
                  required
                  value={message}
                  onChange={(e) => setMessage(e.target.value)}
                  placeholder="Describe your question, printer model, or pass issue..."
                  className="mt-1.5 w-full rounded-field border border-[#78716C] bg-canvas p-3.5 text-sm text-ink placeholder:text-muted"
                />
              </div>

              <div className="mt-4">
                <label className="flex cursor-pointer items-start gap-2.5 text-xs leading-relaxed text-muted">
                  <input
                    type="checkbox"
                    required
                    checked={consentChecked}
                    onChange={(e) => setConsentChecked(e.target.checked)}
                    className="mt-0.5 h-4 w-4 shrink-0 rounded border-[#78716C] text-emerald-deep focus:ring-emerald-deep"
                  />
                  <span>
                    I agree to the{' '}
                    <a
                      href="/privacy"
                      onClick={(e) => {
                        e.preventDefault();
                        onNavigate('/privacy');
                      }}
                      className="font-bold text-emerald-deep hover:underline"
                    >
                      Privacy Policy
                    </a>{' '}
                    and{' '}
                    <a
                      href="/terms"
                      onClick={(e) => {
                        e.preventDefault();
                        onNavigate('/terms');
                      }}
                      className="font-bold text-emerald-deep hover:underline"
                    >
                      Terms of Service
                    </a>
                    , and consent to KiranaTap using this enquiry to assist me.
                  </span>
                </label>
              </div>

              <div className="mt-5 flex flex-wrap items-center gap-3">
                <button
                  type="submit"
                  className="inline-flex min-h-[46px] items-center justify-center gap-2 rounded-full bg-emerald-deep px-6 text-sm font-bold text-white transition-colors hover:bg-emerald-hover"
                >
                  <Mail className="h-4 w-4" aria-hidden="true" />
                  Open email draft
                </button>
                <button
                  type="button"
                  onClick={handleCopyMessage}
                  className="inline-flex min-h-[46px] items-center justify-center gap-2 rounded-full border border-[#78716C] bg-canvas px-5 text-sm font-bold text-ink transition-colors hover:border-ink"
                >
                  {copyMsgState === 'copied' ? (
                    <>
                      <Check className="h-4 w-4 text-emerald-deep" aria-hidden="true" />
                      Message copied
                    </>
                  ) : (
                    <>
                      <Copy className="h-4 w-4" aria-hidden="true" />
                      Copy message
                    </>
                  )}
                </button>
              </div>

              {copyMsgState === 'failed' && (
                <p role="status" className="mt-3 text-xs font-semibold text-udhaar-ink">
                  Could not copy automatically — please email {SITE.supportEmail} directly.
                </p>
              )}

              {draftNotice && (
                <p
                  role="status"
                  className="mt-4 rounded-field bg-emerald-tint px-3.5 py-2.5 text-xs font-semibold text-emerald-ink"
                >
                  {draftNotice}
                </p>
              )}
            </form>
          </div>
        </div>
      </div>
    </section>
  );
}
