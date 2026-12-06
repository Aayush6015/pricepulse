package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component 
public class MyntraNormalizer implements UrlNormalizerStrategy {
    private static final Pattern STYLE_ID_PATTERN = Pattern.compile("/(\\d{5,12})/buy(?:[/?#]|$)");

    @Override 
    public boolean supports(String normalizerHost) {
        return normalizerHost.equals("myntra.com") || normalizerHost.endsWith(".myntra.com");
    }

    @Override 
    public NormalizedLink normalize(String expandedUrl) {
        Matcher matcher = STYLE_ID_PATTERN.matcher(expandedUrl);
        if(!matcher.find())
        {
            throw new UrlNormalizationException("Could not extract Myntra numeric Style ID before /buy from URL: " + expandedUrl); }
        String styleId = matcher.group(1).toUpperCase(Locale.ROOT);
        String canonicalUrl = "https://www.myntra.com/p/b/i/" + styleId + "/buy";        
        return new NormalizedLink(StoreType.MYNTRA,styleId,canonicalUrl);
    }
}
