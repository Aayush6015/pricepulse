package com.pricepulse.pricepulse_backend.domain.exception;

public class UrlNormalizationException extends RuntimeException {
    public UrlNormalizationException(String message){
        super(message);
    }

    public UrlNormalizationException(String message, Throwable cause) {
        super(message,cause);
    }
}
