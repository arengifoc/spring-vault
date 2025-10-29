package com.example.springvaulttransit.service;

import com.example.springvaulttransit.model.CryptographyResponse;
import com.example.springvaulttransit.model.DecryptRequest;
import com.example.springvaulttransit.model.EncryptRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.vault.core.VaultTransitOperations;
import org.springframework.vault.support.Ciphertext;
import org.springframework.vault.support.Plaintext;

@Service
public class CryptographyService {

    private static final Logger logger = LoggerFactory.getLogger(CryptographyService.class);

    private final VaultTransitOperations transitOperations;
    private final String transitKeyName;

    public CryptographyService(VaultTransitOperations transitOperations,
                              @Value("${spring.vault.transit.key-name}") String transitKeyName) {
        this.transitOperations = transitOperations;
        this.transitKeyName = transitKeyName;
    }

    public CryptographyResponse encrypt(EncryptRequest request) {
        try {
            logger.debug("Iniciando cifrado para texto de longitud: {}", request.getPlaintext().length());
            
            // Cifrar el texto - en Spring Vault 3.1.0 se simplificó la API
            Plaintext plaintext = Plaintext.of(request.getPlaintext());
            Ciphertext ciphertext = transitOperations.encrypt(transitKeyName, plaintext);

            String encryptedText = ciphertext.getCiphertext();
            logger.debug("Cifrado completado exitosamente");
            
            return CryptographyResponse.success(encryptedText);
            
        } catch (Exception e) {
            logger.error("Error durante el cifrado: {}", e.getMessage(), e);
            return CryptographyResponse.error("Error durante el cifrado: " + e.getMessage());
        }
    }

    public CryptographyResponse decrypt(DecryptRequest request) {
        try {
            logger.debug("Iniciando descifrado para ciphertext: {}", 
                        request.getCiphertext().substring(0, Math.min(20, request.getCiphertext().length())) + "...");
            
            // Descifrar el texto
            Ciphertext ciphertext = Ciphertext.of(request.getCiphertext());
            Plaintext plaintext = transitOperations.decrypt(transitKeyName, ciphertext);

            String decryptedText = plaintext.asString();
            logger.debug("Descifrado completado exitosamente");
            
            return CryptographyResponse.success(decryptedText);
            
        } catch (Exception e) {
            logger.error("Error durante el descifrado: {}", e.getMessage(), e);
            return CryptographyResponse.error("Error durante el descifrado: " + e.getMessage());
        }
    }

    public boolean isVaultConnectionHealthy() {
        try {
            // Intentar una operación simple para verificar la conexión
            String testText = "health-check";
            Plaintext plaintext = Plaintext.of(testText);
            transitOperations.encrypt(transitKeyName, plaintext);
            return true;
        } catch (Exception e) {
            logger.warn("Vault connection health check failed: {}", e.getMessage());
            return false;
        }
    }
}