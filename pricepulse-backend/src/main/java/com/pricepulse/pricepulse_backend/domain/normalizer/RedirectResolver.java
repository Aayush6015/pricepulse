package com.pricepulse.pricepulse_backend.domain.normalizer;

@FunctionalInterface 
public interface RedirectResolver {
    String resolve(String rawUrl);
    
}
