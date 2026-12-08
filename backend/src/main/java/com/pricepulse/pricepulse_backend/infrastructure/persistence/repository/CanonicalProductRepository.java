package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface CanonicalProductRepository extends JpaRepository<CanonicalProduct, Long> {

    List<CanonicalProduct> findByBrandIgnoreCase(String brand);

    List<CanonicalProduct> findByCategoryIgnoreCase(String category);

    List<CanonicalProduct> findByCategoryIgnoreCaseAndBrandIgnoreCase(String category, String brand);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM CanonicalProduct c WHERE c.activeWatcherCount = 0 AND c.updatedAt < :cutoff")
    int deleteDormantProductsBefore(@Param("cutoff") Instant cutoff);

}