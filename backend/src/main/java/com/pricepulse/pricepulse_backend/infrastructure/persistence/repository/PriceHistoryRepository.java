package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.PriceHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface PriceHistoryRepository extends JpaRepository<PriceHistory, Long> {

    List<PriceHistory> findByStoreListingIdOrderByRecordedAtAsc(Long storeListingId);

    List<PriceHistory> findByStoreListingIdAndRecordedAtAfterOrderByRecordedAtAsc(Long storeListingId, Instant since);

    @Query("""
            SELECT ph.price
            FROM PriceHistory ph
            WHERE ph.storeListing.canonicalProduct.id = :canonicalProductId
                AND ph.recordedAt >= :since
            """)
    List<BigDecimal> findPricesByCanonicalProductIdSince(
            @Param("canonicalProductId") Long canonicalProductId,
            @Param("since") Instant since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM PriceHistory h WHERE h.recordedAt < :cutoff")
    int deleteSnapshotsOlderThan(@Param("cutoff") Instant cutoff);
}
