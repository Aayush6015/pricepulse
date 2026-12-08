package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.AlertNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface AlertNotificationRepository extends JpaRepository<AlertNotification, Long> {
    Optional<AlertNotification> findTopByContainerItemIdOrderBySentAtDesc(Long containerItemId);
    List<AlertNotification> findByContainerItemContainerUserIdOrderBySentAtDesc(Long userId);
    Optional<AlertNotification> findByIdAndContainerItemContainerUserId(Long id, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM AlertNotification a WHERE a.containerItem.id IN :itemIds")
    void deleteByContainerItemIds(@Param("itemIds") List<Long> itemIds);
}