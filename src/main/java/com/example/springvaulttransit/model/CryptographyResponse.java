package com.example.springvaulttransit.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class CryptographyResponse {
    
    @JsonProperty("result")
    private String result;
    
    @JsonProperty("success")
    private boolean success;
    
    @JsonProperty("message")
    private String message;
    
    public CryptographyResponse() {}
    
    public CryptographyResponse(String result, boolean success, String message) {
        this.result = result;
        this.success = success;
        this.message = message;
    }
    
    public static CryptographyResponse success(String result) {
        return new CryptographyResponse(result, true, "Operación exitosa");
    }
    
    public static CryptographyResponse error(String message) {
        return new CryptographyResponse(null, false, message);
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}