import { ArrowLeft } from 'lucide-react';
import { SITE, type RoutePath } from '../config/site';

type LegalRoute = '/about' | '/privacy' | '/terms' | '/refund' | '/delete-account';

interface LegalPageProps {
  route: LegalRoute;
  onNavigate: (path: RoutePath) => void;
}

const LEGAL_TABS: { path: LegalRoute; label: string }[] = [
  { path: '/about', label: 'About KiranaTap' },
  { path: '/privacy', label: 'Privacy Policy' },
  { path: '/terms', label: 'Terms of Service' },
  { path: '/refund', label: 'Refund & Cancellation' },
  { path: '/delete-account', label: 'Account Deletion' },
];

export function LegalPage({ route, onNavigate }: LegalPageProps) {
  return (
    <article className="py-12 sm:py-16">
      <div className="mx-auto max-w-4xl px-4 sm:px-6 lg:px-8">
        <button
          type="button"
          onClick={() => onNavigate('/')}
          className="inline-flex min-h-[44px] items-center gap-1.5 text-sm font-bold text-emerald-deep hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to KiranaTap
        </button>

        {/* Policy switcher */}
        <nav
          aria-label="Legal policies"
          className="mt-4 flex flex-wrap gap-2 border-b border-border pb-4"
        >
          {LEGAL_TABS.map((tab) => {
            const active = tab.path === route;
            return (
              <a
                key={tab.path}
                href={tab.path}
                onClick={(e) => {
                  e.preventDefault();
                  onNavigate(tab.path);
                }}
                aria-current={active ? 'page' : undefined}
                className={`inline-flex min-h-[44px] items-center rounded-full px-4 text-xs font-bold transition-colors ${
                  active
                    ? 'bg-emerald-deep text-white'
                    : 'border border-outline bg-surface text-muted hover:text-ink'
                }`}
              >
                {tab.label}
              </a>
            );
          })}
        </nav>

        <div className="mt-8 rounded-card border border-border bg-surface p-6 shadow-card sm:p-10">
          {route === '/about' && <AboutContent onNavigate={onNavigate} />}
          {route === '/privacy' && <PrivacyContent onNavigate={onNavigate} />}
          {route === '/terms' && <TermsContent onNavigate={onNavigate} />}
          {route === '/refund' && <RefundContent />}
          {route === '/delete-account' && <DeleteAccountContent />}
        </div>
      </div>
    </article>
  );
}


function AboutContent({ onNavigate }: { onNavigate: (path: RoutePath) => void }) {
  return (
    <div className="space-y-6 text-sm leading-relaxed text-muted">
      <header className="border-b border-border pb-5">
        <h1 className="text-3xl font-extrabold tracking-tight text-ink">About KiranaTap</h1>
        <p className="mt-2 text-xs font-semibold text-muted">
          Based in {SITE.location}
        </p>
      </header>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">Built for Indian kirana counters</h2>
        <p>
          KiranaTap is an offline-first Android point-of-sale (POS), stock, and customer Udhaar
          khata application built specifically for neighbourhood kirana and retail shops across
          India. Shopkeepers can bill packaged and loose items in seconds even when shop internet
          drops, scan product barcodes with their phone camera, track customer credit balances, and
          print crisp 58mm or 80mm Bluetooth thermal receipts.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">What KiranaTap provides</h2>
        <ul className="list-disc space-y-1.5 pl-5">
          <li>
            <strong className="text-ink">Offline-first Android billing:</strong> Cash, UPI, and
            Udhaar bills are recorded directly on your counter phone with zero internet dependency.
          </li>
          <li>
            <strong className="text-ink">On-device camera Smart Scan:</strong> Rapid barcode and
            pack scanning built for busy morning and evening rushes.
          </li>
          <li>
            <strong className="text-ink">Thermal receipt printing &amp; WhatsApp bills:</strong>{' '}
            Standard 58mm/80mm Bluetooth thermal printers plus PDF/text WhatsApp receipts.
          </li>
          <li>
            <strong className="text-ink">Optional Family Pro multi-phone sync:</strong> Keep
            inventory, bills, and customer khata synchronized across family or counter staff phones.
          </li>
        </ul>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">Simple prepaid pricing, no AutoPay</h2>
        <p>
          Every new shop starts with a 15-day full Family Pro free trial (no card or UPI required),
          followed by a 7-day grace period and a permanent free tier of 15 bills per day. When you
          want unlimited billing or multi-phone team sync, you can purchase a one-time prepaid plan
          online (Solo Pro or Family Pro, 30-day or 1-year)—with no recurring AutoPay mandates.{' '}
          <a
            href="/pricing"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/pricing');
            }}
            className="font-bold text-emerald-deep hover:underline"
          >
            View full pricing
          </a>
          .
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">Contact &amp; support</h2>
        <p>
          KiranaTap is developed and operated from {SITE.location}. For setup assistance, thermal
          printer compatibility, or billing support, email{' '}
          <a
            href={`mailto:${SITE.supportEmail}`}
            className="font-bold text-emerald-deep hover:underline"
          >
            {SITE.supportEmail}
          </a>{' '}
          or visit our{' '}
          <a
            href="/contact"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/contact');
            }}
            className="font-bold text-emerald-deep hover:underline"
          >
            Contact page
          </a>
          .
        </p>
      </section>
    </div>
  );
}

function PrivacyContent({ onNavigate }: { onNavigate: (path: RoutePath) => void }) {
  return (
    <div className="space-y-6 text-sm leading-relaxed text-muted">
      <header className="border-b border-border pb-5">
        <h1 className="text-3xl font-extrabold tracking-tight text-ink">Privacy Policy</h1>
        <p className="mt-2 text-xs font-semibold text-muted">
          Effective: {SITE.effectiveDate} · Application: {SITE.fullTitle} ({SITE.packageId})
        </p>
      </header>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">1. Offline-first design &amp; data we store</h2>
        <p>
          KiranaTap is built to run locally on your Android device. Your shop catalog, bills, stock
          quantities, expenses, and customer khata records are stored in a local database directly
          on your phone.
        </p>
        <p>
          If you choose to sign in or enable Family Pro multi-phone sync, we process the following account
          and billing records via our app database (Supabase) so your authorized shop phones stay in
          sync:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-ink">
          <li>Account identifier (email address or Google Sign-In profile identifier)</li>
          <li>Shop profile, team membership, and invite codes you create</li>
          <li>Synced products, bills, customer khata balances, expenses, and pass status</li>
        </ul>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">2. Device permissions</h2>
        <ul className="list-disc space-y-1.5 pl-5 text-ink">
          <li>
            <strong>Camera:</strong> Used only when you open Smart Scan to read barcodes or capture
            item packaging on-device. Camera frames are not uploaded for advertising.
          </li>
          <li>
            <strong>Bluetooth:</strong> Used solely to connect and print receipts to paired 58mm or
            80mm thermal receipt printers.
          </li>
          <li>
            <strong>Notifications:</strong> Used for optional pass expiry reminders and sync status.
          </li>
        </ul>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">3. Payments &amp; Razorpay</h2>
        <p>
          Prepaid Solo Pro and Family Pro passes are processed as one-time UPI orders through
          Razorpay (in-app or via our website). KiranaTap does not collect or store your UPI PIN,
          bank credentials, or card numbers. We record only order IDs, payment confirmation status,
          pass tier, and expiry dates needed to unlock your pass and resolve billing support
          requests.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">4. Data sharing &amp; selling</h2>
        <p>
          We do not sell your shop data, customer khata lists, or contact details to third parties
          or advertisers. Data is processed only by core infrastructure providers required to run
          the app (Supabase for optional multi-phone billing sync and Razorpay for pass payments).
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">5. Data exports &amp; account deletion</h2>
        <p>
          You can export encrypted on-device files directly on your phone anytime. You can also
          permanently delete your KiranaTap account and sole-owner synced shop records directly inside the app.
          See full steps on our{' '}
          <a
            href="/delete-account"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/delete-account');
            }}
            className="font-bold text-emerald-deep hover:underline"
          >
            Account &amp; Data Deletion page
          </a>
          .
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">6. Cookies &amp; essential session data</h2>
        <p>
          KiranaTap does not run third-party advertising pixels, cross-site trackers, or marketing
          analytics cookies. This website uses only strictly essential session data required to
          keep you signed in on Manage Plan, remember that you dismissed the cookie notice, and
          complete secure online checkout.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">
          7. Indian law compliance (DPDP Act, 2023 &amp; IT Act, 2000)
        </h2>
        <p>
          We follow data minimization under India&apos;s Digital Personal Data Protection Act, 2023
          (DPDP Act) and Information Technology Act, 2000: we collect only the minimum account,
          shop-billing, and payment reference details needed to provide KiranaTap. You have the
          right to access, correct, export, or permanently erase your account data at any time via
          the app or our{' '}
          <a
            href="/delete-account"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/delete-account');
            }}
            className="font-bold text-emerald-deep hover:underline"
          >
            Account &amp; Data Deletion page
          </a>
          .
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">8. Grievance Officer &amp; contact</h2>
        <p>
          In accordance with the Information Technology Act, 2000 and applicable Indian rules, you
          may contact our Grievance Desk for any privacy, billing, or data-protection concern:
        </p>
        <div className="rounded-field border border-border bg-canvas p-4 text-xs text-ink">
          <dl className="grid gap-2 sm:grid-cols-2">
            <div>
              <dt className="font-bold text-muted">Grievance Officer</dt>
              <dd className="mt-0.5 font-semibold">{SITE.grievanceOfficer}</dd>
            </div>
            <div>
              <dt className="font-bold text-muted">Email</dt>
              <dd className="mt-0.5">
                <a
                  href={`mailto:${SITE.supportEmail}`}
                  className="font-bold text-emerald-deep hover:underline"
                >
                  {SITE.supportEmail}
                </a>
              </dd>
            </div>
            <div>
              <dt className="font-bold text-muted">Phone</dt>
              <dd className="mt-0.5 font-semibold">{SITE.supportPhone}</dd>
            </div>
            <div>
              <dt className="font-bold text-muted">Location &amp; hours</dt>
              <dd className="mt-0.5 font-semibold">
                {SITE.location} · {SITE.supportHours}
              </dd>
            </div>
          </dl>
          <p className="mt-3 text-muted">
            Response window: {SITE.responseWindow} (and within statutory timelines under Indian IT
            Rules).
          </p>
        </div>
      </section>
    </div>
  );
}

function TermsContent({ onNavigate }: { onNavigate: (path: RoutePath) => void }) {
  return (
    <div className="space-y-6 text-sm leading-relaxed text-muted">
      <header className="border-b border-border pb-5">
        <h1 className="text-3xl font-extrabold tracking-tight text-ink">Terms of Service</h1>
        <p className="mt-2 text-xs font-semibold text-muted">
          Effective: {SITE.effectiveDate} · Application: {SITE.fullTitle} ({SITE.packageId})
        </p>
      </header>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">1. Service scope</h2>
        <p>
          KiranaTap provides point-of-sale billing, inventory tracking, customer khata management,
          receipt printing, and optional multi-device team sync for retail shop owners on Android,
          along with online pass management on the KiranaTap website. By installing or using KiranaTap, you
          agree to these terms.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">2. Trial, grace period &amp; free tier</h2>
        <ul className="list-disc space-y-1.5 pl-5 text-ink">
          <li>
            <strong>15-Day Free Trial:</strong> New shops receive 15 days of full Family Pro access
            with no payment method required.
          </li>
          <li>
            <strong>7-Day Grace Period (Days 16–22):</strong> Unlimited billing, Smart Scan, and
            Bluetooth thermal printing remain active while multi-phone sync, family invites, CSV exports,
            WhatsApp PDF bills, and profit/expense analytics pause.
          </li>
          <li>
            <strong>Free Tier (Day 23+):</strong> Existing bills, stock, customer khata viewing,
            Udhaar collection, plain-text WhatsApp receipts, encrypted on-device exports, and up
            to 15 new bills per day (resetting at midnight) remain free forever.
          </li>
        </ul>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">3. Prepaid plans</h2>
        <p>
          Paid access is sold exclusively as one-time prepaid plans. There is no automatic bank
          debit (no UPI AutoPay mandate). Current plan prices:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-ink">
          <li>
            <strong>Solo Pro (1 phone):</strong> ₹99 for 30 days or ₹999 for 365 days.
          </li>
          <li>
            <strong>Family Pro (Multi-phone team sync):</strong> ₹199 for 30 days or ₹1,999 for
            365 days.
          </li>
        </ul>
        <p>
          Purchasing a plan before your active plan expires extends your expiry date by adding the
          new duration onto your remaining days. See our{' '}
          <a
            href="/refund"
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/refund');
            }}
            className="font-bold text-emerald-deep hover:underline"
          >
            Refund &amp; Cancellation Policy
          </a>{' '}
          for billing remedies.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">4. Shop records &amp; tax compliance</h2>
        <p>
          You own the business records you enter into KiranaTap. You are responsible for verifying
          item prices, GST/tax compliance applicable to your shop, and maintaining regular on-device exports
          of local device data.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">5. Governing law &amp; contact</h2>
        <p>
          These terms are governed by the laws of India, with jurisdiction in Hyderabad, Telangana.
          Questions may be sent to{' '}
          <a
            href={`mailto:${SITE.supportEmail}`}
            className="font-bold text-emerald-deep hover:underline"
          >
            {SITE.supportEmail}
          </a>
          .
        </p>
      </section>
    </div>
  );
}

function RefundContent() {
  return (
    <div className="space-y-6 text-sm leading-relaxed text-muted">
      <header className="border-b border-border pb-5">
        <h1 className="text-3xl font-extrabold tracking-tight text-ink">
          Refund &amp; Cancellation Policy
        </h1>
        <p className="mt-2 text-xs font-semibold text-muted">
          Effective: {SITE.effectiveDate} · One-Time Prepaid Plans
        </p>
      </header>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">1. Cancellation (No AutoPay)</h2>
        <p>
          KiranaTap does not use recurring subscriptions or automatic bank debits (UPI AutoPay
          mandates). Every Solo Pro or Family Pro plan is a one-time prepaid purchase for 30 days or
          365 days. You do not need to cancel anything to stop future charges—when your plan
          expires, you are never billed automatically and your shop safely moves to the free tier.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">2. Refund eligibility</h2>
        <p>
          Because KiranaTap provides a full 15-day free trial before any purchase is requested,
          activated prepaid plans are generally non-refundable once used. However, we issue a full
          refund in any of the following cases:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-ink">
          <li>Duplicate payment for the same plan or shop account (not subject to the 7-day limit)</li>
          <li>
            Amount was debited but the plan failed to activate and could not be credited after
            verification (not subject to the 7-day limit)
          </li>
          <li>Accidental purchase reported within 7 days with minimal or no Pro usage</li>
        </ul>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">3. How to request a refund</h2>
        <p>
          Email{' '}
          <a
            href={`mailto:${SITE.supportEmail}`}
            className="font-bold text-emerald-deep hover:underline"
          >
            {SITE.supportEmail}
          </a>{' '}
          with your registered email or shop name, payment date, and Razorpay Payment ID or 12-digit
          UPI reference number (UTR). Accidental-purchase requests must be submitted within 7 days
          of the transaction; duplicate-payment and failed-debit claims may be reported anytime. We
          respond within 24 to 48 business hours.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">4. Refund timeline</h2>
        <p>
          Approved refunds are processed back to the original UPI / payment source via Razorpay
          within 5 to 7 business days, subject to your bank&apos;s settlement schedule.
        </p>
      </section>
    </div>
  );
}

function DeleteAccountContent() {
  return (
    <div className="space-y-6 text-sm leading-relaxed text-muted">
      <header className="border-b border-border pb-5">
        <h1 className="text-3xl font-extrabold tracking-tight text-ink">
          Account &amp; Data Deletion
        </h1>
        <p className="mt-2 text-xs font-semibold text-muted">
          Application: {SITE.fullTitle} ({SITE.packageId})
        </p>
      </header>

      <section className="space-y-3">
        <h2 className="text-lg font-extrabold text-ink">1. Delete directly inside KiranaTap</h2>
        <p>You can permanently delete your KiranaTap account right from the Android app:</p>
        <ol className="list-decimal space-y-2 pl-5 font-medium text-ink">
          <li>Open KiranaTap and sign in to the account you want to delete.</li>
          <li>
            Go to <strong>Settings → Help &amp; Privacy → Account &amp; Data Deletion</strong>.
          </li>
          <li>
            Review the deletion summary, type{' '}
            <code className="rounded bg-well px-1.5 py-0.5 font-bold">DELETE</code>, and confirm.
          </li>
        </ol>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">2. What is permanently deleted</h2>
        <p>
          When you confirm deletion, our server immediately executes permanent removal of the
          following synced account records:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-ink">
          <li>Your authentication account and login credentials</li>
          <li>Your shop membership records and invite codes created by your account</li>
          <li>
            For shops where you are the sole member: the shop record and all associated synced billing data
            (products, bills, line items, customer khata, expenses, subscription pass records, and
            payment confirmation logs) are permanently deleted
          </li>
          <li>
            For shared Family Pro shops with other active members: your personal account and
            membership are removed, and shop ownership transfers to a remaining active shop member
            so the rest of the family does not lose counter data
          </li>
        </ul>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">3. Local data on your Android phone</h2>
        <p>
          Because KiranaTap is offline-first, bills and stock saved locally on your phone stay on
          your device until you clear app data in Android Settings or uninstall the app.
        </p>
      </section>

      <section className="space-y-2.5">
        <h2 className="text-lg font-extrabold text-ink">4. Request deletion without the app</h2>
        <p>
          If you no longer have access to the app, email{' '}
          <a
            href={`mailto:${SITE.supportEmail}?subject=KiranaTap%20Account%20Deletion%20Request`}
            className="font-bold text-emerald-deep hover:underline"
          >
            {SITE.supportEmail}
          </a>{' '}
          from your registered email address with the subject{' '}
          <strong>KiranaTap Account Deletion Request</strong>. We will verify ownership and
          complete deletion within 7 business days.
        </p>
      </section>
    </div>
  );
}
