package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class SouledStoreNormalizer implements UrlNormalizerStrategy {

    private static final Pattern SLUG_PATTERN =
            Pattern.compile("/product/([A-Za-z0-9-]+)(?:[/?#]|$)");

    @Override
    public boolean supports(String normalizedHost) {
        return normalizedHost.equals("thesouledstore.com") || normalizedHost.endsWith(".thesouledstore.com");
    }

    @Override
    public NormalizedLink normalize(String expandedUrl) {
        Matcher matcher = SLUG_PATTERN.matcher(expandedUrl);
        if (!matcher.find()) {
            throw new UrlNormalizationException("Could not extract The Souled Store product slug from URL: " + expandedUrl);
        }
        String slug = matcher.group(1).toLowerCase(Locale.ROOT);
        String canonicalUrl = "https://www.thesouledstore.com/product/" + slug;
        return new NormalizedLink(StoreType.SOULED_STORE, slug, canonicalUrl);
    }
}