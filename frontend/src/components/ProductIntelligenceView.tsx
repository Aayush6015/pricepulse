import { useEffect, useMemo, useRef, useState } from 'react';
import { pricePulseApi } from '../api/client';
import type {
  PriceSnapshotPoint,
  StoreListing,
  StoreName,
  WatchlistItem,
} from '../types/pricepulse';

interface ProductIntelligenceViewProps {
  item: WatchlistItem;
  containerName: string;
  onBack: () => void;
  onUpdateTargetPrice: (item: WatchlistItem, nextTargetPrice: number) => Promise<void>;
  userEmail: string;
}

type TimeframeRange = '7D' | '30D' | '90D' | 'ALL';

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

function formatShortDate(isoTimestamp: string): string {
  const d = new Date(isoTimestamp);
  if (Number.isNaN(d.getTime())) return 'LIVE';
  return d
    .toLocaleDateString('en-GB', { day: '2-digit', month: 'short' })
    .toUpperCase();
}

function formatAuditTimestamp(isoTimestamp: string): string {
  const d = new Date(isoTimestamp);
  if (Number.isNaN(d.getTime())) return isoTimestamp;
  const datePart = d.toLocaleDateString('en-CA');
  const timePart = d.toLocaleTimeString('en-GB', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
  return `${datePart} ${timePart}`;
}

function computeNiceAxis(low: number, high: number, intervals = 4) {
  const rawRange = Math.max(high - low, Math.max(low * 0.25, 40));
  const roughStep = rawRange / intervals;
  const magnitude = Math.pow(10, Math.floor(Math.log10(roughStep)));
  const residual = roughStep / magnitude;

  let niceMultiplier = 1;
  if (residual > 5) niceMultiplier = 10;
  else if (residual > 2.5) niceMultiplier = 5;
  else if (residual > 2) niceMultiplier = 2.5;
  else if (residual > 1) niceMultiplier = 2;

  const step = Math.max(5, niceMultiplier * magnitude);
  const minY = Math.max(0, Math.floor(low / step) * step);
  let maxY = Math.ceil(high / step) * step;
  if (maxY <= minY) maxY = minY + step * intervals;

  const totalSteps = Math.max(intervals, Math.round((maxY - minY) / step));
  maxY = minY + totalSteps * step;

  const ticks: number[] = [];
  for (let i = totalSteps; i >= 0; i--) {
    ticks.push(Math.round(minY + i * step));
  }
  return { minY, maxY, step, ticks };
}

export function ProductIntelligenceView({
  item,
  containerName,
  onBack,
  onUpdateTargetPrice,
}: ProductIntelligenceViewProps) {
  const [history, setHistory] = useState<PriceSnapshotPoint[]>([]);
  const [loadingHistory, setLoadingHistory] = useState(true);
  const [timeframe, setTimeframe] = useState<TimeframeRange>('90D');
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);

  const [dialTarget, setDialTarget] = useState<number>(Math.round(item.targetPrice));
  const [savingDial, setSavingDial] = useState(false);
  const [dialSavedFeedback, setDialSavedFeedback] = useState(false);
  const [isDraggingDial, setIsDraggingDial] = useState(false);
  const rulerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    setDialTarget(Math.round(item.targetPrice));
  }, [item.itemId, item.targetPrice]);

  useEffect(() => {
    let cancelled = false;
    setLoadingHistory(true);
    setHoveredIdx(null);

    pricePulseApi
      .getProductHistory(item.canonicalProductId)
      .then((points) => {
        if (!cancelled) {
          const sorted = [...points].sort(
            (a, b) => Date.parse(a.recordedAt) - Date.parse(b.recordedAt)
          );
          setHistory(sorted);
        }
      })
      .catch(() => {
        if (!cancelled) setHistory([]);
      })
      .finally(() => {
        if (!cancelled) setLoadingHistory(false);
      });

    return () => {
      cancelled = true;
    };
  }, [item.canonicalProductId]);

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

  const bestListing: StoreListing | undefined = sortedListings[0];
  const baselinePrice = bestListing ? bestListing.currentPrice : item.lowestCurrentPrice;

  const chartPoints = useMemo(() => {
    const now = Date.now();
    const cutoffMs: Record<TimeframeRange, number> = {
      '7D': 7 * 86400_000,
      '30D': 30 * 86400_000,
      '90D': 90 * 86400_000,
      ALL: Number.MAX_SAFE_INTEGER,
    };

    const filtered = history.filter((pt) => {
      const ts = Date.parse(pt.recordedAt);
      if (Number.isNaN(ts)) return true;
      return now - ts <= cutoffMs[timeframe];
    });

    if (filtered.length > 0) return filtered;

    return sortedListings.map((l) => ({
      listingId: l.listingId,
      storeName: l.storeName,
      price: l.currentPrice,
      inStock: l.inStock,
      recordedAt: l.lastCheckedAt || new Date().toISOString(),
    }));
  }, [history, timeframe, sortedListings]);

  const allTimeLow = useMemo(() => {
    if (history.length === 0) return item.lowestCurrentPrice;
    return Math.min(item.lowestCurrentPrice, ...history.map((h) => h.price));
  }, [history, item.lowestCurrentPrice]);

  const isAllTimeLow = item.lowestCurrentPrice <= allTimeLow;

  // Compute chart domain & dial bounds strictly around the product's price band
  const { minY, maxY, yTicks, dialMin, dialMax, dialStep } = useMemo(() => {
    const observedPrices = [
      ...chartPoints.map((p) => p.price),
      item.lowestCurrentPrice,
      item.movingAvg90,
    ].filter((v): v is number => typeof v === 'number' && v > 0);

    const obsMin = observedPrices.length > 0 ? Math.min(...observedPrices) : 100;
    const obsMax = observedPrices.length > 0 ? Math.max(...observedPrices) : 1000;

    // Only expand the chart domain to include dialTarget if it is within a realistic band (40% to 150%)
    const targetWithinBand = dialTarget >= obsMin * 0.4 && dialTarget <= obsMax * 1.5;
    const effectiveMin = targetWithinBand ? Math.min(obsMin, dialTarget) : obsMin;
    const effectiveMax = targetWithinBand ? Math.max(obsMax, dialTarget) : obsMax;

    const spread = effectiveMax - effectiveMin;
    const pad = spread > 0 ? spread * 0.15 : effectiveMin * 0.15;
    const low = Math.max(10, effectiveMin - pad);
    const high = effectiveMax + pad;

    const axis = computeNiceAxis(low, high, 4);

    // Tactile ruler spans 50% of lowest observed price up to 120% of highest observed price
    const computedDialMin = Math.max(10, Math.floor((obsMin * 0.5) / axis.step) * axis.step);
    const computedDialMax = Math.max(
      computedDialMin + axis.step,
      Math.ceil((obsMax * 1.2) / axis.step) * axis.step
    );
    const step = Math.max(5, Math.round(axis.step / 10));

    return {
      minY: axis.minY,
      maxY: axis.maxY,
      yTicks: axis.ticks,
      dialMin: computedDialMin,
      dialMax: computedDialMax,
      dialStep: step,
    };
  }, [chartPoints, item.lowestCurrentPrice, item.movingAvg90, dialTarget]);

  const chartLeft = 72;
  const chartRight = 584;
  const chartTop = 20;
  const chartBottom = 180;
  const plotWidth = chartRight - chartLeft;
  const plotHeight = chartBottom - chartTop;

  const priceToY = (price: number) => {
    const ratio = (price - minY) / (maxY - minY);
    const clamped = Math.max(0, Math.min(1, ratio));
    return chartBottom - clamped * plotHeight;
  };

  const plottedNodes = useMemo(() => {
    if (chartPoints.length === 0) return [];
    if (chartPoints.length === 1) {
      const y = priceToY(chartPoints[0].price);
      return [
        { x: chartLeft, y, point: chartPoints[0] },
        { x: chartRight - 24, y, point: chartPoints[0] },
      ];
    }
    return chartPoints.map((pt, idx) => {
      const x = chartLeft + (idx / (chartPoints.length - 1)) * (plotWidth - 24);
      const y = priceToY(pt.price);
      return { x, y, point: pt };
    });
  }, [chartPoints, minY, maxY]);

  const stepPolylinePoints = useMemo(() => {
    if (plottedNodes.length === 0) return '';
    const coords: string[] = [`${plottedNodes[0].x},${plottedNodes[0].y}`];
    for (let i = 1; i < plottedNodes.length; i++) {
      const prev = plottedNodes[i - 1];
      const curr = plottedNodes[i];
      coords.push(`${curr.x},${prev.y}`);
      coords.push(`${curr.x},${curr.y}`);
    }
    return coords.join(' ');
  }, [plottedNodes]);

  const activeNode =
    plottedNodes.length > 0
      ? plottedNodes[
          hoveredIdx !== null && hoveredIdx < plottedNodes.length
            ? hoveredIdx
            : plottedNodes.length - 1
        ]
      : null;

  const activeDeltaPct = useMemo(() => {
    if (!activeNode || !item.movingAvg90 || item.movingAvg90 <= 0) return null;
    const pct = ((activeNode.point.price - item.movingAvg90) / item.movingAvg90) * 100;
    return `${pct > 0 ? '+' : ''}${pct.toFixed(1)}%`;
  }, [activeNode, item.movingAvg90]);

  const avgDeltaPct = useMemo(() => {
    if (!item.movingAvg90 || item.movingAvg90 <= 0) return '0.0%';
    const pct = ((item.lowestCurrentPrice - item.movingAvg90) / item.movingAvg90) * 100;
    if (pct < 0) return `↓ ${Math.abs(pct).toFixed(1)}%`;
    if (pct > 0) return `↑ ${pct.toFixed(1)}%`;
    return '0.0%';
  }, [item.lowestCurrentPrice, item.movingAvg90]);

  const updateDialFromClientY = (clientY: number) => {
    const el = rulerRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const relY = Math.max(0, Math.min(rect.height, clientY - rect.top));
    const ratio = 1 - relY / rect.height;
    const rawPrice = dialMin + ratio * (dialMax - dialMin);
    const snapped = Math.max(10, Math.round(rawPrice / dialStep) * dialStep);
    setDialTarget(snapped);
  };

  useEffect(() => {
    if (!isDraggingDial) return;
    const handleMove = (e: PointerEvent) => updateDialFromClientY(e.clientY);
    const handleUp = () => setIsDraggingDial(false);
    window.addEventListener('pointermove', handleMove);
    window.addEventListener('pointerup', handleUp);
    return () => {
      window.removeEventListener('pointermove', handleMove);
      window.removeEventListener('pointerup', handleUp);
    };
  });

  const handleSaveDialTarget = async () => {
    setSavingDial(true);
    try {
      await onUpdateTargetPrice(item, dialTarget);
      setDialSavedFeedback(true);
      setTimeout(() => setDialSavedFeedback(false), 3000);
    } finally {
      setSavingDial(false);
    }
  };

  const odometerChars = useMemo(() => {
    return formatInr(item.lowestCurrentPrice).split('');
  }, [item.lowestCurrentPrice]);

  const targetPercentDelta = useMemo(() => {
    if (item.lowestCurrentPrice <= 0) return 0;
    return Math.round(((item.lowestCurrentPrice - dialTarget) / item.lowestCurrentPrice) * 100);
  }, [item.lowestCurrentPrice, dialTarget]);

  const thresholdY = priceToY(dialTarget);
  const targetAboveChart = dialTarget > maxY;
  const targetBelowChart = dialTarget < minY;
  const dialBottomPct = Math.max(
    4,
    Math.min(92, ((dialTarget - dialMin) / (dialMax - dialMin)) * 100)
  );

  const listingTierById = useMemo(() => {
    const map: Record<number, string> = {};
    for (const l of item.storeListings) {
      map[l.listingId] = l.pollingTier;
    }
    return map;
  }, [item.storeListings]);

  const auditRows = useMemo(() => {
    return [...chartPoints].reverse().slice(0, 12);
  }, [chartPoints]);

  return (
    <div className="min-h-screen w-full flex flex-col lg:flex-row bg-surface text-on-surface">
      {/* Left Column (35% width, sticky) */}
      <aside className="w-full lg:w-[35%] shrink-0 bg-surface-container border-b-2 lg:border-b-0 lg:border-r-2 border-outline p-6 flex flex-col justify-between gap-6 lg:sticky lg:top-0 lg:min-h-screen">
        <div className="flex flex-col gap-4">
          <button
            type="button"
            onClick={onBack}
            className="self-start inline-flex items-center gap-1.5 font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface hover:text-primary transition-colors duration-[80ms] ease-linear cursor-pointer"
          >
            <span>← BACK TO {containerName.toUpperCase()}</span>
          </button>

          <div className="relative border-[1.5px] border-outline bg-surface p-5 flex flex-col justify-between min-h-[190px] swiss-grid-bg">
            <div className="flex items-start justify-between gap-2">
              <span
                className={`inline-flex items-center px-2.5 py-1 rounded-[2px] border-[1.5px] border-outline font-mono text-[11px] font-bold tracking-[0.05em] uppercase -rotate-2 ${
                  isAllTimeLow
                    ? 'bg-primary-container text-on-primary-container'
                    : 'bg-surface-container text-on-surface'
                }`}
              >
                {isAllTimeLow ? 'ALL-TIME LOW' : 'LIVE TRACKING'}
              </span>

              <span className="px-2 py-0.5 bg-surface-container border border-outline font-mono text-[11px] font-bold uppercase text-on-surface tabular-nums">
                HUB #{String(item.canonicalProductId).padStart(3, '0')}
              </span>
            </div>

            <div className="mt-6 pt-3 border-t border-outline bg-surface-container/95 px-3 py-2 flex items-center justify-between gap-2">
              <span className="font-mono text-[11px] font-bold uppercase text-on-surface-variant">
                CATEGORY // {item.category.toUpperCase()}
              </span>
              <span className="font-mono text-[11px] font-bold uppercase text-on-surface tabular-nums">
                {sortedListings.length} {sortedListings.length === 1 ? 'STORE' : 'STORES'} LINKED
              </span>
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <div className="flex items-center justify-between gap-2">
              <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface-variant">
                {item.brand.toUpperCase()}
              </span>
              {item.variantFingerprint && (
                <span className="px-2 py-0.5 bg-surface-container-low border border-outline font-mono text-[11px] font-bold uppercase text-on-surface">
                  {item.variantFingerprint.toUpperCase()}
                </span>
              )}
            </div>
            <h1 className="font-headline text-[20px] leading-[26px] font-bold tracking-[-0.02em] text-on-surface">
              {item.canonicalName}
            </h1>
          </div>

          <div className="border-t border-dashed border-outline" />

          <div className="flex flex-col gap-2">
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant">
              LIVE LOWEST ODOMETER
            </span>

            <div
              className="flex flex-wrap items-center gap-1 font-display text-[32px] leading-[36px] font-extrabold tracking-[-0.03em] text-on-surface tabular-nums"
              aria-label={formatInr(item.lowestCurrentPrice)}
            >
              {odometerChars.map((ch, idx) => {
                if (ch === ',') {
                  return (
                    <span key={idx} className="px-0.5 py-1">
                      ,
                    </span>
                  );
                }
                const isLastDigit = idx === odometerChars.length - 1;
                return (
                  <span
                    key={idx}
                    className={`px-2 py-1 border border-outline ${
                      isLastDigit
                        ? 'bg-primary-container text-on-primary-container'
                        : 'bg-surface-container-low text-on-surface'
                    }`}
                  >
                    {ch}
                  </span>
                );
              })}
            </div>

            <div className="flex flex-wrap items-center gap-2 pt-1">
              <span className="px-2.5 py-1 bg-surface-container-low border border-outline font-mono text-[12px] font-bold uppercase text-on-surface tabular-nums">
                90D AVG: {formatInr(item.movingAvg90 || item.lowestCurrentPrice)}
              </span>
              <span className="px-2.5 py-1 bg-primary-container border border-outline font-mono text-[12px] font-bold uppercase text-on-primary-container tabular-nums">
                {avgDeltaPct}
              </span>
            </div>
          </div>
        </div>

        {bestListing ? (
          <a
            href={bestListing.canonicalUrl}
            target="_blank"
            rel="noreferrer"
            style={{ boxShadow: '4px 4px 0px #FF4F00' }}
            className="w-full inline-flex items-center justify-center px-4 py-3.5 bg-on-surface border-2 border-outline text-primary-container font-mono text-[13px] font-bold tracking-[0.04em] uppercase hover:bg-primary hover:text-on-primary transition-colors duration-[80ms] ease-linear tabular-nums"
          >
            BUY AT {STORE_LABELS[bestListing.storeName] ?? bestListing.storeName} ·{' '}
            {formatInr(bestListing.currentPrice)} ↗
          </a>
        ) : (
          <div className="w-full px-4 py-3.5 bg-surface-container-low border-2 border-outline text-center font-mono text-[12px] font-bold uppercase text-on-surface-variant">
            NO ACTIVE STORE LISTING
          </div>
        )}
      </aside>

      {/* Right Column (65% width, scrollable) */}
      <main className="w-full lg:w-[65%] p-4 lg:p-6 flex flex-col gap-6 min-w-0">
        {/* Section A: Ticker Tape Comparison Strip */}
        <section className="flex flex-col gap-2">
          <div className="flex items-center justify-between gap-2">
            <h2 className="font-headline text-[16px] leading-[22px] font-bold tracking-[-0.02em] text-on-surface uppercase">
              A // TICKER TAPE COMPARISON STRIP
            </h2>
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant tabular-nums">
              {sortedListings.length} {sortedListings.length === 1 ? 'STORE' : 'STORES'} POLLED
            </span>
          </div>

          <div className="border-[1.5px] border-outline bg-surface-container divide-y divide-outline">
            {sortedListings.map((listing, idx) => {
              const isWinner = listing.listingId === item.bestListingId || idx === 0;
              const spread = Math.round(listing.currentPrice - baselinePrice);

              return (
                <a
                  key={listing.listingId}
                  href={listing.canonicalUrl}
                  target="_blank"
                  rel="noreferrer"
                  className={`px-4 py-3 flex flex-wrap items-center justify-between gap-2 transition-colors duration-[80ms] ease-linear ${
                    isWinner
                      ? 'bg-primary-container text-on-primary-container hover:brightness-95'
                      : !listing.inStock
                        ? 'bg-surface-container-low text-on-surface hover:bg-surface-container'
                        : 'bg-surface-container text-on-surface hover:bg-surface-container-low'
                  }`}
                >
                  <div className="flex items-center gap-3">
                    <span
                      aria-hidden="true"
                      className={`w-2.5 h-2.5 rounded-full shrink-0 ${
                        listing.inStock
                          ? 'bg-on-surface'
                          : 'bg-error border border-outline'
                      }`}
                    />
                    <span className="font-mono text-[14px] font-bold uppercase w-28">
                      {STORE_LABELS[listing.storeName] ?? listing.storeName}
                    </span>
                    <span
                      className={`font-mono text-[12px] font-medium tabular-nums ${
                        isWinner ? 'text-on-primary-container' : 'text-on-surface-variant'
                      }`}
                    >
                      {formatRelativeAge(listing.lastCheckedAt)}
                    </span>
                  </div>

                  <div className="flex items-center gap-3">
                    {isWinner ? (
                      <span className="px-2 py-0.5 bg-on-surface text-primary-container font-mono text-[11px] font-bold uppercase">
                        BEST
                      </span>
                    ) : !listing.inStock ? (
                      <span className="px-2 py-0.5 bg-error text-on-error border border-outline font-mono text-[11px] font-bold uppercase">
                        OUT OF STOCK
                      </span>
                    ) : spread > 0 ? (
                      <span className="font-mono text-[12px] font-medium text-on-surface-variant tabular-nums">
                        +{formatInr(spread)} VS LOWEST
                      </span>
                    ) : null}

                    <span
                      className={`font-mono text-[14px] font-bold tabular-nums w-24 text-right ${
                        !listing.inStock ? 'text-on-surface-variant line-through' : ''
                      }`}
                    >
                      {formatInr(listing.currentPrice)}
                    </span>
                  </div>
                </a>
              );
            })}
          </div>
        </section>

        {/* Section B: Step-Pulse Price Timeline + Tactile Target Slider */}
        <section className="flex flex-col gap-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="font-headline text-[16px] leading-[22px] font-bold tracking-[-0.02em] text-on-surface uppercase">
              B // STEP-PULSE PRICE TIMELINE
            </h2>

            <div
              className="inline-flex items-center border border-outline bg-surface-container divide-x divide-outline"
              role="group"
              aria-label="Timeline range"
            >
              {(['7D', '30D', '90D', 'ALL'] as TimeframeRange[]).map((range) => (
                <button
                  key={range}
                  type="button"
                  onClick={() => setTimeframe(range)}
                  className={`px-2.5 py-1 font-mono text-[11px] font-bold tabular-nums transition-colors duration-[80ms] ease-linear cursor-pointer ${
                    timeframe === range
                      ? 'bg-on-surface text-surface-container'
                      : 'bg-surface-container text-on-surface hover:bg-primary-container'
                  }`}
                >
                  {range}
                </button>
              ))}
            </div>
          </div>

          <div className="bg-surface-container border-[1.5px] border-outline p-4 flex flex-col gap-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-2">
                <span className="inline-flex items-center px-2.5 py-1 bg-primary border border-outline text-on-primary font-mono text-[11px] font-bold uppercase tabular-nums">
                  {targetPercentDelta >= 0
                    ? `NOTIFY WHEN IT DROPS ${targetPercentDelta}% BELOW CURRENT (${formatInr(dialTarget)})`
                    : `NOTIFY AT TARGET THRESHOLD (${formatInr(dialTarget)})`}
                </span>

                {dialTarget !== Math.round(item.targetPrice) && (
                  <button
                    type="button"
                    onClick={handleSaveDialTarget}
                    disabled={savingDial}
                    className="px-2.5 py-1 bg-primary-container border border-outline text-on-primary-container font-mono text-[11px] font-bold uppercase hover:bg-on-surface hover:text-primary-container transition-colors duration-[80ms] ease-linear cursor-pointer"
                  >
                    {savingDial ? 'SAVING...' : 'LOCK TARGET ✓'}
                  </button>
                )}

                {dialSavedFeedback && (
                  <span className="font-mono text-[11px] font-bold uppercase text-on-surface">
                    [TARGET LOCKED]
                  </span>
                )}
              </div>

              <span className="font-mono text-[11px] font-bold uppercase text-on-surface-variant">
                DRAG DIAL ({formatInr(dialMin)}–{formatInr(dialMax)})
              </span>
            </div>

            {loadingHistory ? (
              <div className="py-16 text-center font-mono text-[12px] font-bold uppercase text-on-surface-variant">
                LOADING STEP-PULSE SNAPSHOTS...
              </div>
            ) : (
              <div className="relative flex items-stretch gap-2">
                <div className="relative flex-1">
                  {activeNode && (
                    <div
                      style={{ boxShadow: '3px 3px 0px #141413' }}
                      className="absolute right-4 top-2 z-10 bg-surface-container border-[1.5px] border-outline px-2.5 py-2 flex flex-col gap-0.5 pointer-events-none"
                    >
                      <span className="font-mono text-[11px] font-bold text-on-surface-variant tabular-nums">
                        {formatShortDate(activeNode.point.recordedAt)} //{' '}
                        {STORE_LABELS[activeNode.point.storeName] ?? activeNode.point.storeName}
                      </span>
                      <div className="flex items-center gap-2">
                        <span className="font-mono text-[14px] font-bold text-on-surface tabular-nums">
                          {formatInr(activeNode.point.price)}
                        </span>
                        {activeDeltaPct && (
                          <span className="px-1 bg-primary-container border border-outline text-on-primary-container font-mono text-[11px] font-bold tabular-nums">
                            {activeDeltaPct}
                          </span>
                        )}
                      </div>
                    </div>
                  )}

                  <svg
                    viewBox="0 0 600 220"
                    className="w-full h-auto overflow-visible"
                    role="img"
                    aria-label="Step-Pulse price timeline"
                  >
                    {/* Grid & Y-axis INR ticks */}
                    <g
                      fontFamily="JetBrains Mono, monospace"
                      fontSize="11"
                      style={{ fontVariantNumeric: 'tabular-nums' }}
                    >
                      {yTicks.map((tickVal, idx) => {
                        const y = chartTop + (idx / (yTicks.length - 1)) * plotHeight;
                        return (
                          <g key={idx}>
                            <line
                              x1={chartLeft}
                              y1={y}
                              x2={chartRight}
                              y2={y}
                              stroke="#E2E0D8"
                              strokeWidth="1"
                            />
                            <text x={chartLeft - 8} y={y + 4} textAnchor="end" fill="#57554E">
                              {formatInr(tickVal)}
                            </text>
                          </g>
                        );
                      })}
                    </g>

                    {/* Horizontal Dashed Target Threshold Line */}
                    <line
                      x1={chartLeft}
                      y1={thresholdY}
                      x2={chartRight}
                      y2={thresholdY}
                      stroke="#FF4F00"
                      strokeWidth="1.5"
                      strokeDasharray="5 4"
                    />

                    {(targetAboveChart || targetBelowChart) && (
                      <text
                        x={chartLeft + 6}
                        y={targetAboveChart ? chartTop - 5 : chartBottom + 13}
                        fill="#FF4F00"
                        fontFamily="JetBrains Mono, monospace"
                        fontSize="10"
                        fontWeight="700"
                      >
                        {targetAboveChart
                          ? `TARGET ${formatInr(dialTarget)} ↑ ABOVE SCALE`
                          : `TARGET ${formatInr(dialTarget)} ↓ BELOW SCALE`}
                      </text>
                    )}

                    {/* Right-Angled Step-Pulse Polyline */}
                    {stepPolylinePoints && (
                      <polyline
                        fill="none"
                        stroke="#141413"
                        strokeWidth="2"
                        points={stepPolylinePoints}
                      />
                    )}

                    {/* Vertical International Orange Magnetic Crosshair */}
                    {activeNode && (
                      <>
                        <line
                          x1={activeNode.x}
                          y1={16}
                          x2={activeNode.x}
                          y2={190}
                          stroke="#FF4F00"
                          strokeWidth="1.5"
                        />
                        <rect
                          x={activeNode.x - 5}
                          y={activeNode.y - 5}
                          width="10"
                          height="10"
                          fill="#D4FF00"
                          stroke="#141413"
                          strokeWidth="1.5"
                        />
                      </>
                    )}

                    {/* Interactive Snap Hit Targets */}
                    {plottedNodes.map((node, idx) => (
                      <g
                        key={idx}
                        onMouseEnter={() => setHoveredIdx(idx)}
                        className="cursor-crosshair"
                      >
                        <rect
                          x={node.x - 14}
                          y={chartTop}
                          width="28"
                          height={plotHeight}
                          fill="transparent"
                        />
                        <circle cx={node.x} cy={node.y} r="3.5" fill="#141413" />
                      </g>
                    ))}

                    {/* X-Axis Dates */}
                    {plottedNodes.length > 0 && (
                      <g
                        fontFamily="JetBrains Mono, monospace"
                        fontSize="11"
                        style={{ fontVariantNumeric: 'tabular-nums' }}
                      >
                        <text x={chartLeft} y="206" textAnchor="start" fill="#57554E">
                          {formatShortDate(plottedNodes[0].point.recordedAt)}
                        </text>
                        {plottedNodes.length > 2 && (
                          <text
                            x={(chartLeft + chartRight) / 2}
                            y="206"
                            textAnchor="middle"
                            fill="#57554E"
                          >
                            {formatShortDate(
                              plottedNodes[Math.floor(plottedNodes.length / 2)].point.recordedAt
                            )}
                          </text>
                        )}
                        <text
                          x={chartRight - 24}
                          y="206"
                          textAnchor="end"
                          fill="#141413"
                          fontWeight="700"
                        >
                          {formatShortDate(
                            plottedNodes[plottedNodes.length - 1].point.recordedAt
                          )}
                        </text>
                      </g>
                    )}
                  </svg>
                </div>

                {/* Tactile Notched Analog Ruler Dial */}
                <div
                  ref={rulerRef}
                  onPointerDown={(e) => {
                    setIsDraggingDial(true);
                    updateDialFromClientY(e.clientY);
                  }}
                  className="w-10 bg-surface-container-low border border-outline flex flex-col justify-between py-3 px-1 relative select-none cursor-ns-resize"
                  aria-label="Target price tuning dial"
                >
                  <div className="w-full border-t border-outline" />
                  <div className="w-2/3 border-t border-outline" />
                  <div className="w-full border-t border-outline" />
                  <div className="w-2/3 border-t border-outline" />
                  <div className="w-full border-t border-outline" />
                  <div className="w-2/3 border-t border-outline" />
                  <div className="w-full border-t border-outline" />
                  <div className="w-2/3 border-t border-outline" />
                  <div className="w-full border-t border-outline" />

                  <div
                    style={{ bottom: `${dialBottomPct}%` }}
                    className="absolute -left-2 right-0 h-3 bg-primary border border-outline flex items-center justify-center"
                    title={`Target ${formatInr(dialTarget)}`}
                  />
                </div>
              </div>
            )}
          </div>
        </section>

        {/* Section C: Raw Snapshot Ledger */}
        <section className="flex flex-col gap-2">
          <div className="flex items-center justify-between gap-2">
            <h2 className="font-headline text-[16px] leading-[22px] font-bold tracking-[-0.02em] text-on-surface uppercase">
              C // RAW SNAPSHOT LEDGER
            </h2>
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant tabular-nums">
              AUDIT LOG ({auditRows.length})
            </span>
          </div>

          <div className="border-[1.5px] border-outline bg-surface-container overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-surface-container-low border-b border-outline">
                  <th className="px-4 py-2.5 font-mono text-[12px] font-bold uppercase text-on-surface">
                    TIMESTAMP
                  </th>
                  <th className="px-4 py-2.5 font-mono text-[12px] font-bold uppercase text-on-surface">
                    STORE
                  </th>
                  <th className="px-4 py-2.5 font-mono text-[12px] font-bold uppercase text-on-surface">
                    PRICE
                  </th>
                  <th className="px-4 py-2.5 font-mono text-[12px] font-bold uppercase text-on-surface">
                    POLL TIER
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline">
                {auditRows.map((row, idx) => {
                  const tier = listingTierById[row.listingId] ?? 'MEDIUM';
                  return (
                    <tr key={`${row.listingId}-${row.recordedAt}-${idx}`}>
                      <td className="px-4 py-2.5 font-mono text-[12px] font-medium text-on-surface-variant tabular-nums">
                        {formatAuditTimestamp(row.recordedAt)}
                      </td>
                      <td className="px-4 py-2.5 font-mono text-[12px] font-bold uppercase text-on-surface">
                        {STORE_LABELS[row.storeName] ?? row.storeName}
                      </td>
                      <td
                        className={`px-4 py-2.5 font-mono text-[13px] font-bold tabular-nums ${
                          row.inStock
                            ? 'text-on-surface'
                            : 'text-on-surface-variant line-through'
                        }`}
                      >
                        {formatInr(row.price)}
                      </td>
                      <td className="px-4 py-2.5">
                        <span
                          className={`px-2 py-0.5 border border-outline font-mono text-[11px] font-bold uppercase ${
                            tier === 'FAST'
                              ? 'bg-primary-container text-on-primary-container'
                              : 'bg-surface-container-low text-on-surface'
                          }`}
                        >
                          [{tier}]
                        </span>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </section>
      </main>
    </div>
  );
}