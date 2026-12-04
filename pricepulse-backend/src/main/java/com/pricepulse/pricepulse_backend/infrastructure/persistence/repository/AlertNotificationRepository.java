package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.AlertNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AlertNotificationRepository extends JpaRepository<AlertNotification, Long> {
    Optional<AlertNotification> findTopByContainerItemIdOrderBySentAtDesc(Long containerItemId);
    List<AlertNotification> findByContainerItemContainerUserIdOrderBySentAtDesc(Long userId);
}