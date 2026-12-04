package com.pricepulse.pricepulse_backend.infrastructure.notification;

import com.pricepulse.pricepulse_backend.domain.event.PriceDropDetectedEvent;

public interface AlertDispatcher {
    String channelName();
    boolean dispatch(PriceDropDetectedEvent event);
}