import { useCallback, useEffect, useMemo, useState } from 'react';
import { ApiError, pricePulseApi } from './api/client';
import { AlertDispatchDrawer } from './components/AlertDispatchDrawer';
import { ContainerSidebar, type ContainerSelection } from './components/ContainerSidebar';
import { ProductIntelligenceView } from './components/ProductIntelligenceView';
import { TrackProductBar } from './components/TrackProductBar';
import { WatchTicketCard } from './components/WatchTicketCard';
import { WorkspaceDispatchGate } from './components/WorkspaceDispatchGate';
import type {
  PriceAlert,
  UserSession,
  WatchlistContainer,
  WatchlistItem,
} from './types/pricepulse';

const SESSION_STORAGE_KEY = 'pricepulse_user_session';

type TicketFilter = 'ALL' | 'TARGET_MET' | 'IN_STOCK';
type TicketSort = 'BIGGEST_DROP' | 'LOWEST_PRICE' | 'RECENTLY_ADDED';

function loadSavedSession(): UserSession | null {
  try {
    const raw = localStorage.getItem(SESSION_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as UserSession) : null;
  } catch {
    return null;
  }
}

function formatBracketCount(count: number): string {
  return `[${String(count).padStart(2, '0')}]`;
}

export default function App() {
  const [session, setSession] = useState<UserSession | null>(loadSavedSession);
  const [authLoading, setAuthLoading] = useState(false);
  const [authError, setAuthError] = useState<{
    code: string;
    message: string;
    status?: number;
  } | null>(null);

  const [containers, setContainers] = useState<WatchlistContainer[]>([]);
  const [selectedContainer, setSelectedContainer] = useState<ContainerSelection>('ALL');
  const [allViewTargetId, setAllViewTargetId] = useState<number | null>(null);
  const [loadingContainers, setLoadingContainers] = useState(false);

  const [itemsByContainer, setItemsByContainer] = useState<Record<number, WatchlistItem[]>>({});
  const [loadingItems, setLoadingItems] = useState(false);
  const [itemsError, setItemsError] = useState<string | null>(null);

  const [alerts, setAlerts] = useState<PriceAlert[]>([]);
  const [searchQuery, setSearchQuery] = useState('');
  const [activeFilter, setActiveFilter] = useState<TicketFilter>('ALL');
  const [sortBy, setSortBy] = useState<TicketSort>('BIGGEST_DROP');

  const [selectedTimelineItem, setSelectedTimelineItem] = useState<WatchlistItem | null>(null);
  const [alertsDrawerOpen, setAlertsDrawerOpen] = useState(false);

  const refreshWorkspace = useCallback(async (userId: number) => {
    setLoadingContainers(true);
    setLoadingItems(true);
    setItemsError(null);

    try {
      const [fetchedContainers, fetchedAlerts] = await Promise.all([
        pricePulseApi.getContainers(userId),
        pricePulseApi.getAlerts(userId).catch(() => [] as PriceAlert[]),
      ]);

      setContainers(fetchedContainers);
      setAlerts(fetchedAlerts);

      const entries = await Promise.all(
        fetchedContainers.map(async (c) => {
          const list = await pricePulseApi.getContainerItems(userId, c.id);
          return [c.id, list] as const;
        })
      );

      const map: Record<number, WatchlistItem[]> = {};
      for (const [id, list] of entries) {
        map[id] = list;
      }
      setItemsByContainer(map);
    } catch (err) {
      setItemsError(
        err instanceof ApiError ? err.message.toUpperCase() : 'FAILED TO LOAD WATCHLIST LEDGER'
      );
    } finally {
      setLoadingContainers(false);
      setLoadingItems(false);
    }
  }, []);

  useEffect(() => {
    if (!session) {
      setContainers([]);
      setItemsByContainer({});
      setAlerts([]);
      return;
    }
    refreshWorkspace(session.id);
  }, [session, refreshWorkspace]);

  const handleSignIn = async (submittedEmail: string) => {
    setAuthLoading(true);
    setAuthError(null);
    try {
      const user = await pricePulseApi.createOrGetSession(submittedEmail);
      localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(user));
      setSession(user);
    } catch (err) {
      if (err instanceof ApiError) {
        setAuthError({
          code: 'ERR_AUTH_01',
          message: err.message.toUpperCase(),
          status: err.status,
        });
      } else {
        setAuthError({
          code: 'ERR_NET_503',
          message: 'UNABLE TO REACH PRICEPULSE BACKEND ON LOCALHOST:8080',
          status: 503,
        });
      }
    } finally {
      setAuthLoading(false);
    }
  };

  const handleSignOut = () => {
    localStorage.removeItem(SESSION_STORAGE_KEY);
    setSession(null);
  };

  const handleCreateContainer = async (name: string) => {
    if (!session) return;
    const created = await pricePulseApi.createContainer(session.id, name);
    setContainers((prev) => [...prev, created]);
    setItemsByContainer((prev) => ({ ...prev, [created.id]: [] }));
    setSelectedContainer(created.id);
  };

  const handleDeleteContainer = async (containerId: number) => {
    if (!session) return;
    await pricePulseApi.deleteContainer(session.id, containerId);
    setContainers((prev) => prev.filter((c) => c.id !== containerId));
    setItemsByContainer((prev) => {
      const next = { ...prev };
      delete next[containerId];
      return next;
    });
    setSelectedContainer((prev) => (prev === containerId ? 'ALL' : prev));
    pricePulseApi.getAlerts(session.id).then(setAlerts).catch(() => undefined);
  };

  // Determine which container receives newly tracked URLs
  const intakeContainer: WatchlistContainer | undefined = useMemo(() => {
    if (typeof selectedContainer === 'number') {
      return containers.find((c) => c.id === selectedContainer);
    }
    if (allViewTargetId !== null) {
      const matched = containers.find((c) => c.id === allViewTargetId);
      if (matched) return matched;
    }
    return containers[0];
  }, [containers, selectedContainer, allViewTargetId]);

  const handleTrackProduct = async (url: string, targetPrice: number) => {
    if (!session) return;
    const createdItem = await pricePulseApi.trackProduct(
      session.id,
      intakeContainer?.id,
      url,
      targetPrice
    );
    if (!intakeContainer) {
      const updatedContainers = await pricePulseApi.getContainers(session.id);
      setContainers(updatedContainers);
    }
    setItemsByContainer((prev) => {
      const existing = prev[createdItem.containerId] ?? [];
      return {
        ...prev,
        [createdItem.containerId]: [
          createdItem,
          ...existing.filter((i) => i.itemId !== createdItem.itemId),
        ],
      };
    });
    pricePulseApi
      .getAlerts(session.id)
      .then(setAlerts)
      .catch(() => undefined);
  };

  const handleUpdateTargetPrice = async (item: WatchlistItem, nextTargetPrice: number) => {
    if (!session) return;
    const updated = await pricePulseApi.updateWatchlistItem(
      session.id,
      item.containerId,
      item.itemId,
      { targetPrice: nextTargetPrice }
    );
    setItemsByContainer((prev) => ({
      ...prev,
      [item.containerId]: (prev[item.containerId] ?? []).map((existing) =>
        existing.itemId === updated.itemId ? updated : existing
      ),
    }));
    setSelectedTimelineItem((prev) =>
      prev && prev.itemId === updated.itemId ? updated : prev
    );
    pricePulseApi
      .getAlerts(session.id)
      .then(setAlerts)
      .catch(() => undefined);
  };

  const handleRemoveItem = async (item: WatchlistItem) => {
    if (!session) return;
    await pricePulseApi.deleteWatchlistItem(session.id, item.containerId, item.itemId);
    setItemsByContainer((prev) => ({
      ...prev,
      [item.containerId]: (prev[item.containerId] ?? []).filter(
        (existing) => existing.itemId !== item.itemId
      ),
    }));
    pricePulseApi.getAlerts(session.id).then(setAlerts).catch(() => undefined);
  };

  const handleMarkAlertRead = async (alertId: number) => {
    if (!session) return;
    await pricePulseApi.markAlertRead(session.id, alertId);
    setAlerts((prev) =>
      prev.map((a) => (a.id === alertId ? { ...a, read: true } : a))
    );
  };

  const handleMarkAllAlertsRead = async () => {
    if (!session) return;
    const unreadIds = alerts.filter((a) => !a.read).map((a) => a.id);
    await Promise.all(
      unreadIds.map((id) => pricePulseApi.markAlertRead(session.id, id))
    );
    setAlerts((prev) => prev.map((a) => ({ ...a, read: true })));
  };

  const containerItemCounts = useMemo(() => {
    const counts: Record<number, number> = {};
    for (const c of containers) {
      counts[c.id] = (itemsByContainer[c.id] ?? []).length;
    }
    return counts;
  }, [containers, itemsByContainer]);

  const allItems = useMemo(() => {
    return containers.flatMap((c) => itemsByContainer[c.id] ?? []);
  }, [containers, itemsByContainer]);

  const activeScopeItems = useMemo(() => {
    if (selectedContainer === 'ALL') return allItems;
    return itemsByContainer[selectedContainer] ?? [];
  }, [selectedContainer, allItems, itemsByContainer]);

  const searchedItems = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return activeScopeItems;
    return activeScopeItems.filter((item) => {
      const matchesTitle = item.canonicalName.toLowerCase().includes(q);
      const matchesBrand = item.brand.toLowerCase().includes(q);
      const matchesStore = item.storeListings.some((l) =>
        l.storeName.toLowerCase().includes(q)
      );
      return matchesTitle || matchesBrand || matchesStore;
    });
  }, [activeScopeItems, searchQuery]);

  const targetMetCount = useMemo(
    () => searchedItems.filter((i) => i.targetMet).length,
    [searchedItems]
  );

  const inStockCount = useMemo(
    () => searchedItems.filter((i) => i.storeListings.some((l) => l.inStock)).length,
    [searchedItems]
  );

  const visibleItems = useMemo(() => {
    const filtered = searchedItems.filter((item) => {
      if (activeFilter === 'TARGET_MET') return item.targetMet;
      if (activeFilter === 'IN_STOCK') return item.storeListings.some((l) => l.inStock);
      return true;
    });

    const sorted = [...filtered];
    sorted.sort((a, b) => {
      if (sortBy === 'LOWEST_PRICE') {
        return a.lowestCurrentPrice - b.lowestCurrentPrice;
      }
      if (sortBy === 'RECENTLY_ADDED') {
        return Date.parse(b.createdAt) - Date.parse(a.createdAt);
      }
      const dropA = a.movingAvg90 > 0 ? (a.movingAvg90 - a.lowestCurrentPrice) / a.movingAvg90 : 0;
      const dropB = b.movingAvg90 > 0 ? (b.movingAvg90 - b.lowestCurrentPrice) / b.movingAvg90 : 0;
      return dropB - dropA;
    });

    return sorted;
  }, [searchedItems, activeFilter, sortBy]);

  if (!session) {
    return (
      <WorkspaceDispatchGate
        loading={authLoading}
        error={authError}
        onSubmitEmail={handleSignIn}
      />
    );
  }

  if (selectedTimelineItem) {
    const itemContainer = containers.find((c) => c.id === selectedTimelineItem.containerId);
    return (
      <ProductIntelligenceView
        item={selectedTimelineItem}
        containerName={itemContainer?.name ?? 'WATCHLIST'}
        userEmail={session.email}
        onBack={() => setSelectedTimelineItem(null)}
        onUpdateTargetPrice={handleUpdateTargetPrice}
      />
    );
  }

  const unreadAlertCount = alerts.filter((a) => !a.read).length;

  return (
    <div className="min-h-screen flex flex-col bg-surface text-on-surface">
      {/* Top Sticky Command Bar (60px height, 2px solid #141413 bottom border) */}
      <header className="sticky top-0 z-30 h-[60px] bg-surface border-b-2 border-outline px-4 lg:px-6 flex items-center justify-between gap-4">
        <div className="flex items-center gap-3 shrink-0">
          <span className="font-headline text-[20px] leading-none font-bold tracking-[-0.02em] text-on-surface uppercase">
            PRICEPULSE
          </span>
          <span className="hidden md:inline-flex px-1.5 py-0.5 bg-surface-container-low border border-outline text-on-surface-variant">
            <span className="font-mono text-[11px] font-bold tracking-[0.04em] uppercase tabular-nums">
              INR // LIVE
            </span>
          </span>
        </div>

        {/* Center: Sharp-Edged Monospace Search Bar */}
        <div className="flex-1 max-w-xl">
          <label className="relative flex items-center w-full">
            <span className="sr-only">Filter by product, brand, or store</span>
            <input
              type="search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="FILTER BY PRODUCT, BRAND, OR STORE..."
              className="w-full px-3 py-1.5 bg-surface-container border-[1.5px] border-outline font-mono text-[12px] font-medium text-on-surface placeholder:text-on-surface-variant focus:border-primary focus:outline-none"
            />
          </label>
        </div>

        {/* Right: Alert Dispatch + Active Email + Switch */}
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setAlertsDrawerOpen(true)}
            className="inline-flex items-center h-9 px-3 bg-primary-container border border-outline text-on-primary-container hover:bg-on-surface hover:text-primary-container transition-colors duration-[80ms] ease-linear tabular-nums cursor-pointer"
          >
            <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase">
              [ALERTS: {String(unreadAlertCount).padStart(2, '0')}]
            </span>
          </button>

          <div className="hidden xl:inline-flex items-center h-9 px-3 bg-surface-container border border-outline text-on-surface">
            <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase">
              {session.email.toUpperCase()}
            </span>
          </div>

          <button
            type="button"
            onClick={handleSignOut}
            className="inline-flex items-center justify-center h-9 px-3 bg-surface-container border border-outline text-on-surface hover:bg-primary-container transition-colors duration-[80ms] ease-linear cursor-pointer"
          >
            <span className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase">
              SWITCH
            </span>
          </button>
        </div>
      </header>

      {/* Workspace Split: Retractable Left Container Rail + Main Canvas */}
      <div className="flex-1 flex flex-col lg:flex-row">
        <ContainerSidebar
          containers={containers}
          selectedContainer={selectedContainer}
          totalItemCount={allItems.length}
          containerItemCounts={containerItemCounts}
          loading={loadingContainers}
          onSelectContainer={setSelectedContainer}
          onCreateContainer={handleCreateContainer}
          onDeleteContainer={handleDeleteContainer}
        />

        <main className="flex-1 p-4 lg:p-6 flex flex-col gap-6 min-w-0">
          {/* URL Ingestion Strip */}
          <TrackProductBar
            disabled={false}
            isAllView={selectedContainer === 'ALL'}
            containers={containers}
            selectedContainerId={intakeContainer?.id}
            targetContainerName={intakeContainer?.name ?? 'GENERAL'}
            onSelectTargetContainer={setAllViewTargetId}
            onTrackProduct={handleTrackProduct}
          />

          {/* Filter & Sort Toolbar */}
          <section className="flex flex-wrap items-center justify-between gap-4">
            <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Filter watch tickets">
              <button
                type="button"
                onClick={() => setActiveFilter('ALL')}
                className={`px-3 py-1.5 border border-outline font-mono text-[12px] font-bold tracking-[0.04em] uppercase tabular-nums transition-colors duration-[80ms] ease-linear cursor-pointer ${activeFilter === 'ALL'
                    ? 'bg-on-surface text-surface-container'
                    : 'bg-surface-container text-on-surface hover:bg-primary-container'
                  }`}
              >
                ALL {formatBracketCount(searchedItems.length)}
              </button>

              <button
                type="button"
                onClick={() => setActiveFilter('TARGET_MET')}
                className={`px-3 py-1.5 border border-outline font-mono text-[12px] font-bold tracking-[0.04em] uppercase tabular-nums transition-colors duration-[80ms] ease-linear cursor-pointer ${activeFilter === 'TARGET_MET'
                    ? 'bg-on-surface text-surface-container'
                    : 'bg-surface-container text-on-surface hover:bg-primary-container'
                  }`}
              >
                TARGET MET {formatBracketCount(targetMetCount)}
              </button>

              <button
                type="button"
                onClick={() => setActiveFilter('IN_STOCK')}
                className={`px-3 py-1.5 border border-outline font-mono text-[12px] font-bold tracking-[0.04em] uppercase tabular-nums transition-colors duration-[80ms] ease-linear cursor-pointer ${activeFilter === 'IN_STOCK'
                    ? 'bg-on-surface text-surface-container'
                    : 'bg-surface-container text-on-surface hover:bg-primary-container'
                  }`}
              >
                IN STOCK {formatBracketCount(inStockCount)}
              </button>
            </div>

            <div className="flex items-center gap-2">
              <label
                htmlFor="sort-ledger"
                className="font-mono text-[12px] font-bold tracking-[0.04em] uppercase text-on-surface"
              >
                SORT:
              </label>
              <select
                id="sort-ledger"
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as TicketSort)}
                className="px-3 py-1.5 bg-surface-container border-[1.5px] border-outline font-mono text-[12px] font-medium text-on-surface uppercase focus:border-primary focus:outline-none cursor-pointer"
              >
                <option value="BIGGEST_DROP">BIGGEST DROP %</option>
                <option value="LOWEST_PRICE">LOWEST PRICE INR</option>
                <option value="RECENTLY_ADDED">RECENTLY ADDED</option>
              </select>
            </div>
          </section>

          {/* 2-Column Grid of Perforated Watch Tickets */}
          {loadingItems ? (
            <div className="bg-surface-container border-[1.5px] border-outline p-12 text-center font-mono text-[13px] font-bold uppercase text-on-surface-variant">
              LOADING WATCH TICKETS...
            </div>
          ) : itemsError ? (
            <div className="px-4 py-3 bg-error border-[1.5px] border-outline font-mono text-[12px] font-bold uppercase text-on-error">
              ERR_LEDGER // {itemsError}
            </div>
          ) : visibleItems.length === 0 ? (
            <div className="bg-surface-container border-[1.5px] border-dashed border-outline p-12 text-center flex flex-col items-center gap-2">
              <p className="font-headline text-[18px] font-bold uppercase text-on-surface">
                NO WATCH TICKETS MATCH THIS VIEW
              </p>
              <p className="font-mono text-[12px] text-on-surface-variant">
                PASTE A PRODUCT URL IN THE DISPATCH INTAKE BAR ABOVE OR CLEAR ACTIVE FILTERS.
              </p>
            </div>
          ) : (
            <section className="grid grid-cols-1 xl:grid-cols-2 gap-6 items-stretch">
              {visibleItems.map((item) => (
                <WatchTicketCard
                  key={item.itemId}
                  item={item}
                  onUpdateTargetPrice={handleUpdateTargetPrice}
                  onRemoveItem={handleRemoveItem}
                  onOpenTimeline={setSelectedTimelineItem}
                />
              ))}
            </section>
          )}
        </main>
      </div>

      {/* Price-Drop Alert Dispatch Drawer */}
      <AlertDispatchDrawer
        open={alertsDrawerOpen}
        alerts={alerts}
        items={allItems}
        onClose={() => setAlertsDrawerOpen(false)}
        onMarkRead={handleMarkAlertRead}
        onMarkAllRead={handleMarkAllAlertsRead}
        onSelectWatchlistItem={(watchlistItemId) => {
          const match = allItems.find((i) => i.itemId === watchlistItemId);
          if (match) setSelectedTimelineItem(match);
        }}
      />
    </div>
  );
}