import { Bluetooth, Printer, WifiOff } from 'lucide-react';

export function CounterEditorialBand() {
  return (
    <section className="dark-band bg-emerald-deep py-20 text-white sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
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
      </div>
    </section>
  );
}
