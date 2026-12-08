import { useEffect, useState } from 'react';
import { ApiError } from '../api/client';
import type { WatchlistContainer } from '../types/pricepulse';

interface TrackProductBarProps {
  disabled: boolean;
  isAllView: boolean;
  containers: WatchlistContainer[];
  selectedContainerId?: number;
  targetContainerName?: string;
  onSelectTargetContainer: (containerId: number) => void;
  onTrackProduct: (url: string, targetPrice: number) => Promise<void>;
}

export function TrackProductBar({
  disabled,
  isAllView,
  containers,
  selectedContainerId,
  targetContainerName,
  onSelectTargetContainer,
  onTrackProduct,
}: TrackProductBarProps) {
  const [url, setUrl] = useState('');
  const [targetPrice, setTargetPrice] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setError(null);
  }, [selectedContainerId, isAllView]);

  useEffect(() => {
    if (!error) return;
    const timer = window.setTimeout(() => setError(null), 4000);
    return () => window.clearTimeout(timer);
  }, [error]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmedUrl = url.trim();
    const numericTarget = Number(targetPrice);

    if (!trimmedUrl) {
      setError('PASTE A VALID STORE PRODUCT URL');
      return;
    }
    if (!Number.isFinite(numericTarget) || numericTarget <= 0) {
      setError('ENTER A TARGET INR PRICE GREATER THAN 0');
      return;
    }

    setSubmitting(true);
    setError(null);
    try {
      await onTrackProduct(trimmedUrl, numericTarget);
      setUrl('');
      setTargetPrice('');
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message.toUpperCase());
        if (err.status === 409 || err.message.toLowerCase().includes('already tracked')) {
          setUrl('');
          setTargetPrice('');
        }
      } else {
        setError('FAILED TO SCRAPE AND TRACK PRODUCT URL');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section
      aria-label="Track new product"
      style={{ boxShadow: '4px 4px 0px #141413' }}
      className="bg-surface-container border-2 border-outline p-4 flex flex-col gap-3"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-3">
          <h2 className="font-headline text-[16px] leading-[22px] font-bold tracking-[-0.02em] text-on-surface uppercase">
            DISPATCH INTAKE //{' '}
            {isAllView
              ? 'ALL ITEMS'
              : targetContainerName
                ? targetContainerName.toUpperCase()
                : 'NO WATCHLIST'}
          </h2>

          {isAllView && containers.length > 0 && (
            <div className="flex items-center gap-1.5">
              <label
                htmlFor="all-view-target-container"
                className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant"
              >
                SAVE TO:
              </label>
              <select
                id="all-view-target-container"
                value={selectedContainerId ?? ''}
                onChange={(e) => onSelectTargetContainer(Number(e.target.value))}
                className="px-2 py-0.5 bg-surface-container-low border border-outline font-mono text-[11px] font-bold uppercase text-on-surface focus:border-primary focus:outline-none cursor-pointer"
              >
                {containers.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name.toUpperCase()}
                  </option>
                ))}
              </select>
            </div>
          )}
        </div>

        <span className="px-2 py-0.5 bg-surface-container-low border border-outline font-mono text-[11px] font-bold tracking-[0.04em] uppercase text-on-surface-variant">
          4 STORES READY
        </span>
      </div>

      <form onSubmit={handleSubmit} className="flex flex-col md:flex-row items-stretch gap-3">
        <div className="flex-1">
          <label htmlFor="track-product-url" className="sr-only">
            Product URL
          </label>
          <input
            id="track-product-url"
            type="url"
            value={url}
            onChange={(e) => {
              setUrl(e.target.value);
              if (error) setError(null);
            }}
            disabled={disabled || submitting}
            placeholder="PASTE AMAZON, FLIPKART, MYNTRA, AJIO, OR SOULED STORE URL..."
            required
            className="w-full h-11 px-3 bg-surface border-[1.5px] border-outline font-mono text-[12px] font-medium text-on-surface placeholder:text-on-surface-variant focus:border-primary focus:outline-none disabled:opacity-50"
          />
        </div>

        <div className="w-full md:w-44">
          <label htmlFor="track-target-inr" className="sr-only">
            Target Price INR
          </label>
          <input
            id="track-target-inr"
            type="number"
            min="1"
            step="1"
            value={targetPrice}
            onChange={(e) => {
              setTargetPrice(e.target.value);
              if (error) setError(null);
            }}
            disabled={disabled || submitting}
            placeholder="₹ TARGET INR"
            required
            className="w-full h-11 px-3 bg-surface border-[1.5px] border-outline font-mono text-[12px] font-bold text-on-surface placeholder:text-on-surface-variant tabular-nums focus:border-primary focus:outline-none disabled:opacity-50"
          />
        </div>

        <button
          type="submit"
          disabled={disabled || submitting || !url.trim() || !targetPrice}
          style={{ boxShadow: '3px 3px 0px #141413' }}
          className="h-11 px-6 bg-primary border-[1.5px] border-outline text-on-primary font-mono text-[12px] font-bold tracking-[0.04em] uppercase hover:bg-on-surface hover:text-primary-container disabled:opacity-50 transition-colors duration-[80ms] ease-linear shrink-0 cursor-pointer"
        >
          {submitting ? 'SCRAPING...' : 'TRACK URL +'}
        </button>
      </form>

      {error && (
        <div
          role="alert"
          className="px-3 py-2 bg-error border border-outline font-mono text-[11px] font-bold uppercase text-on-error flex items-center justify-between gap-2"
        >
          <span>ERR_INTAKE // {error}</span>
          <button
            type="button"
            onClick={() => setError(null)}
            className="underline text-[10px] cursor-pointer"
          >
            DISMISS
          </button>
        </div>
      )}
    </section>
  );
}