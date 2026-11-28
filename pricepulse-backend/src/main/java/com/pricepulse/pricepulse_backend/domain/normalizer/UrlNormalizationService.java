package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.List;

@Service
public class UrlNormalizationService {
    
    private final List<UrlNormalizerStrategy> strategies;
    private final RedirectResolver redirectResolver;

    public UrlNormalizationService(List<UrlNormalizerStrategy> strategies,RedirectResolver redirectResolver)
    {
        this.strategies = strategies;
        this.redirectResolver = redirectResolver;
    }

    public NormalizedLink normalize(String rawUrl)
    {
        if(rawUrl == null || rawUrl.isBlank()){
            throw new UrlNormalizationException("Product URL cannot be blank");
        }
        String expandedUrl = redirectResolver.resolve(rawUrl.trim());
        URI uri = HttpRedirectResolver.parseUri(expandedUrl);
        String host = HttpRedirectResolver.extractNormalizedHost(uri);

        return strategies.stream()
            .filter(strategy -> strategy.supports(host))
            .findFirst()
            .orElseThrow(()-> new UrlNormalizationException("Unsupported e-commerce store: " + host))
            .normalize(expandedUrl);
    }
}
