package com.example.springvaulttransit.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public class EncryptRequest {
    
    @NotBlank(message = "El texto a cifrar no puede estar vacío")
    @JsonProperty("plaintext")
    private String plaintext;
    
    @JsonProperty("context")
    private String context;
    
    public EncryptRequest() {}
    
    public EncryptRequest(String plaintext, String context) {
        this.plaintext = plaintext;
        this.context = context;
    }

    public String getPlaintext() {
        return plaintext;
    }

    public void setPlaintext(String plaintext) {
        this.plaintext = plaintext;
    }

    public String getContext() {
        return context;
    }

    public void setContext(String context) {
        this.context = context;
    }
}