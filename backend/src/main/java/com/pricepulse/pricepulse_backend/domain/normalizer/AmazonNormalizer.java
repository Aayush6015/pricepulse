package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class AmazonNormalizer implements UrlNormalizerStrategy {
    private static final Pattern ASIN_PATTERN = Pattern.compile(
            "/(?:dp|gp/product|gp/aw/d|d)/([A-Za-z0-9]{10})(?:[/?&#]|$)",
            Pattern.CASE_INSENSITIVE
    );

    @Override
    public boolean supports(String normalizerHost) {
        return normalizerHost.equals("amazon.in") || normalizerHost.endsWith(".amazon.in");
    }

    @Override
    public NormalizedLink normalize(String expandedUrl) {
        Matcher matcher = ASIN_PATTERN.matcher(expandedUrl);
        if (!matcher.find()) {
            throw new UrlNormalizationException("Could not extract 10-character Amazon ASIN from URL: " + expandedUrl);
        }
        String asin = matcher.group(1).toUpperCase(Locale.ROOT);
        String canonicalUrl = "https://www.amazon.in/dp/" + asin;
        return new NormalizedLink(StoreType.AMAZON, asin, canonicalUrl);
    }
}