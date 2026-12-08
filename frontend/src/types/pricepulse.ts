export type StoreName = 'AMAZON' | 'FLIPKART' | 'MYNTRA' | 'AJIO' | 'SOULED_STORE';

export type PollingTier = "FAST" | "MEDIUM" | "SLOW";

export interface UserSession{
    id: number;
    email: string;
}

export interface WatchlistContainer{
    id: number;
    name: string;
    itemCount?: number;
    createdAt?: string;
}

export interface StoreListing{
    listingId: number;
    storeName: StoreName;
    externalItemId: string;
    canonicalUrl: string;
    currentPrice: number;
    inStock: boolean;
    pollingTier: PollingTier;
    lastCheckedAt: string;
}

export interface WatchlistItem{
    itemId: number;
    containerId: number;
    canonicalProductId: number;
    canonicalName: string;
    brand: string;
    category: string;
    variantFingerprint: string;
    targetPrice: number;
    alertEnabled: boolean;
    lowestCurrentPrice: number;
    movingAvg90: number;
    bestListingId: number;
    targetMet: boolean;
    storeListings: StoreListing[];
    createdAt: string;
}

export interface PriceSnapshotPoint{
    id?: number;
    listingId: number;
    storeName: StoreName;
    price: number;
    inStock: boolean;
    recordedAt: string;
}

export interface PriceAlert{
    id: number;
    watchlistItemId: number;
    canonicalName: string;
    storeName: StoreName;
    triggeredPrice: number;
    targetPrice: number;
    read: boolean;
    createdAt: string;
}

export interface ProblemDetailError{
    title?: string;
    status?: number;
    detail?: string;
}

