package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.ContainerItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContainerItemRepository extends JpaRepository<ContainerItem, Long>{
    
    List<ContainerItem> findByContainerId(Long containerId);
    List<ContainerItem> findByCanonicalProductIdAndAlertEnabledTrue(Long canonicalProductId1);
    long countByCanonicalProductId(Long canonicalProductId);
    boolean existsByContainerIdAndCanonicalProductId(Long containerId, Long canonicalProductId);

}
