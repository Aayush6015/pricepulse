package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;

public interface UrlNormalizerStrategy {
    boolean supports(String normalizerHost);
    NormalizedLink normalize(String expandedUrl);
}
