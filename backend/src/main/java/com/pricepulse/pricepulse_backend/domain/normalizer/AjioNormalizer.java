package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class AjioNormalizer implements UrlNormalizerStrategy {

    private static final Pattern AJIO_ID_PATTERN =
            Pattern.compile("/p/([A-Za-z0-9_-]+)(?:[/?#]|$)");

    @Override
    public boolean supports(String normalizedHost) {
        return normalizedHost.equals("ajio.com") || normalizedHost.endsWith(".ajio.com");
    }

    @Override
    public NormalizedLink normalize(String expandedUrl) {
        Matcher matcher = AJIO_ID_PATTERN.matcher(expandedUrl);
        if (!matcher.find()) {
            throw new UrlNormalizationException("Could not extract Ajio product code after /p/ from URL: " + expandedUrl);
        }
        String styleColorCode = matcher.group(1).toLowerCase(Locale.ROOT);
        String canonicalUrl = "https://www.ajio.com/item/p/" + styleColorCode;
        return new NormalizedLink(StoreType.AJIO, styleColorCode, canonicalUrl);
    }
}