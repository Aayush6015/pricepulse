package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component 
public class FlipkartNormalizer implements UrlNormalizerStrategy {
    private static final Pattern PID_PATTERN = Pattern.compile("[?&]pid=([A-Za-z0-9]+)(?:[&#]|$)");

    @Override 
    public boolean supports(String normalizerHost) {
        return normalizerHost.equals("flipkart.com") || normalizerHost.endsWith(".flipkart.com");
    }

    @Override 
    public NormalizedLink normalize(String expandedUrl) {
        Matcher matcher = PID_PATTERN.matcher(expandedUrl);
        if(!matcher.find())
        {
            throw new UrlNormalizationException("Could not extract Flipkart PID query parameter from URL: " + expandedUrl);        }
        String pid = matcher.group(1).toUpperCase(Locale.ROOT);
        String canonicalUrl = "https://www.flipkart.com/product/p/itme?pid=" + pid;
        return new NormalizedLink(StoreType.FLIPKART,pid,canonicalUrl);
    }
}
