export const SITE = {
  name: 'KiranaTap',
  fullTitle: 'KiranaTap: POS, Bill & Khata',
  packageId: 'com.retailpos.app',
  siteUrl: (import.meta.env.VITE_SITE_URL as string | undefined)?.trim() || 'https://kiranatap.vercel.app',
  tagline: 'Fast billing, stock, and customer khata for Indian kirana shops.',
  playStoreUrl: 'https://play.google.com/store/apps/details?id=com.retailpos.app',
  supportEmail: 'support@kiranatap.com',
  supportPhone: '+91 81259 95037',
  grievanceOfficer: 'KiranaTap Support (Grievance Desk)',
  supportHours: 'Mon–Sat, 10:00 AM – 6:00 PM IST',
  location: 'Hyderabad, Telangana, India',
  responseWindow: 'Within 24 to 48 business hours',
  effectiveDate: 'December 2026',
} as const;

export type PlanMode = 'solo' | 'family';
export type BillingDuration = 'annual' | 'monthly';
export type PlanCode = 'solo_monthly_99' | 'solo_annual_999' | 'monthly_199' | 'annual_1999';

export interface PlanCatalogEntry {
  code: PlanCode;
  mode: PlanMode;
  duration: BillingDuration;
  tierName: string;
  label: string;
  priceInr: number;
  priceFormatted: string;
  durationDays: number;
  perDay: string;
  savings?: string;
  deviceSummary: string;
}

export const PLAN_CATALOG: PlanCatalogEntry[] = [
  {
    code: 'solo_annual_999',
    mode: 'solo',
    duration: 'annual',
    tierName: 'Solo Pro',
    label: '1-Year Pass',
    priceInr: 999,
    priceFormatted: '₹999',
    durationDays: 365,
    perDay: '~₹2.75 / day',
    savings: 'Save ₹189',
    deviceSummary: '1 counter phone · Offline-first',
  },
  {
    code: 'solo_monthly_99',
    mode: 'solo',
    duration: 'monthly',
    tierName: 'Solo Pro',
    label: '30-Day Pass',
    priceInr: 99,
    priceFormatted: '₹99',
    durationDays: 30,
    perDay: '~₹3.30 / day',
    deviceSummary: '1 counter phone · Offline-first',
  },
  {
    code: 'annual_1999',
    mode: 'family',
    duration: 'annual',
    tierName: 'Family Pro',
    label: '1-Year Pass',
    priceInr: 1999,
    priceFormatted: '₹1,999',
    durationDays: 365,
    perDay: '~₹5.50 / day',
    savings: 'Save ₹389',
    deviceSummary: 'Multi-phone team billing',
  },
  {
    code: 'monthly_199',
    mode: 'family',
    duration: 'monthly',
    tierName: 'Family Pro',
    label: '30-Day Pass',
    priceInr: 199,
    priceFormatted: '₹199',
    durationDays: 30,
    perDay: '~₹6.65 / day',
    deviceSummary: 'Multi-phone team billing',
  },
];

export const TIER_FEATURES: Record<PlanMode, { subtitle: string; items: string[] }> = {
  solo: {
    subtitle: 'Built for a single counter phone running offline-first.',
    items: [
      'Unlimited daily bills (Cash, UPI, and Udhaar)',
      'On-device camera Smart Scan for barcodes & packs',
      '58mm & 80mm Bluetooth thermal receipt printing',
      'WhatsApp PDF bills, profit/expense reports, and CSV export',
    ],
  },
  family: {
    subtitle: 'For shops where family members or staff bill on multiple phones.',
    items: [
      'Everything in Solo Pro across your shop team',
      'Live multi-phone sync for stock, bills, and customer khata',
      'Invite family members or counter staff with a code',
      'Real-time counter sync plus encrypted on-device export',
    ],
  },
};

export const ALWAYS_FREE_ITEMS = [
  '15 new bills every day (resets at midnight)',
  'Full access to all past bills, stock catalog, and customer khata',
  'Record Udhaar collections and send plain-text WhatsApp receipts',
  'Encrypted on-device export and restore on your Android phone',
] as const;

export interface FaqItem {
  question: string;
  answer: string;
}

export const FAQ_ITEMS: FaqItem[] = [
  {
    question: 'Does KiranaTap work when shop internet goes down?',
    answer:
      'Yes. Billing, stock lookups, Smart Scan, customer khata, and Bluetooth thermal printing run directly on your phone. If you use Family Pro multi-phone sync, changes made offline sync across your shop phones once internet returns.',
  },
  {
    question: 'Will money be auto-debited from my UPI account?',
    answer:
      'Never. KiranaTap uses prepaid one-time UPI passes processed via Razorpay. There is no automatic bank debit (UPI AutoPay mandate) and no recurring card charge. When a pass expires, you decide whether and when to buy the next pass.',
  },
  {
    question: 'What happens after the 15-day free trial ends?',
    answer:
      'You start with 15 days of full Family Pro access with no card or UPI required. Days 16 to 22 are a 7-day grace period where unlimited billing, Smart Scan, and thermal printing stay active while multi-phone sync, exports, and analytics pause. From day 23 onward, your shop moves to the free tier: existing data, khata collection, plain-text WhatsApp receipts, encrypted on-device exports, and 15 bills per day stay free forever.',
  },
  {
    question: 'Can I upgrade or renew my pass from the website?',
    answer:
      'Yes. Open Manage Plan on this website, sign in with your KiranaTap shop owner account, and purchase or renew a Solo Pro or Family Pro pass via Razorpay UPI. Early renewals stack remaining days onto your expiry date automatically and sync to your Android app.',
  },
  {
    question: 'Which thermal printers work with KiranaTap?',
    answer:
      'Standard 58mm and 80mm Bluetooth thermal receipt printers (ESC/POS compatible) pair directly from Android Bluetooth settings and print itemised receipts with your shop header.',
  },
  {
    question: 'How do I delete my account and shop data?',
    answer:
      'Open KiranaTap → Settings → Help & Privacy → Account & Data Deletion, type DELETE, and confirm. Your KiranaTap account and sole-owner synced shop records are permanently removed right away. Full details are on our Account Deletion page.',
  },
];

export type RoutePath =
  | '/'
  | '/about'
  | '/pricing'
  | '/contact'
  | '/manage-plan'
  | '/privacy'
  | '/terms'
  | '/refund'
  | '/delete-account';

export const ROUTE_META: Record<RoutePath, { title: string; description: string }> = {
  '/': {
    title: 'KiranaTap — Fast Billing, Stock & Khata for Indian Kirana Shops',
    description:
      'Offline-first Android billing, camera Smart Scan, customer Udhaar khata, 58mm/80mm Bluetooth thermal printing, and prepaid UPI passes with zero AutoPay.',
  },
  '/about': {
    title: 'About KiranaTap — Offline-First POS & Khata for Indian Kirana Shops',
    description:
      'Learn how KiranaTap helps Indian neighbourhood kirana shops bill faster offline, scan barcodes, print Bluetooth thermal receipts, and manage customer Udhaar khata.',
  },
  '/pricing': {
    title: 'Pricing & Prepaid UPI Passes — KiranaTap',
    description:
      'Compare KiranaTap Solo Pro (₹99/30 days, ₹999/year) and Family Pro (₹199/30 days, ₹1,999/year) prepaid UPI passes with zero AutoPay.',
  },
  '/contact': {
    title: 'Contact & Billing Support — KiranaTap',
    description:
      'Reach KiranaTap support for Android setup, thermal printer help, or Razorpay UPI pass billing queries.',
  },
  '/manage-plan': {
    title: 'Manage & Renew Pass — KiranaTap',
    description:
      'Sign in with your KiranaTap shop owner account to check your pass expiry, upgrade from Solo Pro to Family Pro, or renew early with prepaid Razorpay UPI.',
  },
  '/privacy': {
    title: 'Privacy Policy — KiranaTap',
    description:
      'How KiranaTap handles on-device shop data, optional multi-phone sync, Razorpay payments, and your deletion rights.',
  },
  '/terms': {
    title: 'Terms of Service — KiranaTap',
    description:
      'Terms governing use of the KiranaTap Android application, free trial, grace period, and prepaid UPI passes.',
  },
  '/refund': {
    title: 'Refund & Cancellation Policy — KiranaTap',
    description:
      'Prepaid one-time UPI pass cancellation, non-renewal, duplicate charge refunds, and billing support for KiranaTap.',
  },
  '/delete-account': {
    title: 'Account & Data Deletion — KiranaTap',
    description:
      'Step-by-step instructions to permanently delete your KiranaTap account and understand what data is removed.',
  },
};
