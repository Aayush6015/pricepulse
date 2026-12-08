import { useMemo, useState } from 'react';
import { ApiError } from '../api/client';
import type { WatchlistContainer } from '../types/pricepulse';

export type ContainerSelection = 'ALL' | number;

interface ContainerSidebarProps {
  containers: WatchlistContainer[];
  selectedContainer: ContainerSelection;
  totalItemCount: number;
  containerItemCounts: Record<number, number>;
  loading: boolean;
  onSelectContainer: (selection: ContainerSelection) => void;
  onCreateContainer: (name: string) => Promise<void>;
  onDeleteContainer: (containerId: number) => Promise<void>;
}

function formatBracketCount(count: number): string {
  return `[${String(count).padStart(2, '0')}]`;
}

function isDefaultGeneralContainer(name: string): boolean {
  return name.trim().toUpperCase() === 'GENERAL';
}

export function ContainerSidebar({
  containers,
  selectedContainer,
  totalItemCount,
  containerItemCounts,
  loading,
  onSelectContainer,
  onCreateContainer,
  onDeleteContainer,
}: ContainerSidebarProps) {
  const [isOpen, setIsOpen] = useState(true);
  const [isCreating, setIsCreating] = useState(false);
  const [newName, setNewName] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<number | null>(null);
  const [deletingId, setDeletingId] = useState<number | null>(null);

  const orderedContainers = useMemo(() => {
    const general = containers.filter((c) => isDefaultGeneralContainer(c.name));
    const custom = containers.filter((c) => !isDefaultGeneralContainer(c.name));
    return [...general, ...custom];
  }, [containers]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newName.trim();
    if (!trimmed) return;

    setSubmitting(true);
    setError(null);
    try {
      await onCreateContainer(trimmed);
      setNewName('');
      setIsCreating(false);
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message.toUpperCase());
      } else {
        setError('COULD NOT CREATE WATCHLIST');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeleteClick = async (e: React.MouseEvent, container: WatchlistContainer) => {
    e.stopPropagation();
    if (isDefaultGeneralContainer(container.name)) {
      setError("DEFAULT 'GENERAL' WATCHLIST CANNOT BE DELETED");
      return;
    }

    if (confirmDeleteId !== container.id) {
      setConfirmDeleteId(container.id);
      return;
    }

    setDeletingId(container.id);
    setError(null);
    try {
      await onDeleteContainer(container.id);
      setConfirmDeleteId(null);
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message.toUpperCase());
      } else {
        setError('COULD NOT DELETE WATCHLIST');
      }
    } finally {
      setDeletingId(null);
    }
  };

  if (!isOpen) {
    return (
      <button
        type="button"
        onClick={() => setIsOpen(true)}
        aria-label="Open watchlist sidebar"
        title="Open Watchlist Sidebar"
        style={{ boxShadow: '3px 3px 0px #141413' }}
        className="fixed left-0 top-24 z-30 w-9 h-12 bg-primary-container border-y-2 border-r-2 border-outline text-on-primary-container font-mono text-[16px] font-bold flex items-center justify-center hover:bg-on-surface hover:text-primary-container transition-colors duration-[80ms] ease-linear cursor-pointer"
      >
        →
      </button>
    );
  }

  return (
    <aside className="w-full lg:w-[250px] shrink-0 bg-surface border-b lg:border-b-0 lg:border-r-[1.5px] border-outline flex flex-col">
      {/* Header Bar */}
      <div className="px-4 py-4 border-b border-outline flex items-center justify-between gap-2 bg-surface-container-low">
        <h2 className="font-mono text-[15px] font-bold tracking-[0.04em] uppercase text-on-surface">
          WATCHLISTS
        </h2>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => {
              setIsCreating((prev) => !prev);
              setError(null);
            }}
            className="px-2 py-1 bg-surface-container border border-outline text-on-surface hover:bg-primary-container transition-colors duration-[80ms] ease-linear cursor-pointer"
          >
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase">
              {isCreating ? 'CLOSE' : '+ NEW'}
            </span>
          </button>

          <button
            type="button"
            onClick={() => setIsOpen(false)}
            aria-label="Collapse watchlist sidebar"
            title="Collapse Sidebar"
            className="px-2 py-1 bg-surface-container border border-outline text-on-surface hover:bg-primary-container transition-colors duration-[80ms] ease-linear cursor-pointer"
          >
            <span className="font-mono text-[11px] font-bold leading-none">←</span>
          </button>
        </div>
      </div>

      {/* Inline Bordered Mini-Form */}
      {isCreating && (
        <form
          onSubmit={handleSubmit}
          className="p-2.5 border-b border-outline bg-surface-container flex flex-col gap-2"
        >
          <input
            type="text"
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="Name..."
            autoFocus
            required
            className="w-full px-2.5 py-1.5 bg-surface-container border-[1.5px] border-outline font-mono text-[12px] font-medium text-on-surface placeholder:text-on-surface-variant focus:border-primary focus:outline-none"
          />
          {error && (
            <p className="px-2 py-1 bg-error border border-outline font-mono text-[10px] font-bold uppercase text-on-error">
              {error}
            </p>
          )}
          <div className="flex items-center justify-end gap-1.5">
            <button
              type="button"
              onClick={() => {
                setIsCreating(false);
                setError(null);
              }}
              className="px-2 py-1 border border-outline bg-surface text-on-surface hover:bg-surface-container-low cursor-pointer"
            >
              <span className="font-mono text-[11px] font-bold uppercase">CANCEL</span>
            </button>
            <button
              type="submit"
              disabled={submitting || !newName.trim()}
              className="px-2 py-1 border border-outline bg-primary text-on-primary hover:bg-on-surface hover:text-surface-container disabled:opacity-50 transition-colors duration-[80ms] ease-linear cursor-pointer"
            >
              <span className="font-mono text-[11px] font-bold uppercase">
                {submitting ? 'SAVING...' : 'CREATE'}
              </span>
            </button>
          </div>
        </form>
      )}

      {/* Delete Error Banner (when mini-form is closed) */}
      {!isCreating && error && (
        <p className="px-3 py-2 bg-error border-b border-outline font-mono text-[10px] font-bold uppercase text-on-error">
          {error}
        </p>
      )}

      {/* Stacked Ledger Tabs */}
      {loading ? (
        <div className="px-4 py-6 font-mono text-[12px] font-bold uppercase text-on-surface-variant">
          LOADING LEDGERS...
        </div>
      ) : (
        <nav
          aria-label="Watchlist containers"
          className="flex flex-col divide-y divide-outline border-b border-outline"
        >
          <button
            type="button"
            onClick={() => {
              setConfirmDeleteId(null);
              onSelectContainer('ALL');
            }}
            aria-current={selectedContainer === 'ALL' ? 'page' : undefined}
            className={`w-full px-4 py-3 flex items-center justify-between gap-2 text-left transition-colors duration-[80ms] ease-linear cursor-pointer ${
              selectedContainer === 'ALL'
                ? 'bg-primary-container text-on-primary-container'
                : 'bg-surface hover:bg-surface-container-low text-on-surface'
            }`}
          >
            <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase truncate">
              ALL ITEMS
            </span>
            <span className="font-mono text-[12px] font-bold tabular-nums shrink-0">
              {formatBracketCount(totalItemCount)}
            </span>
          </button>

          {orderedContainers.map((container) => {
            const active = selectedContainer === container.id;
            const count = containerItemCounts[container.id] ?? container.itemCount ?? 0;
            const isDefault = isDefaultGeneralContainer(container.name);
            const isConfirming = confirmDeleteId === container.id;
            const isDeleting = deletingId === container.id;

            return (
              <div
                key={container.id}
                role="button"
                tabIndex={0}
                onClick={() => {
                  setConfirmDeleteId(null);
                  onSelectContainer(container.id);
                }}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setConfirmDeleteId(null);
                    onSelectContainer(container.id);
                  }
                }}
                aria-current={active ? 'page' : undefined}
                className={`w-full px-4 py-3 flex items-center justify-between gap-2 text-left transition-colors duration-[80ms] ease-linear cursor-pointer ${
                  active
                    ? 'bg-primary-container text-on-primary-container'
                    : 'bg-surface hover:bg-surface-container-low text-on-surface'
                }`}
              >
                <div className="min-w-0 flex-1 flex items-center justify-between gap-2">
                  <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase truncate">
                    {container.name}
                  </span>
                  <span className="font-mono text-[12px] font-bold tabular-nums shrink-0">
                    {formatBracketCount(count)}
                  </span>
                </div>

                {!isDefault && (
                  <button
                    type="button"
                    onClick={(e) => handleDeleteClick(e, container)}
                    disabled={isDeleting}
                    title={
                      isConfirming
                        ? 'Click again to permanently delete watchlist'
                        : `Delete ${container.name}`
                    }
                    className={`px-1.5 py-0.5 border border-outline font-mono text-[10px] font-bold uppercase shrink-0 transition-colors duration-[80ms] ease-linear cursor-pointer ${
                      isConfirming
                        ? 'bg-error text-on-error'
                        : 'bg-surface-container text-on-surface hover:bg-error hover:text-on-error'
                    }`}
                  >
                    {isDeleting ? '...' : isConfirming ? 'DEL?' : '×'}
                  </button>
                )}
              </div>
            );
          })}
        </nav>
      )}
    </aside>
  );
}