import { useState } from 'react';

interface WorkspaceDispatchGateProps {
  loading: boolean;
  error: { code: string; message: string; status?: number } | null;
  onSubmitEmail: (email: string) => Promise<void>;
}

export function WorkspaceDispatchGate({
  loading,
  error,
  onSubmitEmail,
}: WorkspaceDispatchGateProps) {
  const [email, setEmail] = useState('');
  const [localError, setLocalError] = useState<{ code: string; message: string; status?: number } | null>(null);

  const activeError = localError ?? error;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = email.trim();
    if (!trimmed || !trimmed.includes('@') || !trimmed.includes('.')) {
      setLocalError({
        code: 'ERR_INPUT',
        message: 'ENTER A VALID EMAIL LIKE KUCHBHI@KISIKA.COM',
        status: 400,
      });
      return;
    }

    setLocalError(null);
    await onSubmitEmail(trimmed);
  };

  return (
    <main className="swiss-grid-bg min-h-screen w-full flex items-center justify-center px-4 py-8">
      <section className="w-full max-w-[440px]">
        <article className="bg-surface-container border-2 border-outline hard-shadow-lg flex flex-col">
          {/* Top Header Strip */}
          <header className="px-4 py-4 border-b-2 border-outline bg-surface-container-low flex items-center justify-between gap-2">
            <h1 className="font-headline text-[24px] leading-none font-extrabold tracking-[-0.03em] text-on-surface uppercase">
              PRICEPULSE
            </h1>
            <span className="px-2 py-1 bg-surface-container border border-outline text-on-surface shrink-0">
              <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase tabular-nums">
                SYS.V1 // INR TRACKER
              </span>
            </span>
          </header>

          {/* Dashed Tear-Off Divider with Semi-Circular Punch-Hole Notches */}
          <div className="relative flex items-center bg-surface-container">
            <span
              aria-hidden="true"
              className="w-3 h-5 bg-surface border-2 border-outline border-l-0 rounded-r-full -ml-[2px]"
            />
            <div className="flex-1 border-t border-dashed border-outline mx-1" />
            <span
              aria-hidden="true"
              className="w-3 h-5 bg-surface border-2 border-outline border-r-0 rounded-l-full -mr-[2px]"
            />
          </div>

          {/* Form Body */}
          <form onSubmit={handleSubmit} className="p-6 flex flex-col gap-4" noValidate>
            <p className="font-mono text-[13px] font-medium leading-[18px] text-on-surface-variant">
              DISPATCH TERMINAL FOR AMAZON.IN, FLIPKART, MYNTRA &amp; THE SOULED STORE.
            </p>

            <label className="flex flex-col gap-1.5">
              <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface">
                OPERATOR EMAIL
              </span>
              <input
                type="email"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  if (localError) setLocalError(null);
                }}
                placeholder="insaan@example.com"
                autoComplete="email"
                disabled={loading}
                className="w-full px-3 py-2.5 bg-surface-container border-[1.5px] border-outline font-mono text-[13px] font-medium text-on-surface placeholder:text-on-surface-variant focus:border-primary focus:outline-none disabled:opacity-60"
              />
            </label>

            <button
              type="submit"
              disabled={loading}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-3 bg-primary border-2 border-outline hard-shadow-md text-on-primary font-mono text-[13px] font-bold tracking-[0.04em] uppercase hover:bg-on-surface hover:text-surface-container active:translate-x-[2px] active:translate-y-[2px] transition-colors duration-[80ms] ease-linear disabled:opacity-60 cursor-pointer"
            >
              <span>{loading ? 'CONNECTING TERMINAL...' : 'ENTER WORKSPACE →'}</span>
            </button>

            {activeError && (
              <div
                role="alert"
                className="px-3 py-2 bg-error border-[1.5px] border-outline text-on-error flex items-center justify-between gap-2"
              >
                <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase">
                  {activeError.code} // {activeError.message}
                </span>
                {activeError.status && (
                  <span className="font-mono text-[11px] font-bold tabular-nums shrink-0">
                    [{activeError.status}]
                  </span>
                )}
              </div>
            )}
          </form>

          {/* Ticket Serial Footer */}
          <footer className="px-6 py-2 border-t border-outline bg-surface-container-low flex items-center justify-between gap-2">
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] text-on-surface-variant tabular-nums">
              CURRENCY: INR (₹)
            </span>
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] text-on-surface-variant tabular-nums">
              POLL: 4 STORES LIVE
            </span>
          </footer>
        </article>
      </section>
    </main>
  );
}