import {
  Bluetooth,
  Camera,
  RefreshCw,
  FileSpreadsheet,
  ShieldCheck,
  Smartphone,
  Wallet,
} from 'lucide-react';

export function WorkflowShowcase() {
  return (
    <section id="features" className="border-t border-border py-20 sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
        <div className="max-w-2xl">
          <h2 className="text-3xl font-extrabold tracking-tight text-ink sm:text-4xl">
            Built for the pace of a real counter
          </h2>
          <p className="mt-3 text-base leading-relaxed text-muted sm:text-lg">
            Four everyday shop jobs handled in one Android app, designed so morning rush bills
            never wait on a loading spinner.
          </p>
        </div>

        <div className="mt-14 space-y-16 lg:space-y-20">
          {/* Row 1: Smart Scan + Thermal Print */}
          <div className="grid items-center gap-8 lg:grid-cols-12 lg:gap-12">
            <div className="lg:col-span-6">
              <h3 className="text-2xl font-extrabold tracking-tight text-ink">
                Scan barcodes, bill loose items, and print in seconds
              </h3>
              <p className="mt-3 text-base leading-relaxed text-muted">
                Point your phone camera with Smart Scan to read packaged barcodes or capture new
                items on the spot. Loose dals, rice, and sugar bill cleanly by weight or custom
                amount, then print straight to 58mm or 80mm Bluetooth thermal printers or share on
                WhatsApp.
              </p>
              <ul className="mt-5 space-y-2.5 text-sm font-medium text-ink">
                <li className="flex items-start gap-2.5">
                  <Camera
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <span>On-device camera Smart Scan works without an external barcode gun</span>
                </li>
                <li className="flex items-start gap-2.5">
                  <Bluetooth
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <span>Pairs with standard 58mm and 80mm Bluetooth thermal receipt printers</span>
                </li>
              </ul>
            </div>

            <div className="lg:col-span-6">
              <div className="rounded-card border border-border bg-surface p-5 shadow-card">
                <div className="flex items-center justify-between border-b border-border pb-3">
                  <span className="text-sm font-extrabold text-ink">Smart Scan Capture</span>
                  <span className="rounded-full bg-marigold-tint px-2.5 py-0.5 text-xs font-bold text-marigold-ink">
                    On-device
                  </span>
                </div>
                <div className="mt-4 space-y-3">
                  <div className="flex items-center justify-between rounded-field bg-canvas px-3.5 py-3">
                    <div>
                      <p className="text-sm font-bold text-ink">Fortune Sunlite Oil 1 L</p>
                      <p className="tnum text-xs text-muted">Barcode 8901361001014 · Stock: 18</p>
                    </div>
                    <span className="tnum text-sm font-extrabold text-emerald-deep">₹148</span>
                  </div>
                  <div className="flex items-center justify-between rounded-field bg-canvas px-3.5 py-3">
                    <div>
                      <p className="text-sm font-bold text-ink">Toor Dal (Loose)</p>
                      <p className="tnum text-xs text-muted">0.50 kg @ ₹164/kg</p>
                    </div>
                    <span className="tnum text-sm font-extrabold text-emerald-deep">₹82</span>
                  </div>
                  <div className="flex items-center justify-between border-t border-border pt-3 text-xs font-semibold text-muted">
                    <span>Bluetooth 58mm Printer · Connected</span>
                    <span className="tnum font-extrabold text-ink">Bill Total ₹230</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* Row 2: Customer Khata & Udhaar */}
          <div className="grid items-center gap-8 lg:grid-cols-12 lg:gap-12">
            <div className="order-2 lg:order-1 lg:col-span-6">
              <div className="rounded-card border border-border bg-surface p-5 shadow-card">
                <div className="flex items-center justify-between border-b border-border pb-3">
                  <span className="text-sm font-extrabold text-ink">Customer Khata</span>
                  <span className="tnum rounded-full bg-udhaar-tint px-2.5 py-0.5 text-xs font-extrabold text-udhaar-ink">
                    ₹2,100 due
                  </span>
                </div>
                <div className="mt-4 divide-y divide-border">
                  <div className="flex items-center justify-between py-2.5">
                    <div>
                      <p className="text-sm font-bold text-ink">Ramesh Garu</p>
                      <p className="text-xs text-muted">Last bill today · 2 items</p>
                    </div>
                    <span className="tnum text-sm font-extrabold text-udhaar">₹1,240</span>
                  </div>
                  <div className="flex items-center justify-between py-2.5">
                    <div>
                      <p className="text-sm font-bold text-ink">Srinivas Rao</p>
                      <p className="text-xs text-muted">₹500 collected yesterday</p>
                    </div>
                    <span className="tnum text-sm font-extrabold text-udhaar">₹860</span>
                  </div>
                  <div className="flex items-center justify-between py-2.5">
                    <div>
                      <p className="text-sm font-bold text-ink">Anitha Devi</p>
                      <p className="text-xs text-muted">Settled via UPI</p>
                    </div>
                    <span className="tnum text-sm font-extrabold text-emerald-deep">₹0</span>
                  </div>
                </div>
              </div>
            </div>

            <div className="order-1 lg:order-2 lg:col-span-6">
              <h3 className="text-2xl font-extrabold tracking-tight text-ink">
                Customer Udhaar stays clear, not buried in paper notebooks
              </h3>
              <p className="mt-3 text-base leading-relaxed text-muted">
                Mark any bill as Udhaar right at checkout. KiranaTap tracks running customer
                balances, records partial cash or UPI collections, and keeps every itemised bill
                tied to that customer so monthly settlement is quick and dispute-free.
              </p>
              <ul className="mt-5 space-y-2.5 text-sm font-medium text-ink">
                <li className="flex items-start gap-2.5">
                  <Wallet className="mt-0.5 h-4 w-4 shrink-0 text-udhaar" aria-hidden="true" />
                  <span>Record partial or full Udhaar payments in Cash or UPI anytime</span>
                </li>
                <li className="flex items-start gap-2.5">
                  <ShieldCheck
                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                    aria-hidden="true"
                  />
                  <span>
                    Khata viewing and Udhaar collection stay free forever, even without a pass
                  </span>
                </li>
              </ul>
            </div>
          </div>

          {/* Row 3: Offline-first + Multi-phone Family Sync + Profit & Reports */}
          <div className="grid gap-6 md:grid-cols-2">
            <div className="rounded-card border border-border bg-surface p-6 shadow-card">
              <div className="flex items-center gap-2.5 text-emerald-deep">
                <RefreshCw className="h-5 w-5" aria-hidden="true" />
                <span className="text-sm font-bold">Offline-first + Family Sync</span>
              </div>
              <h3 className="mt-3 text-xl font-extrabold tracking-tight text-ink">
                Works offline on one phone, or syncs across the family
              </h3>
              <p className="mt-2.5 text-sm leading-relaxed text-muted">
                Every bill saves locally to your phone first so weak mobile signal never slows a
                queue. Running a single counter phone? Solo Pro keeps everything local. Billing on
                two or more phones? Family Pro syncs stock, bills, and khata across devices
                automatically when online.
              </p>
            </div>

            <div className="rounded-card border border-border bg-surface p-6 shadow-card">
              <div className="flex items-center gap-2.5 text-emerald-deep">
                <FileSpreadsheet className="h-5 w-5" aria-hidden="true" />
                <span className="text-sm font-bold">Daily Profit &amp; Expense Reports</span>
              </div>
              <h3 className="mt-3 text-xl font-extrabold tracking-tight text-ink">
                Know today&apos;s profit, expenses, and cash drawer
              </h3>
              <p className="mt-2.5 text-sm leading-relaxed text-muted">
                Close the counter with a clear split of Cash, UPI, and Udhaar sales alongside shop
                expenses. Export clean spreadsheet (CSV) records for your accountant, and keep
                encrypted on-device data exports you can restore anytime.
              </p>
              <div className="mt-4 flex flex-wrap gap-2 text-xs font-semibold text-muted">
                <span className="inline-flex items-center gap-1 rounded-full bg-well px-3 py-1 text-ink">
                  <Smartphone className="h-3.5 w-3.5 text-emerald-deep" aria-hidden="true" />
                  Encrypted on-device export
                </span>
                <span className="inline-flex items-center gap-1 rounded-full bg-well px-3 py-1 text-ink">
                  CSV exports
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
