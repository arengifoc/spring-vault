package com.example.springvaulttransit.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public class DecryptRequest {
    
    @NotBlank(message = "El texto cifrado no puede estar vacío")
    @JsonProperty("ciphertext")
    private String ciphertext;
    
    @JsonProperty("context")
    private String context;
    
    public DecryptRequest() {}
    
    public DecryptRequest(String ciphertext, String context) {
        this.ciphertext = ciphertext;
        this.context = context;
    }

    public String getCiphertext() {
        return ciphertext;
    }

    public void setCiphertext(String ciphertext) {
        this.ciphertext = ciphertext;
    }

    public String getContext() {
        return context;
    }

    public void setContext(String context) {
        this.context = context;
    }
}