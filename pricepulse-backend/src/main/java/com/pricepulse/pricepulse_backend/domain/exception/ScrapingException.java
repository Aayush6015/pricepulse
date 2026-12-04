package com.pricepulse.pricepulse_backend.domain.exception;

public class ScrapingException extends RuntimeException{
    
    private final int statusCode;

    public ScrapingException(String message){
        super(message);
        this.statusCode = -1;
    }

    public ScrapingException(String message, int statusCode){
        super(message);
        this.statusCode = statusCode;
    }

    public ScrapingException(String message, Throwable cause){
        super(message,cause);
        this.statusCode = -1;
    }

    public int getStatusCode(){
        return statusCode;
    }

}
