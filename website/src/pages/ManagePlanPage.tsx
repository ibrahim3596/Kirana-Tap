import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import type { Session } from '@supabase/supabase-js';
import {
  AlertCircle,
  ArrowLeft,
  Check,
  CheckCircle2,
  Loader2,
  LogOut,
  RefreshCw,
  ShieldCheck,
  Store,
} from 'lucide-react';
import {
  PLAN_CATALOG,
  SITE,
  TIER_FEATURES,
  type BillingDuration,
  type PlanCatalogEntry,
  type RoutePath,
} from '../config/site';
import { isSupabaseConfigured, loadRazorpayCheckout, supabase } from '../lib/supabase';

interface ManagePlanPageProps {
  onNavigate: (path: RoutePath) => void;
}

interface ShopSubscriptionRow {
  shop_id: string;
  plan_code: string | null;
  status: string | null;
  current_period_end: string | null;
  grace_until: string | null;
  trial_ends_at: string | null;
  updated_at: string | null;
}

interface OwnedShop {
  id: string;
  name: string;
  role: string;
  subscription: ShopSubscriptionRow | null;
}

function formatDate(iso: string | null): string {
  if (!iso) return '—';
  const parsed = Date.parse(iso);
  if (!Number.isFinite(parsed)) return '—';
  return new Date(parsed).toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });
}

function getDaysRemaining(iso: string | null): number | null {
  if (!iso) return null;
  const parsed = Date.parse(iso);
  if (!Number.isFinite(parsed)) return null;
  const diff = Math.ceil((parsed - Date.now()) / (24 * 60 * 60 * 1000));
  return Math.max(0, diff);
}

function formatPlanLabel(code: string | null): string {
  const match = PLAN_CATALOG.find((p) => p.code === code);
  if (match) return `${match.tierName} (${match.label})`;
  if (!code) return 'Free / Trial';
  return 'Active pass';
}

function isActiveFamilyPlan(sub: ShopSubscriptionRow | null): boolean {
  if (!sub || sub.status !== 'active') return false;
  if (sub.plan_code !== 'monthly_199' && sub.plan_code !== 'annual_1999') return false;
  const endMs = sub.current_period_end ? Date.parse(sub.current_period_end) : 0;
  return Number.isFinite(endMs) && endMs > Date.now();
}

export function ManagePlanPage({ onNavigate }: ManagePlanPageProps) {
  const [session, setSession] = useState<Session | null>(null);
  const [authLoading, setAuthLoading] = useState<boolean>(isSupabaseConfigured);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [authMode, setAuthMode] = useState<'password' | 'magic'>('password');
  const [googleBusy, setGoogleBusy] = useState(false);
  const [emailBusy, setEmailBusy] = useState(false);
  const [authMessage, setAuthMessage] = useState<string | null>(null);
  const [authError, setAuthError] = useState<string | null>(null);

  const [shops, setShops] = useState<OwnedShop[]>([]);
  const [selectedShopId, setSelectedShopId] = useState<string>('');
  const [shopsLoading, setShopsLoading] = useState(false);
  const [subscriptionLoadError, setSubscriptionLoadError] = useState<string | null>(null);
  const [duration, setDuration] = useState<BillingDuration>('annual');
  const [checkoutBusyCode, setCheckoutBusyCode] = useState<string | null>(null);
  const [checkoutSuccess, setCheckoutSuccess] = useState<string | null>(null);
  const [checkoutError, setCheckoutError] = useState<string | null>(null);

  const lastLoadedUserRef = useRef<string | null>(null);
  const checkoutInFlightRef = useRef(false);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const loadOwnedShops = useCallback(async (userId: string, force = false) => {
    if (!supabase) return;
    if (!force && lastLoadedUserRef.current === userId) return;
    lastLoadedUserRef.current = userId;

    if (mountedRef.current) {
      setShopsLoading(true);
      setSubscriptionLoadError(null);
      setCheckoutError(null);
    }

    try {
      const { data: memberships, error: memErr } = await supabase
        .from('shop_members')
        .select('shop_id, role, shops ( id, name )')
        .eq('user_id', userId);

      if (memErr) throw memErr;

      const rows = (memberships ?? []) as unknown as {
        shop_id: string;
        role: string;
        shops: { id: string; name: string } | { id: string; name: string }[] | null;
      }[];

      const shopIds = rows.map((r) => r.shop_id);
      const subMap = new Map<string, ShopSubscriptionRow>();

      if (shopIds.length > 0) {
        const { data: subs, error: subErr } = await supabase
          .from('shop_subscriptions')
          .select(
            'shop_id, plan_code, status, current_period_end, grace_until, trial_ends_at, updated_at'
          )
          .in('shop_id', shopIds);

        if (subErr) {
          if (mountedRef.current) {
            setSubscriptionLoadError(
              'Could not verify your current pass status. Please tap Refresh before purchasing to avoid duplicate passes.'
            );
          }
        } else {
          for (const sub of (subs ?? []) as ShopSubscriptionRow[]) {
            subMap.set(sub.shop_id, sub);
          }
        }
      }

      const mapped: OwnedShop[] = rows.map((r) => {
        const shopObj = Array.isArray(r.shops) ? r.shops[0] : r.shops;
        return {
          id: r.shop_id,
          name: shopObj?.name || 'My Kirana Shop',
          role: r.role || 'member',
          subscription: subMap.get(r.shop_id) ?? null,
        };
      });

      if (mountedRef.current) {
        setShops(mapped);
        setSelectedShopId((prev) =>
          mapped.some((s) => s.id === prev) ? prev : (mapped[0]?.id ?? '')
        );
      }
    } catch (err) {
      lastLoadedUserRef.current = null;
      if (mountedRef.current) {
        setCheckoutError(
          err instanceof Error ? err.message : 'Unable to load your shop subscription right now.'
        );
      }
    } finally {
      if (mountedRef.current) {
        setShopsLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!supabase) {
      setAuthLoading(false);
      return;
    }

    let mounted = true;
    supabase.auth.getSession().then(({ data }) => {
      if (!mounted) return;
      setSession(data.session ?? null);
      setAuthLoading(false);
      if (data.session?.user?.id) {
        void loadOwnedShops(data.session.user.id);
      }
    });

    const { data: listener } = supabase.auth.onAuthStateChange((_event, nextSession) => {
      if (!mounted) return;
      setSession(nextSession);
      setGoogleBusy(false);
      setEmailBusy(false);
      if (nextSession?.user?.id) {
        void loadOwnedShops(nextSession.user.id);
      } else {
        lastLoadedUserRef.current = null;
        setShops([]);
        setSelectedShopId('');
        setCheckoutSuccess(null);
        setCheckoutError(null);
        setSubscriptionLoadError(null);
      }
    });

    return () => {
      mounted = false;
      listener.subscription.unsubscribe();
    };
  }, [loadOwnedShops]);

  const handleGoogleSignIn = async () => {
    if (!supabase) return;
    setGoogleBusy(true);
    setAuthError(null);
    setAuthMessage(null);
    const { error } = await supabase.auth.signInWithOAuth({
      provider: 'google',
      options: {
        redirectTo: `${window.location.origin}/manage-plan`,
      },
    });
    if (error && mountedRef.current) {
      setAuthError(error.message);
      setGoogleBusy(false);
    }
  };

  const handleEmailSignIn = async (e: FormEvent) => {
    e.preventDefault();
    if (!supabase) return;
    setEmailBusy(true);
    setAuthError(null);
    setAuthMessage(null);

    try {
      if (authMode === 'magic') {
        const { error } = await supabase.auth.signInWithOtp({
          email: email.trim(),
          options: { emailRedirectTo: `${window.location.origin}/manage-plan` },
        });
        if (error) throw error;
        if (mountedRef.current) {
          setAuthMessage(`Sign-in link sent to ${email.trim()}. Check your inbox to continue.`);
        }
      } else {
        const { error } = await supabase.auth.signInWithPassword({
          email: email.trim(),
          password,
        });
        if (error) throw error;
      }
    } catch (err) {
      if (mountedRef.current) {
        setAuthError(err instanceof Error ? err.message : 'Sign-in failed. Please try again.');
      }
    } finally {
      if (mountedRef.current) {
        setEmailBusy(false);
      }
    }
  };

  const handleSignOut = async () => {
    if (!supabase) return;
    await supabase.auth.signOut();
    lastLoadedUserRef.current = null;
    if (mountedRef.current) {
      setCheckoutSuccess(null);
      setCheckoutError(null);
      setSubscriptionLoadError(null);
    }
  };

  const toggleAuthMode = (nextMode: 'password' | 'magic') => {
    setAuthMode(nextMode);
    setAuthError(null);
    setAuthMessage(null);
  };

  const selectedShop = shops.find((s) => s.id === selectedShopId) ?? null;
  const isOwner = selectedShop?.role?.toLowerCase() === 'owner';
  const hasActiveFamily = isActiveFamilyPlan(selectedShop?.subscription ?? null);

  const handlePurchasePass = async (pass: PlanCatalogEntry) => {
    const client = supabase;
    if (!client || !session || !selectedShop) return;
    if (!isOwner) {
      setCheckoutError('Only the shop owner can purchase or upgrade a pass for this shop.');
      return;
    }
    if (subscriptionLoadError) {
      setCheckoutError('Please refresh your current pass status before starting checkout.');
      return;
    }
    if (hasActiveFamily && pass.mode === 'solo') {
      setCheckoutError(
        'Your shop currently has an active Family Pro pass. Wait until it expires before switching to Solo Pro so you do not lose Family multi-phone sync.'
      );
      return;
    }

    if (checkoutInFlightRef.current) return;
    checkoutInFlightRef.current = true;
    setCheckoutBusyCode(pass.code);
    setCheckoutError(null);
    setCheckoutSuccess(null);

    const releaseLock = () => {
      checkoutInFlightRef.current = false;
      if (mountedRef.current) {
        setCheckoutBusyCode(null);
      }
    };

    try {
      // Preflight refresh if the access token is expired or about to expire
      const expiresAtMs = (session.expires_at ?? 0) * 1000;
      if (!expiresAtMs || expiresAtMs - Date.now() < 60_000) {
        const { data: refreshed, error: refreshErr } = await client.auth.refreshSession();
        if (refreshErr || !refreshed.session) {
          throw new Error('Your sign-in session expired. Please sign out and sign in again.');
        }
        if (mountedRef.current) {
          setSession(refreshed.session);
        }
      }

      const { data: orderData, error: createErr } = await client.functions.invoke(
        'create-razorpay-subscription',
        {
          body: {
            shop_id: selectedShop.id,
            plan_code: pass.code,
          },
        }
      );

      if (createErr || !orderData?.order_id || !orderData?.key_id) {
        throw new Error(
          orderData?.error || createErr?.message || 'Could not start online checkout.'
        );
      }

      const loaded = await loadRazorpayCheckout();
      if (!loaded || !window.Razorpay) {
        throw new Error('Could not load secure checkout. Please check your internet connection.');
      }

      const rzp = new window.Razorpay({
        key: String(orderData.key_id),
        amount: Number(orderData.amount_paise),
        currency: String(orderData.currency || 'INR'),
        name: SITE.name,
        description: `${pass.tierName} · ${pass.label} (${selectedShop.name})`,
        order_id: String(orderData.order_id),
        prefill: {
          email: session.user.email ?? undefined,
        },
        theme: {
          color: '#1F4E3D',
        },
        handler: async (response) => {
          const paymentRef = response.razorpay_payment_id;
          try {
            const { data: verifyData, error: verifyErr } = await client.functions.invoke(
              'verify-razorpay-subscription',
              {
                body: {
                  shop_id: selectedShop.id,
                  order_id: response.razorpay_order_id,
                  payment_id: paymentRef,
                  signature: response.razorpay_signature,
                },
              }
            );

            if (verifyErr || !verifyData?.ok) {
              const reason =
                verifyData?.error || verifyErr?.message || 'Verification timed out.';
              throw new Error(
                `Payment received (Payment ID: ${paymentRef}), but activation could not be confirmed automatically (${reason}). Please refresh or email ${SITE.supportEmail} with Payment ID ${paymentRef}.`
              );
            }

            const newEnd = verifyData?.subscription?.current_period_end ?? null;
            if (mountedRef.current) {
              setCheckoutSuccess(
                `${pass.tierName} (${pass.label}) is now active for ${selectedShop.name} until ${formatDate(
                  newEnd
                )}. Open KiranaTap on your phone to sync automatically.`
              );
            }
            await loadOwnedShops(session.user.id, true);
          } catch (vErr) {
            const msg = vErr instanceof Error ? vErr.message : 'Payment verification failed.';
            if (mountedRef.current) {
              setCheckoutError(
                msg.includes(paymentRef)
                  ? msg
                  : `${msg} (Payment ID: ${paymentRef} — email ${SITE.supportEmail} if your plan does not activate.)`
              );
            }
          } finally {
            releaseLock();
          }
        },
        modal: {
          ondismiss: () => {
            releaseLock();
          },
        },
      });

      rzp.on('payment.failed', (failedResp) => {
        const desc = failedResp?.error?.description;
        if (mountedRef.current) {
          setCheckoutError(
            desc
              ? `Payment did not complete: ${desc}`
              : 'Payment did not complete. No plan was activated—please try again.'
          );
        }
        releaseLock();
      });

      rzp.open();
    } catch (err) {
      if (mountedRef.current) {
        setCheckoutError(err instanceof Error ? err.message : 'Checkout could not be started.');
      }
      releaseLock();
    }
  };

  const visiblePasses = PLAN_CATALOG.filter((p) => p.duration === duration);

  return (
    <section className="py-12 sm:py-16">
      <div className="mx-auto max-w-5xl px-4 sm:px-6 lg:px-8">
        <button
          type="button"
          onClick={() => onNavigate('/')}
          className="inline-flex min-h-[44px] items-center gap-1.5 text-sm font-bold text-emerald-deep hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to KiranaTap
        </button>

        <div className="mt-4 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <h1 className="text-3xl font-extrabold tracking-tight text-ink sm:text-4xl">
              Manage &amp; renew your shop pass
            </h1>
            <p className="mt-2 max-w-2xl text-base text-muted">
              Sign in with your KiranaTap shop owner account to check your expiry date, upgrade
              from Solo Pro to Family Pro, or renew early online.
            </p>
          </div>
          {session && (
            <button
              type="button"
              onClick={handleSignOut}
              className="inline-flex min-h-[44px] items-center gap-2 self-start rounded-full border border-outline bg-surface px-4 text-xs font-bold text-ink hover:border-ink"
            >
              <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
              Sign out ({session.user.email})
            </button>
          )}
        </div>

        {!isSupabaseConfigured && (
          <div className="mt-6 rounded-card border border-marigold/60 bg-marigold-tint p-5 text-sm text-marigold-ink">
            <p className="font-extrabold">Online pass portal temporarily unavailable</p>
            <p className="mt-1 leading-relaxed">
              You can renew or upgrade your pass directly inside the KiranaTap Android app under
              Settings &rarr; Plan, or email{' '}
              <a href={`mailto:${SITE.supportEmail}`} className="font-bold underline">
                {SITE.supportEmail}
              </a>{' '}
              for assistance.
            </p>
          </div>
        )}

        {/* Auth loading skeleton */}
        {authLoading && (
          <div
            aria-busy="true"
            aria-label="Checking sign-in status"
            className="mt-8 grid gap-8 lg:grid-cols-12"
          >
            <div className="animate-pulse rounded-card border border-border bg-surface p-6 shadow-card lg:col-span-6 sm:p-8">
              <div className="h-6 w-52 rounded-md bg-well" />
              <div className="mt-3 h-4 w-72 rounded-md bg-well" />
              <div className="mt-6 h-12 w-full rounded-full bg-well" />
              <div className="mt-6 space-y-4">
                <div className="h-11 w-full rounded-field bg-well" />
                <div className="h-11 w-full rounded-field bg-well" />
                <div className="h-12 w-full rounded-full bg-well" />
              </div>
            </div>
            <div className="animate-pulse rounded-card border border-border bg-well/60 p-6 lg:col-span-6 sm:p-8">
              <div className="h-5 w-48 rounded-md bg-border/60" />
              <div className="mt-4 space-y-3">
                <div className="h-4 w-full rounded-md bg-border/60" />
                <div className="h-4 w-5/6 rounded-md bg-border/60" />
                <div className="h-4 w-4/6 rounded-md bg-border/60" />
              </div>
            </div>
          </div>
        )}

        {/* Auth Card (when signed out) */}
        {!authLoading && !session && (
          <div className="mt-8 grid gap-8 lg:grid-cols-12">
            <div className="rounded-card border border-border bg-surface p-6 shadow-card lg:col-span-6 sm:p-8">
              <h2 className="text-xl font-extrabold text-ink">Sign in to your shop account</h2>
              <p className="mt-1.5 text-sm text-muted">
                Use the same Google or email account you signed into on the KiranaTap Android app.
              </p>

              <button
                type="button"
                disabled={!isSupabaseConfigured || googleBusy}
                onClick={handleGoogleSignIn}
                className="mt-6 flex min-h-[48px] w-full items-center justify-center gap-2 rounded-full bg-emerald-deep px-5 text-sm font-bold text-white transition-colors hover:bg-emerald-hover disabled:cursor-not-allowed disabled:opacity-55"
              >
                {googleBusy ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                ) : (
                  <span>Continue with Google</span>
                )}
              </button>

              <div className="my-5 flex items-center gap-3 text-xs font-semibold text-muted">
                <span className="h-px flex-1 bg-border" />
                <span>or with email</span>
                <span className="h-px flex-1 bg-border" />
              </div>

              <form onSubmit={handleEmailSignIn} className="space-y-4">
                <div>
                  <label htmlFor="portal-email" className="block text-xs font-bold text-ink">
                    Registered email address
                  </label>
                  <input
                    id="portal-email"
                    type="email"
                    required
                    disabled={!isSupabaseConfigured}
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="owner@yourshop.com"
                    className="mt-1.5 min-h-[44px] w-full rounded-field border border-outline bg-canvas px-3.5 text-sm text-ink placeholder:text-muted disabled:opacity-60"
                  />
                </div>

                {authMode === 'password' && (
                  <div>
                    <div className="flex items-center justify-between gap-2">
                      <label htmlFor="portal-password" className="block text-xs font-bold text-ink">
                        Password
                      </label>
                      <button
                        type="button"
                        onClick={() => toggleAuthMode('magic')}
                        className="text-xs font-bold text-emerald-deep hover:underline"
                      >
                        Forgot password? Use email link
                      </button>
                    </div>
                    <input
                      id="portal-password"
                      type="password"
                      required
                      disabled={!isSupabaseConfigured}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="Enter your password"
                      className="mt-1.5 min-h-[44px] w-full rounded-field border border-outline bg-canvas px-3.5 text-sm text-ink placeholder:text-muted disabled:opacity-60"
                    />
                  </div>
                )}

                <div className="flex flex-wrap items-center justify-between gap-2">
                  <button
                    type="submit"
                    disabled={!isSupabaseConfigured || emailBusy}
                    className="inline-flex min-h-[46px] items-center justify-center gap-2 rounded-full border border-ink bg-ink px-6 text-sm font-bold text-white transition-opacity hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    {emailBusy ? (
                      <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    ) : null}
                    {authMode === 'magic' ? 'Send one-click sign-in link' : 'Sign in'}
                  </button>

                  {authMode === 'magic' && (
                    <button
                      type="button"
                      onClick={() => toggleAuthMode('password')}
                      className="min-h-[44px] text-xs font-bold text-emerald-deep hover:underline"
                    >
                      Sign in with password instead
                    </button>
                  )}
                </div>

                {authMessage && (
                  <p
                    role="status"
                    className="rounded-field bg-emerald-tint px-3.5 py-2.5 text-xs font-semibold text-emerald-ink"
                  >
                    {authMessage}
                  </p>
                )}
                {authError && (
                  <p
                    role="alert"
                    className="rounded-field bg-udhaar-tint px-3.5 py-2.5 text-xs font-semibold text-udhaar-ink"
                  >
                    {authError}
                  </p>
                )}
              </form>
            </div>

            {/* Right info panel: What you can do here */}
            <div className="flex flex-col justify-between rounded-card border border-border bg-surface p-6 lg:col-span-6 sm:p-8">
              <div>
                <h2 className="text-xl font-extrabold text-ink">How web pass updates work</h2>
                <ul className="mt-4 space-y-3 text-sm text-ink">
                  <li className="flex items-start gap-2.5">
                    <Check
                      className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                      aria-hidden="true"
                    />
                    <span>
                      <strong>Upgrade Solo → Family anytime:</strong> Unlock multi-phone team sync
                      immediately on all devices signed into your shop.
                    </span>
                  </li>
                  <li className="flex items-start gap-2.5">
                    <Check
                      className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                      aria-hidden="true"
                    />
                    <span>
                      <strong>Early renewal stacks days:</strong> Buying a 30-day or 1-year pass
                      before expiry adds those days directly onto your current expiry date.
                    </span>
                  </li>
                  <li className="flex items-start gap-2.5">
                    <Check
                      className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                      aria-hidden="true"
                    />
                    <span>
                      <strong>Instant Android sync:</strong> Payment is verified automatically and
                      updates your Android app on its next sync.
                    </span>
                  </li>
                </ul>
              </div>

              <div className="mt-6 flex items-start gap-2.5 border-t border-border pt-4 text-xs text-muted">
                <ShieldCheck
                  className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                  aria-hidden="true"
                />
                <span>
                  Secure one-time checkout. No automatic bank debits (no AutoPay).
                </span>
              </div>
            </div>
          </div>
        )}

        {/* Authenticated Shop Pass Dashboard */}
        {session && (
          <div className="mt-8 space-y-6">
            {shopsLoading ? (
              <div
                aria-busy="true"
                aria-label="Loading shop pass status"
                className="space-y-6"
              >
                <div className="animate-pulse rounded-card border border-border bg-surface p-6 shadow-card">
                  <div className="flex items-center justify-between gap-4">
                    <div className="flex items-center gap-3">
                      <div className="h-11 w-11 rounded-field bg-well" />
                      <div className="space-y-2">
                        <div className="h-3 w-24 rounded bg-well" />
                        <div className="h-5 w-40 rounded bg-well" />
                      </div>
                    </div>
                    <div className="h-8 w-24 rounded-full bg-well" />
                  </div>
                  <div className="mt-6 grid gap-4 border-t border-border pt-5 sm:grid-cols-2">
                    <div className="space-y-2">
                      <div className="h-3 w-24 rounded bg-well" />
                      <div className="h-5 w-44 rounded bg-well" />
                    </div>
                    <div className="space-y-2">
                      <div className="h-3 w-20 rounded bg-well" />
                      <div className="h-5 w-36 rounded bg-well" />
                    </div>
                  </div>
                </div>
                <div className="grid gap-5 md:grid-cols-2">
                  <div className="h-72 animate-pulse rounded-card border border-border bg-surface p-6" />
                  <div className="h-72 animate-pulse rounded-card border border-border bg-surface p-6" />
                </div>
              </div>
            ) : shops.length === 0 ? (
              <div className="rounded-card border border-border bg-surface p-6">
                <h2 className="text-lg font-extrabold text-ink">No shop linked yet</h2>
                <p className="mt-2 text-sm text-muted">
                  Open the KiranaTap Android app, sign in with{' '}
                  <strong className="text-ink">{session.user.email}</strong>, and create or sync
                  your shop first. Then refresh this page to manage your pass online.
                </p>
                <button
                  type="button"
                  onClick={() => void loadOwnedShops(session.user.id, true)}
                  className="mt-4 inline-flex min-h-[44px] items-center gap-2 rounded-full bg-emerald-deep px-5 text-xs font-bold text-white hover:bg-emerald-hover"
                >
                  <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                  Refresh shops
                </button>
              </div>
            ) : (
              selectedShop && (
                <>
                  {/* Shop switcher + live pass status banner */}
                  <div className="rounded-card border border-border bg-surface p-6 shadow-card">
                    <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                      <div className="flex items-center gap-3">
                        <span className="inline-flex h-11 w-11 items-center justify-center rounded-field bg-emerald-tint text-emerald-deep">
                          <Store className="h-5 w-5" aria-hidden="true" />
                        </span>
                        <div>
                          <p className="text-xs font-bold text-muted">Selected shop</p>
                          {shops.length > 1 ? (
                            <select
                              aria-label="Choose shop"
                              value={selectedShop.id}
                              onChange={(e) => {
                                setSelectedShopId(e.target.value);
                                setCheckoutSuccess(null);
                                setCheckoutError(null);
                                setSubscriptionLoadError(null);
                              }}
                              className="mt-0.5 min-h-[40px] rounded-lg border border-outline bg-canvas px-2.5 text-base font-extrabold text-ink"
                            >
                              {shops.map((s) => (
                                <option key={s.id} value={s.id}>
                                  {s.name} ({s.role})
                                </option>
                              ))}
                            </select>
                          ) : (
                            <h2 className="text-xl font-extrabold text-ink">{selectedShop.name}</h2>
                          )}
                        </div>
                      </div>

                      <div className="flex flex-wrap items-center gap-2">
                        <span className="rounded-full bg-emerald-tint px-3 py-1 text-xs font-extrabold uppercase text-emerald-ink">
                          {subscriptionLoadError
                            ? 'status unavailable'
                            : selectedShop.subscription?.status || 'trial / free'}
                        </span>
                        <button
                          type="button"
                          onClick={() => void loadOwnedShops(session.user.id, true)}
                          className="inline-flex min-h-[44px] items-center gap-1.5 rounded-full border border-outline px-4 text-xs font-bold text-ink hover:border-ink"
                        >
                          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                          Refresh
                        </button>
                      </div>
                    </div>

                    {subscriptionLoadError ? (
                      <div
                        role="alert"
                        className="mt-5 flex items-start gap-2.5 rounded-field bg-udhaar-tint px-4 py-3 text-xs font-semibold text-udhaar-ink"
                      >
                        <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                        <span>{subscriptionLoadError}</span>
                      </div>
                    ) : (
                      <dl className="mt-6 grid gap-4 border-t border-border pt-5 sm:grid-cols-2">
                        <div>
                          <dt className="text-xs font-semibold text-muted">Current pass</dt>
                          <dd className="mt-1 text-sm font-extrabold text-ink">
                            {formatPlanLabel(selectedShop.subscription?.plan_code ?? null)}
                          </dd>
                        </div>
                        <div>
                          <dt className="text-xs font-semibold text-muted">Valid until</dt>
                          <dd className="tnum mt-1 text-sm font-extrabold text-ink">
                            {formatDate(
                              selectedShop.subscription?.current_period_end ??
                                selectedShop.subscription?.trial_ends_at ??
                                null
                            )}
                            {(() => {
                              const left = getDaysRemaining(
                                selectedShop.subscription?.current_period_end ??
                                  selectedShop.subscription?.trial_ends_at ??
                                  null
                              );
                              return left !== null ? ` (${left} days left)` : '';
                            })()}
                          </dd>
                        </div>
                      </dl>
                    )}

                    {!isOwner && (
                      <p className="mt-4 rounded-field bg-marigold-tint px-3.5 py-2.5 text-xs font-semibold text-marigold-ink">
                        You are signed in as a staff/family member for this shop. Only the shop
                        owner can purchase or upgrade passes.
                      </p>
                    )}
                  </div>

                  {checkoutSuccess && (
                    <div
                      role="status"
                      className="flex items-start gap-2.5 rounded-card border border-emerald-deep bg-emerald-tint p-4 text-sm font-semibold text-emerald-ink"
                    >
                      <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
                      <span>{checkoutSuccess}</span>
                    </div>
                  )}

                  {checkoutError && (
                    <div
                      role="alert"
                      className="flex items-start gap-2.5 rounded-card border border-udhaar bg-udhaar-tint p-4 text-sm font-semibold text-udhaar-ink"
                    >
                      <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
                      <span>{checkoutError}</span>
                    </div>
                  )}

                  {/* Pass purchase / upgrade selector */}
                  <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                    <h3 className="text-xl font-extrabold text-ink">
                      Choose a prepaid pass to renew or upgrade
                    </h3>
                    <div
                      role="group"
                      aria-label="Pass duration"
                      className="inline-flex self-start rounded-full border border-outline bg-surface p-1"
                    >
                      <button
                        type="button"
                        aria-pressed={duration === 'annual'}
                        onClick={() => setDuration('annual')}
                        className={`min-h-[44px] rounded-full px-4 text-xs font-bold transition-colors ${
                          duration === 'annual'
                            ? 'bg-emerald-deep text-white'
                            : 'text-muted hover:text-ink'
                        }`}
                      >
                        1-Year Pass (Save)
                      </button>
                      <button
                        type="button"
                        aria-pressed={duration === 'monthly'}
                        onClick={() => setDuration('monthly')}
                        className={`min-h-[44px] rounded-full px-4 text-xs font-bold transition-colors ${
                          duration === 'monthly'
                            ? 'bg-emerald-deep text-white'
                            : 'text-muted hover:text-ink'
                        }`}
                      >
                        30-Day Pass
                      </button>
                    </div>
                  </div>

                  <div className="grid gap-6 md:grid-cols-2">
                    {visiblePasses.map((pass) => {
                      const features = TIER_FEATURES[pass.mode];
                      const busy = checkoutBusyCode === pass.code;
                      const blockedDowngrade = hasActiveFamily && pass.mode === 'solo';
                      return (
                        <div
                          key={pass.code}
                          className={`flex flex-col justify-between rounded-card p-6 ${
                            pass.mode === 'family'
                              ? 'border-2 border-emerald-deep bg-surface shadow-card'
                              : 'border border-border bg-surface'
                          }`}
                        >
                          <div>
                            <div className="flex items-center justify-between gap-2">
                              <div>
                                <h4 className="text-xl font-extrabold text-ink">{pass.tierName}</h4>
                                <p className="text-xs font-semibold text-muted">
                                  {pass.deviceSummary}
                                </p>
                              </div>
                              {pass.savings && (
                                <span className="rounded-full bg-marigold-tint px-2.5 py-1 text-xs font-extrabold text-marigold-ink">
                                  {pass.savings}
                                </span>
                              )}
                            </div>

                            <div className="mt-4 flex items-baseline gap-2">
                              <span className="tnum text-3xl font-extrabold text-ink">
                                {pass.priceFormatted}
                              </span>
                              <span className="text-sm text-muted">
                                for {pass.durationDays} days ({pass.perDay})
                              </span>
                            </div>

                            <ul className="mt-4 space-y-2 text-sm text-ink">
                              {features.items.map((item) => (
                                <li key={item} className="flex items-start gap-2">
                                  <Check
                                    className="mt-0.5 h-4 w-4 shrink-0 text-emerald-deep"
                                    aria-hidden="true"
                                  />
                                  <span>{item}</span>
                                </li>
                              ))}
                            </ul>

                            {blockedDowngrade && (
                              <p className="mt-4 rounded-field bg-marigold-tint px-3 py-2 text-xs font-semibold text-marigold-ink">
                                Active Family Pro pass detected — renew Family Pro to keep multi-phone
                                sync, or wait until expiry to switch to Solo Pro.
                              </p>
                            )}
                          </div>

                          <button
                            type="button"
                            disabled={
                              !isOwner ||
                              Boolean(subscriptionLoadError) ||
                              blockedDowngrade ||
                              checkoutBusyCode !== null
                            }
                            onClick={() => void handlePurchasePass(pass)}
                            className="mt-6 inline-flex min-h-[48px] w-full items-center justify-center gap-2 rounded-full bg-emerald-deep px-5 text-sm font-bold text-white transition-colors hover:bg-emerald-hover disabled:cursor-not-allowed disabled:opacity-55"
                          >
                            {busy ? (
                              <>
                                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                                Opening payment...
                              </>
                            ) : blockedDowngrade ? (
                              <span>Available after Family Pro expires</span>
                            ) : (
                              <span>Pay {pass.priceFormatted}</span>
                            )}
                          </button>
                        </div>
                      );
                    })}
                  </div>
                </>
              )
            )}
          </div>
        )}
      </div>
    </section>
  );
}
