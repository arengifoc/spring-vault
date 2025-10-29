package com.example.springvaulttransit.controller;

import com.example.springvaulttransit.model.CryptographyResponse;
import com.example.springvaulttransit.model.DecryptRequest;
import com.example.springvaulttransit.model.EncryptRequest;
import com.example.springvaulttransit.service.CryptographyService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/crypto")
@CrossOrigin(origins = "*")
public class CryptographyController {

    private static final Logger logger = LoggerFactory.getLogger(CryptographyController.class);

    private final CryptographyService cryptographyService;

    public CryptographyController(CryptographyService cryptographyService) {
        this.cryptographyService = cryptographyService;
    }

    @PostMapping("/encrypt")
    public ResponseEntity<CryptographyResponse> encrypt(@Valid @RequestBody EncryptRequest request) {
        logger.info("Recibida solicitud de cifrado");
        
        CryptographyResponse response = cryptographyService.encrypt(request);
        
        if (response.isSuccess()) {
            logger.info("Cifrado completado exitosamente");
            return ResponseEntity.ok(response);
        } else {
            logger.error("Error en cifrado: {}", response.getMessage());
            return ResponseEntity.badRequest().body(response);
        }
    }

    @PostMapping("/decrypt")
    public ResponseEntity<CryptographyResponse> decrypt(@Valid @RequestBody DecryptRequest request) {
        logger.info("Recibida solicitud de descifrado");
        
        CryptographyResponse response = cryptographyService.decrypt(request);
        
        if (response.isSuccess()) {
            logger.info("Descifrado completado exitosamente");
            return ResponseEntity.ok(response);
        } else {
            logger.error("Error en descifrado: {}", response.getMessage());
            return ResponseEntity.badRequest().body(response);
        }
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        boolean isHealthy = cryptographyService.isVaultConnectionHealthy();
        
        Map<String, Object> healthStatus = Map.of(
            "status", isHealthy ? "UP" : "DOWN",
            "vault_connection", isHealthy ? "OK" : "ERROR",
            "service", "CryptographyService"
        );
        
        if (isHealthy) {
            return ResponseEntity.ok(healthStatus);
        } else {
            return ResponseEntity.status(503).body(healthStatus);
        }
    }

    @GetMapping("/info")
    public ResponseEntity<Map<String, String>> info() {
        Map<String, String> info = Map.of(
            "application", "Spring Vault Transit Demo",
            "version", "1.0.0",
            "description", "Demo de cifrado/descifrado usando Hashicorp Vault Transit Engine",
            "endpoints", "/api/crypto/encrypt, /api/crypto/decrypt, /api/crypto/health, /api/crypto/info"
        );
        
        return ResponseEntity.ok(info);
    }
}