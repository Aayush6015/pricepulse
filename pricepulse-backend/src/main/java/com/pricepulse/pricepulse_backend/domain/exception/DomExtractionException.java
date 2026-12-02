package com.pricepulse.pricepulse_backend.domain.exception;

public class DomExtractionException extends RuntimeException{
    public DomExtractionException(String message){
        super(message);
    }

    public DomExtractionException(String message,Throwable cause)
    {
        super(message,cause);
    }
}
