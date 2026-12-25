import fs from 'node:fs';
import path from 'node:path';

const distDir = path.resolve(process.cwd(), 'dist');
const baseHtml = fs.readFileSync(path.join(distDir, 'index.html'), 'utf-8');

const ROUTES = [
  {
    slug: 'about',
    title: 'About KiranaTap — Offline-First POS & Khata for Indian Kirana Shops',
    description:
      'Learn how KiranaTap helps Indian neighbourhood kirana shops bill faster offline, scan barcodes, print Bluetooth thermal receipts, and manage customer Udhaar khata.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>About KiranaTap (com.retailpos.app)</h1>
        <p>KiranaTap is an offline-first Android billing, stock, camera Smart Scan, Bluetooth thermal printing, and customer Udhaar khata application built for Indian kirana shops.</p>
        <p>Start with a 15-day free trial, followed by optional prepaid one-time UPI passes via Razorpay with zero AutoPay. Operated from Hyderabad, Telangana, India. Support: <a href="mailto:support@kiranatap.com">support@kiranatap.com</a>.</p>
      </main>`,
  },
  {
    slug: 'pricing',
    title: 'Pricing & Prepaid UPI Passes — KiranaTap',
    description:
      'Compare KiranaTap Solo Pro (₹99/30 days, ₹999/year) and Family Pro (₹199/30 days, ₹1,999/year) prepaid UPI passes with zero AutoPay.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>KiranaTap Prepaid UPI Pass Pricing</h1>
        <p>Start with a 15-day full Family Pro free trial (no card or UPI required), followed by a 7-day grace period and a permanent free tier (15 bills/day).</p>
        <ul>
          <li><strong>Solo Pro (1 phone):</strong> ₹99 for 30 days, or ₹999 for 1 year (365 days).</li>
          <li><strong>Family Pro (multi-phone team sync):</strong> ₹199 for 30 days, or ₹1,999 for 1 year (365 days).</li>
        </ul>
        <p>All passes are prepaid one-time UPI payments via Razorpay with zero AutoPay.</p>
      </main>`,
  },
  {
    slug: 'contact',
    title: 'Contact & Billing Support — KiranaTap',
    description:
      'Reach KiranaTap support for Android setup, thermal printer help, or Razorpay UPI pass billing queries.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>Contact KiranaTap Support</h1>
        <p>Email: <a href="mailto:support@kiranatap.com">support@kiranatap.com</a></p>
        <p>Location: Hyderabad, Telangana, India · Response time: Within 24 to 48 business hours.</p>
      </main>`,
  },
  {
    slug: 'manage-plan',
    title: 'Manage & Renew Pass — KiranaTap',
    description:
      'Sign in with your KiranaTap shop owner account to check your pass expiry, upgrade from Solo Pro to Family Pro, or renew early with prepaid Razorpay UPI.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>Manage &amp; Renew Your KiranaTap Pass</h1>
        <p>Enable JavaScript to sign in with your KiranaTap shop owner account and renew or upgrade your Solo Pro or Family Pro prepaid UPI pass via Razorpay.</p>
        <p>Support: <a href="mailto:support@kiranatap.com">support@kiranatap.com</a> · Hyderabad, Telangana, India.</p>
      </main>`,
  },
  {
    slug: 'privacy',
    title: 'Privacy Policy — KiranaTap',
    description:
      'How KiranaTap handles on-device shop data, optional multi-phone sync, Razorpay payments, and your deletion rights.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>Privacy Policy — KiranaTap (com.retailpos.app)</h1>
        <p>KiranaTap stores shop catalog, bills, stock, expenses, and customer khata locally on your Android device (SQLite). If you sign in or use Family Pro multi-phone sync, account identifiers and synced billing records are processed via Supabase.</p>
        <p>Camera is used solely for on-device Smart Scan barcode/item capture. Bluetooth is used solely for 58mm/80mm thermal receipt printing. Prepaid UPI passes are processed via Razorpay; KiranaTap never stores UPI PINs or bank credentials.</p>
        <p>We never sell shop or customer data. To delete your KiranaTap account, use KiranaTap &rarr; Settings &rarr; Help &amp; Privacy &rarr; Account &amp; Data Deletion, or visit <a href="/delete-account">/delete-account</a>. Contact: <a href="mailto:support@kiranatap.com">support@kiranatap.com</a> (Hyderabad, Telangana, India).</p>
      </main>`,
  },
  {
    slug: 'terms',
    title: 'Terms of Service — KiranaTap',
    description:
      'Terms governing use of the KiranaTap Android application, free trial, grace period, and prepaid UPI passes.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>Terms of Service — KiranaTap (com.retailpos.app)</h1>
        <p>New shops receive a 15-day full Family Pro free trial with no card required, followed by a 7-day grace period (days 16–22) where unlimited billing, Smart Scan, and thermal printing remain active, and a permanent free tier (day 23+) with 15 bills/day, full khata access, and encrypted on-device exports.</p>
        <p>Paid passes are prepaid one-time UPI orders via Razorpay with no AutoPay: Solo Pro (₹99/30 days, ₹999/365 days) and Family Pro (₹199/30 days, ₹1,999/365 days). Early renewals stack days onto your active expiry date. Governed by the laws of India (Hyderabad, Telangana). Contact: <a href="mailto:support@kiranatap.com">support@kiranatap.com</a>.</p>
      </main>`,
  },
  {
    slug: 'refund',
    title: 'Refund & Cancellation Policy — KiranaTap',
    description:
      'Prepaid one-time UPI pass cancellation, non-renewal, duplicate charge refunds, and billing support for KiranaTap.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>Refund &amp; Cancellation Policy — KiranaTap</h1>
        <p>KiranaTap uses prepaid one-time UPI passes with no recurring AutoPay mandate. No cancellation is required to stop future charges.</p>
        <p>Full refunds are issued for duplicate payments, debited UPI payments where the pass failed to activate, or accidental purchases reported within 7 days with minimal or no Pro usage. Email <a href="mailto:support@kiranatap.com">support@kiranatap.com</a> with your Razorpay Payment ID or 12-digit UPI UTR; approved refunds are processed to the original payment source within 5 to 7 business days.</p>
      </main>`,
  },
  {
    slug: 'delete-account',
    title: 'Account & Data Deletion — KiranaTap',
    description:
      'Step-by-step instructions to permanently delete your KiranaTap account and understand what data is removed.',
    noscriptHtml: `
      <main style="max-width:760px;margin:40px auto;padding:0 20px;font-family:system-ui,sans-serif;line-height:1.6;color:#14181F">
        <h1>Account &amp; Data Deletion — KiranaTap (com.retailpos.app)</h1>
        <p>In-app deletion: Open KiranaTap &rarr; Settings &rarr; Help &amp; Privacy &rarr; Account &amp; Data Deletion &rarr; type DELETE and confirm.</p>
        <p>This permanently deletes your authentication account, shop memberships, invite codes created by you, and—if you are the sole member—your shop and all synced billing records (products, bills, khata, expenses, subscription pass records, and payment logs). For shared Family Pro shops, ownership transfers to a remaining member. Local on-device data remains until you clear app data or uninstall.</p>
        <p>Without app access, email <a href="mailto:support@kiranatap.com">support@kiranatap.com</a> from your registered email address.</p>
      </main>`,
  },
];

function escapeHtmlAttr(value) {
  return value.replace(/&/g, '&amp;').replace(/"/g, '&quot;');
}

for (const route of ROUTES) {
  const url = `https://kiranatap.vercel.app/${route.slug}`;
  let html = baseHtml;

  html = html.replace(/<title>[\s\S]*?<\/title>/, `<title>${route.title}</title>`);
  html = html.replace(
    /<meta\s+name="description"\s+content="[^"]*"\s*\/>/,
    `<meta name="description" content="${escapeHtmlAttr(route.description)}" />`
  );
  html = html.replace(
    /<link\s+rel="canonical"\s+href="[^"]*"\s*\/>/,
    `<link rel="canonical" href="${url}" />`
  );
  html = html.replace(
    /<meta\s+property="og:title"\s+content="[^"]*"\s*\/>/,
    `<meta property="og:title" content="${escapeHtmlAttr(route.title)}" />`
  );
  html = html.replace(
    /<meta\s+property="og:description"\s+content="[^"]*"\s*\/>/,
    `<meta property="og:description" content="${escapeHtmlAttr(route.description)}" />`
  );
  html = html.replace(
    /<meta\s+property="og:url"\s+content="[^"]*"\s*\/>/,
    `<meta property="og:url" content="${url}" />`
  );
  html = html.replace(
    /<meta\s+name="twitter:title"\s+content="[^"]*"\s*\/>/,
    `<meta name="twitter:title" content="${escapeHtmlAttr(route.title)}" />`
  );
  html = html.replace(
    /<meta\s+name="twitter:description"\s+content="[^"]*"\s*\/>/,
    `<meta name="twitter:description" content="${escapeHtmlAttr(route.description)}" />`
  );
  // Strip homepage SoftwareApplication JSON-LD on non-homepage routes
  html = html.replace(/\s*<script type="application\/ld\+json">[\s\S]*?<\/script>/, '');
  html = html.replace(
    '<div id="root"></div>',
    `<div id="root"></div>\n    <noscript>${route.noscriptHtml}</noscript>`
  );

  const outDir = path.join(distDir, route.slug);
  fs.mkdirSync(outDir, { recursive: true });
  fs.writeFileSync(path.join(outDir, 'index.html'), html, 'utf-8');
  console.log(`Prerendered dist/${route.slug}/index.html`);
}
