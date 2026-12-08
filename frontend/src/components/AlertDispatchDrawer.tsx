import { useEffect, useMemo, useState } from 'react';
import type { PriceAlert, StoreName, WatchlistItem } from '../types/pricepulse';

interface AlertDispatchDrawerProps {
  open: boolean;
  alerts: PriceAlert[];
  items: WatchlistItem[];
  onClose: () => void;
  onMarkRead: (alertId: number) => Promise<void>;
  onMarkAllRead: () => Promise<void>;
  onSelectWatchlistItem?: (watchlistItemId: number) => void;
}

const STORE_LABELS: Record<StoreName, string> = {
  AMAZON: 'AMAZON.IN',
  FLIPKART: 'FLIPKART',
  MYNTRA: 'MYNTRA',
  AJIO: 'AJIO',
  SOULED_STORE: 'SOULED STORE',
};

function formatInr(amount: number): string {
  return `₹${Math.round(amount).toLocaleString('en-IN')}`;
}

function formatRelativeAge(isoTimestamp?: string): string {
  if (!isoTimestamp) return 'JUST NOW';
  const parsed = Date.parse(isoTimestamp);
  if (Number.isNaN(parsed)) return 'JUST NOW';
  const diffMinutes = Math.max(1, Math.floor((Date.now() - parsed) / 60000));
  if (diffMinutes < 60) return `${String(diffMinutes).padStart(2, '0')}M AGO`;
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) return `${String(diffHours).padStart(2, '0')}H AGO`;
  const diffDays = Math.floor(diffHours / 24);
  return `${String(diffDays).padStart(2, '0')}D AGO`;
}

export function AlertDispatchDrawer({
  open,
  alerts,
  items,
  onClose,
  onMarkRead,
  onMarkAllRead,
  onSelectWatchlistItem,
}: AlertDispatchDrawerProps) {
  const [markingIds, setMarkingIds] = useState<Record<number, boolean>>({});
  const [markingAll, setMarkingAll] = useState(false);

  useEffect(() => {
    if (!open) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, onClose]);

  const itemLookup = useMemo(() => {
    const map = new Map<number, WatchlistItem>();
    for (const item of items) {
      map.set(item.itemId, item);
    }
    return map;
  }, [items]);

  const unreadAlerts = useMemo(() => {
    const copy = alerts.filter((a) => !a.read);
    copy.sort((a, b) => {
      const tsA = Date.parse(a.createdAt || '');
      const tsB = Date.parse(b.createdAt || '');
      if (!Number.isNaN(tsA) && !Number.isNaN(tsB)) return tsB - tsA;
      return b.id - a.id;
    });
    return copy;
  }, [alerts]);

  if (!open) return null;

  const unreadCount = unreadAlerts.length;

  const handleTearStub = async (alertId: number) => {
    setMarkingIds((prev) => ({ ...prev, [alertId]: true }));
    try {
      await onMarkRead(alertId);
    } finally {
      setMarkingIds((prev) => {
        const next = { ...prev };
        delete next[alertId];
        return next;
      });
    }
  };

  const handleMarkAll = async () => {
    if (unreadCount === 0) return;
    setMarkingAll(true);
    try {
      await onMarkAllRead();
    } finally {
      setMarkingAll(false);
    }
  };

  return (
    <>
      <div
        onClick={onClose}
        aria-hidden="true"
        className="fixed inset-0 bg-on-surface/30 z-40"
      />

      <aside
        aria-label="Drop Dispatches"
        className="fixed top-0 right-0 bottom-0 z-50 w-full max-w-[440px] bg-surface border-l-2 border-outline flex flex-col"
      >
        <header className="p-6 border-b-2 border-outline bg-surface-container-low flex flex-col gap-2 shrink-0">
          <div className="flex items-start justify-between gap-2">
            <h1 className="font-headline text-[16px] leading-[22px] font-bold tracking-[-0.02em] text-on-surface uppercase">
              DROP DISPATCHES [{String(unreadCount).padStart(2, '0')} UNREAD]
            </h1>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close dispatch drawer"
              className="inline-flex items-center justify-center w-8 h-8 bg-surface-container border border-outline text-on-surface hover:bg-primary-container transition-colors duration-[80ms] ease-linear shrink-0 cursor-pointer"
            >
              <span className="font-mono text-[14px] font-bold leading-none">X</span>
            </button>
          </div>

          <div className="flex items-center justify-between gap-2">
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant">
              INR TARGET TRIGGERS
            </span>
            <button
              type="button"
              onClick={handleMarkAll}
              disabled={unreadCount === 0 || markingAll}
              className="underline font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface hover:text-primary disabled:opacity-40 disabled:no-underline transition-colors duration-[80ms] ease-linear cursor-pointer"
            >
              {markingAll ? 'CLEARING...' : 'MARK ALL READ'}
            </button>
          </div>
        </header>

        <div className="p-4 flex-1 overflow-y-auto flex flex-col gap-4">
          {unreadAlerts.length === 0 ? (
            <div className="bg-surface-container border-[1.5px] border-dashed border-outline p-8 text-center flex flex-col items-center gap-2 my-auto">
              <p className="font-headline text-[16px] font-bold uppercase text-on-surface">
                NO UNREAD DISPATCHES
              </p>
              <p className="font-mono text-[12px] text-on-surface-variant">
                WHEN ANY TRACKED STORE DROPS TO OR BELOW YOUR TARGET INR PRICE, ITS PERFORATED STUB APPEARS HERE.
              </p>
            </div>
          ) : (
            unreadAlerts.map((alert) => {
              const matchedItem = itemLookup.get(alert.watchlistItemId);
              const matchedListing = matchedItem?.storeListings.find(
                (l) => l.storeName === alert.storeName
              );

              const title =
                alert.canonicalName ||
                matchedItem?.canonicalName ||
                `Watchlist Item #${alert.watchlistItemId}`;

              const storeHref =
                matchedListing?.canonicalUrl ||
                matchedItem?.storeListings[0]?.canonicalUrl;

              const timestamp = alert.createdAt;
              const storeLabel = STORE_LABELS[alert.storeName] ?? alert.storeName;
              const savedAmount = Math.round(alert.targetPrice - alert.triggeredPrice);
              const isBusy = Boolean(markingIds[alert.id]);

              return (
                <article
                  key={alert.id}
                  style={{
                    borderLeftWidth: '6px',
                    borderLeftColor: '#D4FF00',
                    boxShadow: '4px 4px 0px #141413',
                  }}
                  className="bg-surface-container border-t-[1.5px] border-r-[1.5px] border-b-[1.5px] border-outline flex flex-col shrink-0"
                >
                  <div className="p-4 flex flex-col gap-2">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant tabular-nums">
                        {storeLabel} // {formatRelativeAge(timestamp)}
                      </span>
                      <span
                        className="w-2.5 h-2.5 rounded-full bg-primary-container border border-outline shrink-0"
                        aria-label="Unread"
                      />
                    </div>

                    <h2 className="font-headline text-[16px] leading-[22px] font-bold tracking-[-0.02em] text-on-surface">
                      {title}
                    </h2>

                    <div className="flex flex-wrap items-center gap-2 pt-1">
                      <span className="font-mono text-[14px] font-bold text-on-surface uppercase tabular-nums">
                        DROPPED TO {formatInr(alert.triggeredPrice)}
                      </span>
                      <span className="font-mono text-[12px] font-medium text-on-surface-variant uppercase tabular-nums">
                        TARGET {formatInr(alert.targetPrice)}
                      </span>
                      {savedAmount > 0 && (
                        <span className="px-2 py-0.5 bg-primary-container border border-outline text-on-primary-container font-mono text-[11px] font-bold uppercase tabular-nums">
                          SAVED {formatInr(savedAmount)}
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="border-t border-dashed border-outline mx-4" />

                  <footer className="px-4 py-2 flex items-center justify-between gap-2">
                    {storeHref ? (
                      <a
                        href={storeHref}
                        target="_blank"
                        rel="noreferrer"
                        className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface hover:text-primary transition-colors duration-[80ms] ease-linear"
                      >
                        OPEN STORE ↗
                      </a>
                    ) : (
                      <button
                        type="button"
                        onClick={() => {
                          onClose();
                          onSelectWatchlistItem?.(alert.watchlistItemId);
                        }}
                        className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface hover:text-primary transition-colors duration-[80ms] ease-linear cursor-pointer"
                      >
                        OPEN TIMELINE →
                      </button>
                    )}

                    <button
                      type="button"
                      onClick={() => handleTearStub(alert.id)}
                      disabled={isBusy}
                      className="px-2.5 py-1 bg-surface-container-low border border-outline text-on-surface hover:bg-primary-container transition-colors duration-[80ms] ease-linear font-mono text-[11px] font-bold tracking-[0.04em] uppercase disabled:opacity-50 cursor-pointer"
                    >
                      {isBusy ? 'TEARING...' : 'TEAR & MARK READ'}
                    </button>
                  </footer>
                </article>
              );
            })
          )}
        </div>
      </aside>
    </>
  );
}