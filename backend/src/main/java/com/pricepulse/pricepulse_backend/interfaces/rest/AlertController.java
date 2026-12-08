package com.pricepulse.pricepulse_backend.interfaces.rest;

import com.pricepulse.pricepulse_backend.application.dto.AlertNotificationResponse;
import com.pricepulse.pricepulse_backend.application.service.AlertNotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/alerts")
public class AlertController {

    private final AlertNotificationService alertNotificationService;

    public AlertController(AlertNotificationService alertNotificationService) {
        this.alertNotificationService = alertNotificationService;
    }

    @GetMapping
    public ResponseEntity<List<AlertNotificationResponse>> getUserAlerts(@PathVariable Long userId) {
        return ResponseEntity.ok(alertNotificationService.getUserAlerts(userId));
    }

    @PatchMapping("/{alertId}/read")
    public ResponseEntity<Void> markAlertAsRead(
            @PathVariable Long userId,
            @PathVariable Long alertId
    ) {
        alertNotificationService.markAlertAsRead(userId, alertId);
        return ResponseEntity.noContent().build();
    }
}