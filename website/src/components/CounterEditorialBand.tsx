import { useState } from 'react';
import { Bluetooth, Printer, WifiOff } from 'lucide-react';

export function CounterEditorialBand() {
  const [shopName, setShopName] = useState('Annapurna General Store');
  const [cityName, setCityName] = useState('Hyderabad, Telangana');
  const [paperWidth, setPaperWidth] = useState<'58mm' | '80mm'>('58mm');
  const [showFooterNote, setShowFooterNote] = useState(true);

  const displayShop = shopName.trim() || 'Your Kirana Shop';
  const displayCity = cityName.trim() || 'Your City, State';

  return (
    <section className="dark-band bg-[#064E3B] py-20 text-white sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
        {/* Top half: real counter photography + editorial narrative */}
        <div className="grid items-center gap-10 lg:grid-cols-12 lg:gap-12">
          <div className="lg:col-span-7">
            <div className="overflow-hidden rounded-modal border border-white/15 bg-ink/20 shadow-phone">
              <picture>
                <source srcSet="/images/kirana-counter.webp" type="image/webp" />
                <img
                  src="/images/kirana-counter.jpg"
                  alt="Indian kirana grocery counter in morning sunlight with an Android phone on a stand beside a compact white 58mm Bluetooth thermal receipt printer"
                  width={1280}
                  height={720}
                  loading="lazy"
                  className="aspect-[16/9] w-full object-cover"
                />
              </picture>
            </div>
          </div>

          <div className="lg:col-span-5">
            <h2 className="text-3xl font-extrabold leading-tight tracking-tight text-white sm:text-4xl">
              Your existing Android phone and a ₹1,500 Bluetooth printer. That&apos;s the whole
              setup.
            </h2>
            <p className="mt-4 text-base leading-relaxed text-emerald-tint">
              Skip desktop monitors, tangled USB cables, and monthly AMC contracts. KiranaTap pairs
              with standard 58mm and 80mm Bluetooth thermal receipt printers and saves every bill
              locally first so the morning rush never stalls.
            </p>

            <ul className="mt-6 space-y-3 text-sm font-semibold text-white">
              <li className="flex items-center gap-2.5">
                <WifiOff className="h-4 w-4 shrink-0 text-marigold-spark" aria-hidden="true" />
                <span>Zero internet needed to bill, scan, or print</span>
              </li>
              <li className="flex items-center gap-2.5">
                <Bluetooth className="h-4 w-4 shrink-0 text-marigold-spark" aria-hidden="true" />
                <span>Direct Bluetooth printing to 58mm &amp; 80mm thermal rolls</span>
              </li>
              <li className="flex items-center gap-2.5">
                <Printer className="h-4 w-4 shrink-0 text-marigold-spark" aria-hidden="true" />
                <span>Custom shop header, itemised quantities, and UPI/Cash status</span>
              </li>
            </ul>
          </div>
        </div>

        {/* Bottom half: Interactive Thermal Receipt Previewer */}
        <div className="mt-16 rounded-modal border border-white/20 bg-white/[0.06] p-6 sm:p-8">
          <div className="grid items-center gap-8 lg:grid-cols-12">
            <div className="lg:col-span-6">
              <h3 className="text-2xl font-extrabold tracking-tight text-white">
                Preview your shop&apos;s thermal receipt
              </h3>
              <p className="mt-2 text-sm leading-relaxed text-emerald-tint">
                Enter your shop name and city below, then switch between 58mm compact rolls and
                80mm wide counter rolls to preview how KiranaTap formats printed bills.
              </p>

              <div className="mt-6 space-y-4">
                <div className="grid gap-3 sm:grid-cols-2">
                  <div>
                    <label
                      htmlFor="receipt-shop-name"
                      className="block text-xs font-bold text-emerald-tint"
                    >
                      Shop name on receipt
                    </label>
                    <input
                      id="receipt-shop-name"
                      type="text"
                      maxLength={32}
                      value={shopName}
                      onChange={(e) => setShopName(e.target.value)}
                      placeholder="Enter your shop name"
                      className="mt-1.5 min-h-[44px] w-full rounded-field border border-white/60 bg-white/10 px-3.5 text-sm font-bold text-white placeholder:text-emerald-tint/90"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="receipt-city-name"
                      className="block text-xs font-bold text-emerald-tint"
                    >
                      City / Area
                    </label>
                    <input
                      id="receipt-city-name"
                      type="text"
                      maxLength={32}
                      value={cityName}
                      onChange={(e) => setCityName(e.target.value)}
                      placeholder="Your City, State"
                      className="mt-1.5 min-h-[44px] w-full rounded-field border border-white/60 bg-white/10 px-3.5 text-sm font-bold text-white placeholder:text-emerald-tint/90"
                    />
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-3">
                  <div
                    role="group"
                    aria-label="Thermal paper width"
                    className="inline-flex rounded-full border border-white/60 bg-white/10 p-1"
                  >
                    {(['58mm', '80mm'] as const).map((w) => (
                      <button
                        key={w}
                        type="button"
                        aria-pressed={paperWidth === w}
                        onClick={() => setPaperWidth(w)}
                        className={`min-h-[40px] rounded-full px-4 text-xs font-bold transition-colors ${
                          paperWidth === w
                            ? 'bg-marigold-spark text-ink'
                            : 'text-emerald-tint hover:text-white'
                        }`}
                      >
                        {w} roll
                      </button>
                    ))}
                  </div>

                  <button
                    type="button"
                    onClick={() => setShowFooterNote((v) => !v)}
                    aria-pressed={showFooterNote}
                    className="min-h-[44px] rounded-full border border-white/60 px-4 text-xs font-bold text-emerald-tint transition-colors hover:border-white/60 hover:text-white"
                  >
                    {showFooterNote ? 'Hide thank-you line' : 'Show thank-you line'}
                  </button>
                </div>
              </div>
            </div>

            {/* Live thermal paper slip */}
            <div className="flex justify-center lg:col-span-6">
              <div
                className={`receipt-paper w-full rounded-t-md p-5 font-mono text-ink shadow-phone transition-all ${
                  paperWidth === '58mm' ? 'max-w-[270px] text-[11px]' : 'max-w-[340px] text-xs'
                }`}
              >
                <div className="border-b border-dashed border-muted/50 pb-2.5 text-center">
                  <p className="text-sm font-extrabold uppercase tracking-tight text-ink">
                    {displayShop}
                  </p>
                  <p className="mt-0.5 text-[10px] text-muted">{displayCity}</p>
                  <p className="tnum mt-1 text-[10px] text-muted">
                    Bill #KT-1042 · {paperWidth} Bluetooth
                  </p>
                </div>

                <div className="mt-2.5 space-y-1.5">
                  <div className="flex justify-between font-bold text-muted">
                    <span>ITEM</span>
                    <span>AMT</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Aashirvaad Atta 5kg ×1</span>
                    <span className="tnum font-bold">265.00</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Amul Taaza 1L ×2</span>
                    <span className="tnum font-bold">136.00</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Toor Dal 500g ×1</span>
                    <span className="tnum font-bold">82.00</span>
                  </div>
                </div>

                <div className="mt-3 flex justify-between border-t border-dashed border-muted/50 pt-2.5 text-sm font-extrabold">
                  <span>TOTAL (UPI)</span>
                  <span className="tnum">₹483.00</span>
                </div>

                {showFooterNote && (
                  <p className="mt-3 border-t border-dashed border-muted/50 pt-2.5 text-center text-[10px] text-muted">
                    Thank you for shopping with {displayShop}.
                  </p>
                )}
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
