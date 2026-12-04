package com.pricepulse.pricepulse_backend.infrastructure.notification;

import com.pricepulse.pricepulse_backend.domain.event.PriceDropDetectedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingAlertDispatcher implements AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(LoggingAlertDispatcher.class);

    @Override
    public String channelName() {
        return "LOG";
    }

    @Override
    public boolean dispatch(PriceDropDetectedEvent event) {
        log.info(
                "[PRICE DROP ALERT] To: {} | Product: '{}' | Store: {} | Current: ₹{} (Target: ₹{}) | Link: {}",
                event.recipientEmail(),
                event.productName(),
                event.storeName(),
                event.currentPrice(),
                event.targetPrice(),
                event.productUrl()
        );
        return true;
    }
}