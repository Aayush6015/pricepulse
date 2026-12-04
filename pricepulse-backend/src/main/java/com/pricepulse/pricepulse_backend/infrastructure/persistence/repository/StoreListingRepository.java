package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface StoreListingRepository extends JpaRepository<StoreListing,Long>{

    Optional<StoreListing> findByStoreNameAndExternalItemId(StoreType storeName, String externalItemId);
    List<StoreListing> findByCanonicalProductId(Long canonicalProductId);
    List<StoreListing> findTop50ByPollingTierNotAndNextCheckAtLessThanEqualOrderByNextCheckAtAsc(
        PollingTier excludedTier, Instant now
    );
    
}
