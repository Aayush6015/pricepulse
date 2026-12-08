import { useMemo, useState } from 'react';
import type { StoreListing, StoreName, WatchlistItem } from '../types/pricepulse';

interface WatchTicketCardProps {
  item: WatchlistItem;
  onUpdateTargetPrice: (item: WatchlistItem, nextTargetPrice: number) => Promise<void>;
  onRemoveItem: (item: WatchlistItem) => Promise<void>;
  onOpenTimeline: (item: WatchlistItem) => void;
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
  if (!isoTimestamp) return 'LIVE';
  const parsed = Date.parse(isoTimestamp);
  if (Number.isNaN(parsed)) return 'LIVE';
  const diffMinutes = Math.max(1, Math.floor((Date.now() - parsed) / 60000));
  if (diffMinutes < 60) return `${String(diffMinutes).padStart(2, '0')}M AGO`;
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) return `${String(diffHours).padStart(2, '0')}H AGO`;
  const diffDays = Math.floor(diffHours / 24);
  return `${String(diffDays).padStart(2, '0')}D AGO`;
}

export function WatchTicketCard({
  item,
  onUpdateTargetPrice,
  onRemoveItem,
  onOpenTimeline,
}: WatchTicketCardProps) {
  const [editingTarget, setEditingTarget] = useState(false);
  const [targetDraft, setTargetDraft] = useState(String(item.targetPrice));
  const [savingTarget, setSavingTarget] = useState(false);
  const [confirmRemove, setConfirmRemove] = useState(false);
  const [removing, setRemoving] = useState(false);

  const sortedListings = useMemo(() => {
    const copy = [...item.storeListings];
    copy.sort((a, b) => {
      if (a.listingId === item.bestListingId) return -1;
      if (b.listingId === item.bestListingId) return 1;
      if (a.inStock !== b.inStock) return a.inStock ? -1 : 1;
      return a.currentPrice - b.currentPrice;
    });
    return copy;
  }, [item.storeListings, item.bestListingId]);

  const lowestListing: StoreListing | undefined = sortedListings[0];
  const baselinePrice = lowestListing ? lowestListing.currentPrice : item.lowestCurrentPrice;

  const avgDelta = useMemo(() => {
    if (!item.movingAvg90 || item.movingAvg90 <= 0) {
      return { text: 'AT 90D BASELINE', isHike: false };
    }
    const pct = Math.round(((item.lowestCurrentPrice - item.movingAvg90) / item.movingAvg90) * 100);
    if (pct < 0) {
      return { text: `↓ ${String(Math.abs(pct)).padStart(2, '0')}% VS 90D AVG`, isHike: false };
    }
    if (pct > 0) {
      return { text: `↑ ${String(pct).padStart(2, '0')}% VS 90D AVG`, isHike: true };
    }
    return { text: '00% VS 90D AVG', isHike: false };
  }, [item.lowestCurrentPrice, item.movingAvg90]);

  const stamp = useMemo(() => {
    if (item.targetMet) {
      return {
        label: 'TARGET MET',
        className: 'bg-primary-container text-on-primary-container',
      };
    }
    if (avgDelta.isHike) {
      return {
        label: 'PRICE HIKE',
        className: 'bg-error text-on-error',
      };
    }
    return {
      label: 'WATCHING',
      className: 'bg-surface-container text-on-surface',
    };
  }, [item.targetMet, avgDelta.isHike]);

  const handleSaveTarget = async (e: React.FormEvent) => {
    e.preventDefault();
    const numeric = Number(targetDraft);
    if (Number.isNaN(numeric) || numeric <= 0) return;

    setSavingTarget(true);
    try {
      await onUpdateTargetPrice(item, numeric);
      setEditingTarget(false);
    } finally {
      setSavingTarget(false);
    }
  };

  const handleRemoveClick = async () => {
    if (!confirmRemove) {
      setConfirmRemove(true);
      setTimeout(() => setConfirmRemove(false), 3500);
      return;
    }
    setRemoving(true);
    try {
      await onRemoveItem(item);
    } finally {
      setRemoving(false);
    }
  };

  const ticketSerial = `TKT-${String(item.itemId).padStart(3, '0')}`;

  return (
    <article className="h-full bg-surface-container border-[1.5px] border-outline hard-shadow-md flex flex-col justify-between">
      {/* Upper Ticket Metadata */}
      <div className="p-4 flex items-start justify-between gap-4">
        <div className="flex flex-col gap-1 min-w-0">
          <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant">
            {item.brand.toUpperCase()} // {ticketSerial}
          </span>
          <h2 className="font-headline text-[18px] leading-[23px] font-bold tracking-[-0.02em] text-on-surface line-clamp-2">
            {item.canonicalName}
          </h2>
        </div>

        <span
          className={`inline-flex items-center px-2.5 py-1 rounded-[2px] border-[1.5px] border-outline font-mono text-[11px] font-bold tracking-[0.05em] uppercase -rotate-2 shrink-0 ${stamp.className}`}
        >
          {stamp.label}
        </span>
      </div>

      {/* Dashed Perforation Tear Line with Semi-Circular Punch-Hole Notches */}
      <div className="relative flex items-center">
        <span
          aria-hidden="true"
          className="w-3 h-5 bg-surface border-[1.5px] border-outline border-l-0 rounded-r-full -ml-[1.5px]"
        />
        <div className="flex-1 border-t border-dashed border-outline mx-1" />
        <span
          aria-hidden="true"
          className="w-3 h-5 bg-surface border-[1.5px] border-outline border-r-0 rounded-l-full -mr-[1.5px]"
        />
      </div>

      {/* Price Stub & Mini Ticker Tape */}
      <div className="p-4 flex flex-col gap-4 flex-1 justify-between">
        <div className="flex flex-wrap items-end justify-between gap-2">
          <div className="flex flex-col gap-1">
            <span className="font-display text-[34px] leading-[38px] font-extrabold tracking-[-0.03em] text-on-surface tabular-nums">
              {formatInr(item.lowestCurrentPrice)}
            </span>
            <span
              className={`font-mono text-[12px] font-bold tracking-[0.03em] tabular-nums ${
                avgDelta.isHike ? 'text-error' : 'text-on-surface-variant'
              }`}
            >
              {avgDelta.text}
            </span>
          </div>

          {/* Inline-Editable Target Box */}
          {editingTarget ? (
            <form onSubmit={handleSaveTarget} className="flex items-center gap-1">
              <input
                type="number"
                min="1"
                step="any"
                value={targetDraft}
                onChange={(e) => setTargetDraft(e.target.value)}
                autoFocus
                className="w-24 px-2 py-1 bg-surface-container border-[1.5px] border-outline font-mono text-[12px] font-bold text-on-surface tabular-nums focus:border-primary focus:outline-none"
              />
              <button
                type="submit"
                disabled={savingTarget}
                className="px-2 py-1 bg-primary border border-outline font-mono text-[11px] font-bold uppercase text-on-primary cursor-pointer"
              >
                {savingTarget ? '...' : 'OK'}
              </button>
              <button
                type="button"
                onClick={() => {
                  setEditingTarget(false);
                  setTargetDraft(String(item.targetPrice));
                }}
                className="px-1.5 py-1 bg-surface-container-low border border-outline font-mono text-[11px] font-bold uppercase text-on-surface cursor-pointer"
              >
                X
              </button>
            </form>
          ) : (
            <button
              type="button"
              onClick={() => {
                setTargetDraft(String(item.targetPrice));
                setEditingTarget(true);
              }}
              title="Click to edit target price"
              className="px-2.5 py-1 bg-surface-container-low border border-outline hover:bg-primary-container transition-colors duration-[80ms] ease-linear cursor-pointer"
            >
              <span className="font-mono text-[12px] font-bold tracking-[0.03em] text-on-surface tabular-nums">
                TARGET {formatInr(item.targetPrice)}
              </span>
            </button>
          )}
        </div>

        {/* Mini Ticker Tape Comparison Strip */}
        <div className="border-[1.5px] border-outline divide-y divide-outline">
          {sortedListings.map((listing, idx) => {
            const isWinner = listing.listingId === item.bestListingId || idx === 0;
            const spread = Math.round(listing.currentPrice - baselinePrice);

            return (
              <a
                key={listing.listingId}
                href={listing.canonicalUrl}
                target="_blank"
                rel="noreferrer"
                className={`px-3 py-2 flex items-center justify-between gap-2 transition-colors duration-[80ms] ease-linear ${
                  isWinner
                    ? 'bg-primary-container text-on-primary-container hover:brightness-95'
                    : 'bg-surface-container text-on-surface hover:bg-surface-container-low'
                }`}
              >
                <div className="flex items-center gap-2 min-w-0">
                  <span
                    aria-hidden="true"
                    className={`w-2 h-2 rounded-full shrink-0 ${
                      listing.inStock ? 'bg-on-surface' : 'bg-error'
                    }`}
                  />
                  <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase truncate">
                    {STORE_LABELS[listing.storeName] ?? listing.storeName}
                  </span>
                  <span
                    className={`font-mono text-[11px] font-medium tabular-nums shrink-0 ${
                      isWinner ? 'text-on-primary-container' : 'text-on-surface-variant'
                    }`}
                  >
                    {formatRelativeAge(listing.lastCheckedAt)}
                  </span>
                </div>

                <div className="flex items-center gap-2 shrink-0">
                  {isWinner ? (
                    <span className="px-1.5 py-0.5 bg-on-surface text-primary-container font-mono text-[11px] font-bold tracking-[0.04em] uppercase">
                      BEST
                    </span>
                  ) : !listing.inStock ? (
                    <span className="font-mono text-[11px] font-bold text-error uppercase">
                      OUT OF STOCK
                    </span>
                  ) : spread > 0 ? (
                    <span className="font-mono text-[11px] font-medium text-on-surface-variant tabular-nums">
                      +{formatInr(spread)} VS LOWEST
                    </span>
                  ) : null}

                  <span className="font-mono text-[13px] font-bold tabular-nums">
                    {formatInr(listing.currentPrice)}
                  </span>
                </div>
              </a>
            );
          })}
        </div>

        {/* Ticket Footer Links */}
        <footer className="pt-3 border-t border-outline flex items-center justify-between gap-2">
          <button
            type="button"
            onClick={() => onOpenTimeline(item)}
            className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface hover:text-primary transition-colors duration-[80ms] ease-linear cursor-pointer"
          >
            OPEN TIMELINE →
          </button>

          <button
            type="button"
            onClick={handleRemoveClick}
            disabled={removing}
            className={`font-mono text-[12px] font-bold tracking-[0.04em] uppercase transition-colors duration-[80ms] ease-linear cursor-pointer ${
              confirmRemove
                ? 'px-2 py-0.5 bg-error border border-outline text-on-error'
                : 'text-on-surface-variant hover:text-on-surface'
            }`}
          >
            {removing ? 'REMOVING...' : confirmRemove ? 'CONFIRM REMOVE?' : 'REMOVE'}
          </button>
        </footer>
      </div>
    </article>
  );
}