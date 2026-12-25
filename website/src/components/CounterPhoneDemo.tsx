import { useEffect, useRef, useState } from 'react';
import {
  BarChart3,
  BookOpen,
  Check,
  Minus,
  Plus,
  Printer,
  RotateCcw,
  ScanBarcode,
  Share2,
  ShoppingBag,
  WifiOff,
} from 'lucide-react';
import { KiranaTapMark } from './KiranaTapMark';

interface CatalogItem {
  id: string;
  name: string;
  unit: string;
  price: number;
  tag?: string;
}

type PaymentMode = 'Cash' | 'UPI' | 'Udhaar';
type PhoneTab = 'counter' | 'khata' | 'today';

interface KhataCustomer {
  id: string;
  name: string;
  phone: string;
  balance: number;
  lastActivity: string;
}

interface CompletedBill {
  billNo: number;
  total: number;
  itemCount: number;
  mode: PaymentMode;
  customerName?: string;
  time: string;
}

const CATALOG: CatalogItem[] = [
  { id: 'atta', name: 'Aashirvaad Atta', unit: '5 kg pack', price: 265 },
  { id: 'milk', name: 'Amul Taaza Milk', unit: '1 L carton', price: 68 },
  { id: 'dal', name: 'Toor Dal (Loose)', unit: '500 g', price: 82, tag: 'Weight' },
  { id: 'salt', name: 'Tata Salt', unit: '1 kg pack', price: 28 },
  { id: 'oil', name: 'Fortune Sunlite Oil', unit: '1 L pouch', price: 148, tag: 'Scan' },
];

const INITIAL_CART: Record<string, number> = {
  milk: 2,
  salt: 1,
};

const INITIAL_KHATA: KhataCustomer[] = [
  { id: 'ramesh', name: 'Ramesh Garu', phone: '98480 •••12', balance: 1240, lastActivity: 'Bill #1039' },
  { id: 'srinivas', name: 'Srinivas Rao', phone: '90001 •••45', balance: 860, lastActivity: 'Paid ₹500' },
  { id: 'anitha', name: 'Anitha Devi', phone: '97012 •••88', balance: 0, lastActivity: 'Settled via UPI' },
];

const INITIAL_SUMMARY = {
  cash: 4820,
  upi: 6390,
  udhaar: 1240,
  billsCount: 41,
};

const INITIAL_RECENT: CompletedBill[] = [
  { billNo: 1041, total: 345, itemCount: 4, mode: 'UPI', time: 'Just now' },
  { billNo: 1040, total: 190, itemCount: 2, mode: 'Cash', time: '6 min ago' },
];

export function CounterPhoneDemo() {
  const [activeTab, setActiveTab] = useState<PhoneTab>('counter');
  const [cart, setCart] = useState<Record<string, number>>(INITIAL_CART);
  const [paymentMode, setPaymentMode] = useState<PaymentMode>('UPI');
  const [selectedCustomerId, setSelectedCustomerId] = useState<string>('ramesh');
  const [billNumber, setBillNumber] = useState(1042);
  const [lastReceipt, setLastReceipt] = useState<{
    billNo: number;
    items: { name: string; qty: number; subtotal: number }[];
    total: number;
    mode: PaymentMode;
    customerName?: string;
  } | null>(null);

  const [customers, setCustomers] = useState<KhataCustomer[]>(INITIAL_KHATA);
  const [summary, setSummary] = useState(INITIAL_SUMMARY);
  const [recentBills, setRecentBills] = useState<CompletedBill[]>(INITIAL_RECENT);
  const [statusNotice, setStatusNotice] = useState<string | null>(null);
  const [highlightedId, setHighlightedId] = useState<string | null>(null);
  const [scanCycle, setScanCycle] = useState(0);
  const [receiptActionNote, setReceiptActionNote] = useState<string | null>(null);
  const highlightTimerRef = useRef<number | null>(null);
  const noticeTimerRef = useRef<number | null>(null);

  useEffect(() => () => {
    if (highlightTimerRef.current) window.clearTimeout(highlightTimerRef.current);
    if (noticeTimerRef.current) window.clearTimeout(noticeTimerRef.current);
  }, []);

  const lineItems = CATALOG.filter((item) => (cart[item.id] ?? 0) > 0).map((item) => ({
    ...item,
    qty: cart[item.id] ?? 0,
    subtotal: item.price * (cart[item.id] ?? 0),
  }));

  const totalItems = lineItems.reduce((sum, item) => sum + item.qty, 0);
  const totalAmount = lineItems.reduce((sum, item) => sum + item.subtotal, 0);
  const selectedCustomer = customers.find((c) => c.id === selectedCustomerId) ?? customers[0];
  const totalKhataDue = customers.reduce((sum, c) => sum + c.balance, 0);

  const flashNotice = (msg: string, itemId?: string) => {
    setStatusNotice(msg);
    if (itemId) {
      setHighlightedId(itemId);
      if (highlightTimerRef.current) window.clearTimeout(highlightTimerRef.current);
      highlightTimerRef.current = window.setTimeout(() => setHighlightedId(null), 700);
    }
    if (noticeTimerRef.current) window.clearTimeout(noticeTimerRef.current);
    noticeTimerRef.current = window.setTimeout(() => setStatusNotice(null), 3000);
  };

  const adjustQty = (id: string, delta: number): boolean => {
    const current = cart[id] ?? 0;
    if (delta > 0 && current >= 9) {
      flashNotice('Demo limit: max 9 per item');
      return false;
    }
    setCart((prev) => {
      const nextQty = Math.max(0, Math.min(9, (prev[id] ?? 0) + delta));
      const updated = { ...prev };
      if (nextQty === 0) {
        delete updated[id];
      } else {
        updated[id] = nextQty;
      }
      return updated;
    });
    return true;
  };

  const handleSmartScan = () => {
    const scanOrder = ['oil', 'atta', 'dal', 'salt', 'milk'];
    const targetId = scanOrder[scanCycle % scanOrder.length];
    const item = CATALOG.find((c) => c.id === targetId)!;
    setScanCycle((n) => n + 1);
    if (adjustQty(targetId, 1)) {
      flashNotice(`Smart Scan added ${item.name} (+₹${item.price})`, targetId);
    }
  };

  const handleCompleteBill = () => {
    if (totalItems === 0) return;
    const customerName = paymentMode === 'Udhaar' ? selectedCustomer.name : undefined;

    setLastReceipt({
      billNo: billNumber,
      items: lineItems.map((i) => ({ name: i.name, qty: i.qty, subtotal: i.subtotal })),
      total: totalAmount,
      mode: paymentMode,
      customerName,
    });
    setReceiptActionNote(null);

    setSummary((prev) => ({
      cash: prev.cash + (paymentMode === 'Cash' ? totalAmount : 0),
      upi: prev.upi + (paymentMode === 'UPI' ? totalAmount : 0),
      udhaar: prev.udhaar + (paymentMode === 'Udhaar' ? totalAmount : 0),
      billsCount: prev.billsCount + 1,
    }));

    setRecentBills((prev) => [
      {
        billNo: billNumber,
        total: totalAmount,
        itemCount: totalItems,
        mode: paymentMode,
        customerName,
        time: 'Now',
      },
      ...prev.slice(0, 3),
    ]);

    if (paymentMode === 'Udhaar') {
      setCustomers((prev) =>
        prev.map((c) =>
          c.id === selectedCustomer.id
            ? {
                ...c,
                balance: c.balance + totalAmount,
                lastActivity: `Bill #${billNumber} (+₹${totalAmount})`,
              }
            : c
        )
      );
    }
  };

  const prepareNextBill = (nextTab?: PhoneTab) => {
    setLastReceipt(null);
    setReceiptActionNote(null);
    setBillNumber((n) => n + 1);
    setCart({ milk: 1, dal: 1 });
    setPaymentMode('UPI');
    if (nextTab) setActiveTab(nextTab);
  };

  const handleResetDemo = () => {
    setActiveTab('counter');
    setCart(INITIAL_CART);
    setPaymentMode('UPI');
    setSelectedCustomerId('ramesh');
    setBillNumber(1042);
    setLastReceipt(null);
    setReceiptActionNote(null);
    setCustomers(INITIAL_KHATA);
    setSummary(INITIAL_SUMMARY);
    setRecentBills(INITIAL_RECENT);
    setStatusNotice(null);
  };

  const handleCollectKhata = (customerId: string) => {
    const target = customers.find((c) => c.id === customerId);
    if (!target || target.balance <= 0) return;
    const collectAmt = Math.min(500, target.balance);

    setCustomers((prev) =>
      prev.map((c) =>
        c.id === customerId
          ? {
              ...c,
              balance: c.balance - collectAmt,
              lastActivity:
                c.balance - collectAmt === 0
                  ? 'Settled via UPI'
                  : `Collected ₹${collectAmt} via UPI`,
            }
          : c
      )
    );

    setSummary((prev) => ({
      ...prev,
      upi: prev.upi + collectAmt,
    }));
  };

  const totalDaySales = summary.cash + summary.upi + summary.udhaar;

  return (
    <div className="mx-auto w-full max-w-[392px]">
      <div className="overflow-hidden rounded-[34px] border-[7px] border-ink bg-canvas shadow-phone">
        {/* Top app bar */}
        <div className="flex items-center justify-between border-b border-border bg-surface px-4 py-3">
          <div className="flex items-center gap-2.5">
            <KiranaTapMark size={26} />
            <div>
              <p className="text-[13px] font-extrabold leading-tight text-ink">Sri Lakshmi Kirana</p>
              <p className="tnum text-[11px] font-medium text-muted">
                {activeTab === 'counter' && `Counter 1 · Bill #${billNumber}`}
                {activeTab === 'khata' && `Khata · ₹${totalKhataDue.toLocaleString('en-IN')} due`}
                {activeTab === 'today' && `Today · ${summary.billsCount} bills`}
              </p>
            </div>
          </div>
          <span className="inline-flex items-center gap-1 rounded-full bg-emerald-tint px-2.5 py-1 text-[11px] font-bold text-emerald-ink">
            <WifiOff className="h-3 w-3" aria-hidden="true" />
            Offline
          </span>
        </div>

        {/* Persistent live region for screen readers */}
        <div className="sr-only" aria-live="polite" role="status">
          {statusNotice ?? receiptActionNote ?? (lastReceipt ? `Bill ${lastReceipt.billNo} saved for rupees ${lastReceipt.total}` : '')}
        </div>

        {/* Fixed-height Phone Body (prevents layout jump across tabs) */}
        <div className="h-[468px] overflow-y-auto bg-well p-3.5">
          {activeTab === 'counter' && !lastReceipt && (
            <div className="space-y-2.5">
              {/* Smart Scan action bar */}
              <div className="flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={handleSmartScan}
                  className="inline-flex min-h-[44px] flex-1 items-center justify-center gap-2 rounded-field border border-emerald-deep bg-emerald-tint px-3 text-xs font-extrabold text-emerald-ink transition-colors hover:bg-emerald-deep hover:text-white"
                >
                  <ScanBarcode className="h-4 w-4" aria-hidden="true" />
                  Tap to Smart Scan item
                </button>
                <span className="tnum rounded-field border border-border bg-surface px-2.5 py-2.5 text-xs font-bold text-ink">
                  {totalItems} {totalItems === 1 ? 'item' : 'items'}
                </span>
              </div>

              {statusNotice && (
                <p className="rounded-lg border border-emerald-deep/30 bg-emerald-tint px-2.5 py-1.5 text-[11px] font-bold text-emerald-ink">
                  {statusNotice}
                </p>
              )}

              {/* Catalog list */}
              <div className="space-y-1.5" role="list" aria-label="Sample kirana items">
                {CATALOG.map((item) => {
                  const qty = cart[item.id] ?? 0;
                  const active = qty > 0;
                  const flashed = highlightedId === item.id;
                  return (
                    <div
                      key={item.id}
                      role="listitem"
                      className={`flex items-center justify-between rounded-field border px-2.5 py-1.5 transition-colors ${
                        flashed
                          ? 'scan-flash border-emerald-deep bg-emerald-tint'
                          : active
                            ? 'border-emerald-deep bg-surface'
                            : 'border-border bg-surface/85'
                      }`}
                    >
                      <div className="min-w-0 pr-2">
                        <div className="flex items-center gap-1.5">
                          <p className="truncate text-[13px] font-bold text-ink">{item.name}</p>
                          {item.tag && (
                            <span className="rounded bg-well px-1.5 py-0.5 text-[10px] font-bold text-muted">
                              {item.tag}
                            </span>
                          )}
                        </div>
                        <p className="tnum text-[11px] font-medium text-muted">
                          {item.unit} · ₹{item.price}
                        </p>
                      </div>

                      {qty === 0 ? (
                        <button
                          type="button"
                          onClick={() => adjustQty(item.id, 1)}
                          aria-label={`Add ${item.name}`}
                          className="inline-flex min-h-[38px] min-w-[68px] items-center justify-center gap-1 rounded-lg border border-outline bg-canvas px-2.5 text-xs font-bold text-ink transition-colors hover:border-emerald-deep hover:text-emerald-deep"
                        >
                          <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                          Add
                        </button>
                      ) : (
                        <div className="inline-flex items-center gap-1 rounded-lg bg-emerald-tint p-0.5">
                          <button
                            type="button"
                            onClick={() => adjustQty(item.id, -1)}
                            aria-label={`Remove one ${item.name}`}
                            className="inline-flex h-9 w-9 items-center justify-center rounded-md bg-surface text-emerald-ink shadow-sm hover:bg-well"
                          >
                            <Minus className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                          <span className="tnum min-w-[20px] text-center text-xs font-extrabold text-emerald-ink">
                            {qty}
                          </span>
                          <button
                            type="button"
                            onClick={() => adjustQty(item.id, 1)}
                            aria-label={`Add one more ${item.name}`}
                            className="inline-flex h-9 w-9 items-center justify-center rounded-md bg-emerald-deep text-white hover:bg-emerald-hover"
                          >
                            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>

              {/* Payment mode selector */}
              <div className="pt-0.5">
                <div
                  className="grid grid-cols-3 gap-1.5 rounded-field border border-border bg-canvas p-1"
                  role="group"
                  aria-label="Payment method"
                >
                  {(['Cash', 'UPI', 'Udhaar'] as PaymentMode[]).map((mode) => {
                    const selected = paymentMode === mode;
                    const isUdhaar = mode === 'Udhaar';
                    return (
                      <button
                        key={mode}
                        type="button"
                        aria-pressed={selected}
                        onClick={() => setPaymentMode(mode)}
                        className={`min-h-[40px] rounded-[9px] text-xs font-bold transition-colors ${
                          selected
                            ? isUdhaar
                              ? 'bg-udhaar text-white shadow-sm'
                              : 'bg-surface text-ink shadow-sm'
                            : 'text-muted hover:text-ink'
                        }`}
                      >
                        {mode}
                      </button>
                    );
                  })}
                </div>

                {paymentMode === 'Udhaar' && (
                  <div className="mt-2 flex items-center justify-between gap-2 rounded-lg bg-udhaar-tint px-2.5 py-1.5 text-[11px] font-semibold text-udhaar-ink">
                    <label htmlFor="demo-khata-customer">Add to Khata:</label>
                    <select
                      id="demo-khata-customer"
                      value={selectedCustomerId}
                      onChange={(e) => setSelectedCustomerId(e.target.value)}
                      className="min-h-[34px] rounded border border-udhaar/30 bg-surface px-2 text-xs font-bold text-ink"
                    >
                      {customers.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.name}
                        </option>
                      ))}
                    </select>
                  </div>
                )}
              </div>

              {/* Checkout CTA */}
              <button
                type="button"
                onClick={handleCompleteBill}
                disabled={totalItems === 0}
                className={`flex min-h-[48px] w-full items-center justify-between rounded-field px-4 text-sm font-extrabold text-white transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${
                  paymentMode === 'Udhaar'
                    ? 'bg-udhaar hover:bg-udhaar-ink'
                    : 'bg-emerald-deep hover:bg-emerald-hover'
                }`}
              >
                <span>Complete {paymentMode} bill</span>
                <span className="tnum text-base">₹{totalAmount}</span>
              </button>
            </div>
          )}

          {/* Printed Receipt Slip */}
          {activeTab === 'counter' && lastReceipt && (
            <div className="receipt-animate space-y-3">
              <div className="receipt-paper rounded-t-card border border-border p-4 shadow-card">
                <div className="flex items-center justify-between border-b border-dashed border-outline pb-2.5">
                  <div className="flex items-center gap-2">
                    <span className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-emerald-tint text-emerald-deep">
                      <Check className="h-3.5 w-3.5" aria-hidden="true" />
                    </span>
                    <div>
                      <p className="text-xs font-extrabold text-ink">
                        Bill #{lastReceipt.billNo} saved
                      </p>
                      <p className="text-[11px] font-medium text-muted">
                        {lastReceipt.mode}
                        {lastReceipt.customerName ? ` · ${lastReceipt.customerName}` : ''}
                      </p>
                    </div>
                  </div>
                  <span
                    className={`tnum rounded-full px-2.5 py-0.5 text-xs font-extrabold ${
                      lastReceipt.mode === 'Udhaar'
                        ? 'bg-udhaar-tint text-udhaar-ink'
                        : 'bg-emerald-tint text-emerald-ink'
                    }`}
                  >
                    ₹{lastReceipt.total}
                  </span>
                </div>

                <ul className="mt-3 space-y-1.5 font-mono text-[11px]">
                  {lastReceipt.items.map((item) => (
                    <li key={item.name} className="flex items-center justify-between text-ink">
                      <span className="truncate pr-2">
                        {item.name} ×{item.qty}
                      </span>
                      <span className="tnum font-bold">₹{item.subtotal}</span>
                    </li>
                  ))}
                </ul>

                <div className="mt-3 flex items-center justify-between border-t border-dashed border-outline pt-2.5 font-mono text-xs font-extrabold text-ink">
                  <span>TOTAL</span>
                  <span className="tnum text-sm">₹{lastReceipt.total}</span>
                </div>
              </div>

              {/* Interactive Print & WhatsApp demo buttons */}
              <div className="grid grid-cols-2 gap-2 pt-1">
                <button
                  type="button"
                  onClick={() =>
                    setReceiptActionNote(
                      `Sample 58mm thermal print queued for Bill #${lastReceipt.billNo}.`
                    )
                  }
                  className="flex min-h-[44px] items-center justify-center gap-1.5 rounded-field border border-outline bg-surface text-xs font-bold text-ink transition-colors hover:border-emerald-deep hover:text-emerald-deep"
                >
                  <Printer className="h-3.5 w-3.5 text-emerald-deep" aria-hidden="true" />
                  58mm Print
                </button>
                <button
                  type="button"
                  onClick={() =>
                    setReceiptActionNote(
                      `WhatsApp bill ready: "Bill #${lastReceipt.billNo} · ₹${lastReceipt.total} (${lastReceipt.mode})"`
                    )
                  }
                  className="flex min-h-[44px] items-center justify-center gap-1.5 rounded-field border border-outline bg-surface text-xs font-bold text-ink transition-colors hover:border-emerald-deep hover:text-emerald-deep"
                >
                  <Share2 className="h-3.5 w-3.5 text-emerald-deep" aria-hidden="true" />
                  WhatsApp Bill
                </button>
              </div>

              {receiptActionNote && (
                <p className="rounded-lg bg-emerald-tint px-3 py-2 text-[11px] font-bold text-emerald-ink">
                  {receiptActionNote}
                </p>
              )}

              {lastReceipt.mode === 'Udhaar' && (
                <button
                  type="button"
                  onClick={() => prepareNextBill('khata')}
                  className="flex min-h-[44px] w-full items-center justify-center rounded-field bg-udhaar-tint px-3 text-xs font-bold text-udhaar-ink hover:bg-udhaar/15"
                >
                  View updated balance in Khata
                </button>
              )}

              <button
                type="button"
                onClick={() => prepareNextBill()}
                className="flex min-h-[44px] w-full items-center justify-center gap-2 rounded-field bg-ink px-4 text-xs font-bold text-white transition-opacity hover:opacity-90"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                Start next bill
              </button>
            </div>
          )}

          {/* Khata Tab */}
          {activeTab === 'khata' && (
            <div className="space-y-3">
              <div className="flex items-center justify-between rounded-field bg-udhaar-tint px-3.5 py-3">
                <div>
                  <p className="text-[11px] font-bold text-udhaar-ink">Total Udhaar Outstanding</p>
                  <p className="tnum text-xl font-extrabold text-udhaar">
                    ₹{totalKhataDue.toLocaleString('en-IN')}
                  </p>
                </div>
                <span className="rounded-full bg-surface px-2.5 py-1 text-[11px] font-bold text-ink">
                  {customers.filter((c) => c.balance > 0).length} due
                </span>
              </div>

              <div className="space-y-2">
                {customers.map((customer) => (
                  <div
                    key={customer.id}
                    className="rounded-field border border-border bg-surface p-3"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div>
                        <p className="text-[13px] font-extrabold text-ink">{customer.name}</p>
                        <p className="text-[11px] text-muted">
                          {customer.phone} · {customer.lastActivity}
                        </p>
                      </div>
                      <span
                        className={`tnum text-sm font-extrabold ${
                          customer.balance > 0 ? 'text-udhaar' : 'text-emerald-deep'
                        }`}
                      >
                        ₹{customer.balance.toLocaleString('en-IN')}
                      </span>
                    </div>
                    {customer.balance > 0 && (
                      <button
                        type="button"
                        onClick={() => handleCollectKhata(customer.id)}
                        className="mt-2.5 flex min-h-[40px] w-full items-center justify-center rounded-lg bg-emerald-tint text-xs font-bold text-emerald-ink transition-colors hover:bg-emerald-deep hover:text-white"
                      >
                        Collect ₹{Math.min(500, customer.balance)} via UPI
                      </button>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Today Summary Tab */}
          {activeTab === 'today' && (
            <div className="space-y-3">
              <div className="rounded-field bg-emerald-deep p-3.5 text-white">
                <p className="text-[11px] font-semibold text-emerald-tint">Today&apos;s Total Sales</p>
                <p className="tnum mt-0.5 text-2xl font-extrabold">
                  ₹{totalDaySales.toLocaleString('en-IN')}
                </p>
                <p className="tnum mt-1 text-[11px] text-emerald-tint">
                  {summary.billsCount} completed bills · Saved locally
                </p>
              </div>

              <div className="grid grid-cols-3 gap-2">
                <div className="rounded-field border border-border bg-surface p-2.5">
                  <p className="text-[10px] font-bold text-muted">Cash</p>
                  <p className="tnum mt-0.5 text-sm font-extrabold text-ink">
                    ₹{summary.cash.toLocaleString('en-IN')}
                  </p>
                </div>
                <div className="rounded-field border border-border bg-surface p-2.5">
                  <p className="text-[10px] font-bold text-muted">UPI</p>
                  <p className="tnum mt-0.5 text-sm font-extrabold text-emerald-deep">
                    ₹{summary.upi.toLocaleString('en-IN')}
                  </p>
                </div>
                <div className="rounded-field border border-border bg-surface p-2.5">
                  <p className="text-[10px] font-bold text-muted">Udhaar</p>
                  <p className="tnum mt-0.5 text-sm font-extrabold text-udhaar">
                    ₹{summary.udhaar.toLocaleString('en-IN')}
                  </p>
                </div>
              </div>

              <div className="rounded-field border border-border bg-surface p-3">
                <p className="text-[11px] font-bold text-muted">Recent Counter Bills</p>
                <ul className="mt-2 divide-y divide-border text-xs">
                  {recentBills.map((b) => (
                    <li key={b.billNo} className="flex items-center justify-between py-2">
                      <div>
                        <p className="font-bold text-ink">
                          Bill #{b.billNo}{' '}
                          <span className="font-medium text-muted">· {b.itemCount} items</span>
                        </p>
                        <p className="text-[11px] text-muted">
                          {b.mode}
                          {b.customerName ? ` (${b.customerName})` : ''} · {b.time}
                        </p>
                      </div>
                      <span className="tnum font-extrabold text-ink">₹{b.total}</span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}
        </div>

        {/* Bottom Android App Navigation */}
        <div
          role="group"
          aria-label="KiranaTap app screens"
          className="grid grid-cols-3 border-t border-border bg-surface"
        >
          {(
            [
              { id: 'counter', label: 'Counter', Icon: ShoppingBag },
              { id: 'khata', label: 'Khata', Icon: BookOpen },
              { id: 'today', label: 'Today', Icon: BarChart3 },
            ] as const
          ).map(({ id, label, Icon }) => {
            const active = activeTab === id;
            return (
              <button
                key={id}
                type="button"
                aria-pressed={active}
                onClick={() => setActiveTab(id)}
                className={`flex min-h-[54px] flex-col items-center justify-center gap-1 text-[11px] font-bold transition-colors ${
                  active ? 'text-emerald-deep' : 'text-muted hover:text-ink'
                }`}
              >
                <span
                  className={`inline-flex h-7 w-12 items-center justify-center rounded-full transition-colors ${
                    active ? 'bg-emerald-tint text-emerald-deep' : ''
                  }`}
                >
                  <Icon className="h-4 w-4" aria-hidden="true" />
                </span>
                <span>{label}</span>
              </button>
            );
          })}
        </div>
      </div>

      <div className="mt-3 flex items-center justify-between gap-2 px-1 text-xs text-muted">
        <span>Interactive preview — try Smart Scan, Udhaar, and Khata.</span>
        <button
          type="button"
          onClick={handleResetDemo}
          className="shrink-0 font-bold text-emerald-deep hover:underline"
        >
          Reset demo
        </button>
      </div>
    </div>
  );
}
