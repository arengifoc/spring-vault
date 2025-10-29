# Spring Vault Transit Demo

Demostración de **Spring Vault** con el **motor de secretos transit** de **Hashicorp Vault** para operaciones de cifrado/descifrado.

**Documentación de referencia:**
- [HashiCorp Vault API Documentation](https://developer.hashicorp.com/vault/api-docs)
- [Spring Vault Reference Documentation](https://docs.spring.io/spring-vault/docs/current/reference/html/)

## Stack Técnico

- **Spring Boot 3.1.5** + Java 17
- **Spring Vault 3.1.0** + Transit Secrets Engine
- **Docker** para desarrollo y despliegue

## Requisitos

- Docker
- Hashicorp Vault ejecutándose

## Setup Rápido con Docker

### Opción 1: Script automatizado

```bash
# Ejecutar script para configurar Vault automáticamente
chmod +x scripts/setup-vault-dev.sh
./scripts/setup-vault-dev.sh
```

### Opción 2: Configuración manual

```bash
# Iniciar Vault en desarrollo
docker run -d --cap-add=IPC_LOCK \
  --name vault-dev \
  -p 8200:8200 \
  -e VAULT_DEV_ROOT_TOKEN_ID=root \
  vault:latest

# Configurar motor transit
docker exec vault-dev vault secrets enable transit
docker exec vault-dev vault write -f transit/keys/demo-key
```

**Referencias de API:**
- **Enable Secrets Engine:** [System Backend - Enable Secrets Engine](https://developer.hashicorp.com/vault/api-docs/system/mounts#enable-secrets-engine)
- **Create Transit Key:** [Transit Secrets Engine - Create Key](https://developer.hashicorp.com/vault/api-docs/secret/transit#create-key)

### Construir y ejecutar la aplicación

```bash
# Construir imagen
docker build -t spring-vault-transit-demo:1.0.0 .

# Ejecutar aplicación
docker run -d \
  --name vault-transit-demo \
  --link vault-dev:vault \
  -p 8080:8080 \
  -e VAULT_URI=http://vault:8200 \
  -e VAULT_TOKEN=root \
  -e VAULT_TRANSIT_KEY=demo-key \
  spring-vault-transit-demo:1.0.0
```

## API Endpoints

```bash
# Health check
curl http://localhost:8080/actuator/health

# Cifrar
curl -X POST http://localhost:8080/api/crypto/encrypt \
  -H "Content-Type: application/json" \
  -d '{"plaintext": "datos secretos", "context": "demo"}'

# Descifrar  
curl -X POST http://localhost:8080/api/crypto/decrypt \
  -H "Content-Type: application/json" \
  -d '{"ciphertext": "vault:v1:resultado...", "context": "demo"}'
```

## Configuración

### Variables de Entorno
- `VAULT_URI` - URL de Vault (default: http://localhost:8200)
- `VAULT_TOKEN` - Token de autenticación
- `VAULT_TRANSIT_KEY` - Nombre de la clave transit (default: demo-key)

### application.yml
```yaml
spring:
  cloud:
    vault:
      uri: ${VAULT_URI:http://localhost:8200}
      token: ${VAULT_TOKEN}
      kv:
        enabled: false
  application:
    name: spring-vault-transit-demo

vault:
  transit:
    key-name: ${VAULT_TRANSIT_KEY:demo-key}
```

## Componentes Clave

### VaultConfig.java
Configuración de Spring Vault con el template para operaciones transit:

```java
@Configuration
@EnableVault
public class VaultConfig extends AbstractVaultConfiguration {
    // Configuración del VaultTemplate para transit operations
}
```

### CryptographyService.java  
Servicio que encapsula las operaciones de cifrado/descifrado:

```java
@Service
public class CryptographyService {
    public String encrypt(String plaintext, String context);
    public String decrypt(String ciphertext, String context);
}
```

### CryptographyController.java
REST Controller con endpoints para las operaciones criptográficas:

```java
@RestController
@RequestMapping("/api/crypto")
public class CryptographyController {
    // POST /encrypt, POST /decrypt endpoints
}
```

## Integración con Vault

### Puntos de Invocación a Vault

La aplicación interactúa con Vault en los siguientes puntos:

#### 1. Autenticación (VaultConfig.java)
```java
@Configuration
@EnableVault
public class VaultConfig extends AbstractVaultConfiguration {
    @Override
    public VaultEndpoint vaultEndpoint() {
        return VaultEndpoint.create(vaultProperties.getUri());
    }
    
    @Override
    public ClientAuthentication clientAuthentication() {
        return new TokenAuthentication(vaultProperties.getToken());
    }
}
```

**Llamadas a Vault:**
- **Endpoint:** `GET /v1/auth/token/lookup-self` - Validación del token
- **Propósito:** Verificar que el token es válido y obtener metadatos
- **Documentación:** [Token Auth Method API](https://developer.hashicorp.com/vault/api-docs/auth/token#lookup-a-token-self)

#### 2. Operaciones Transit (CryptographyService.java)

**Cifrado:**
```java
public String encrypt(String plaintext, String context) {
    VaultTransitContext transitContext = VaultTransitContext.builder()
        .context(context)
        .build();
    
    VaultEncryptionResult result = vaultTemplate.opsForTransit()
        .encrypt(keyName, plaintext.getBytes(), transitContext);
    
    return result.getCiphertext();
}
```

**Llamadas a Vault:**
- **Endpoint:** `POST /v1/transit/encrypt/{key-name}`
- **Payload:** `{"plaintext": "base64-encoded-data", "context": "base64-encoded-context"}`
- **Respuesta:** `{"data": {"ciphertext": "vault:v1:encrypted-data"}}`
- **Documentación:** [Transit Secrets Engine - Encrypt Data](https://developer.hashicorp.com/vault/api-docs/secret/transit#encrypt-data)

**Descifrado:**
```java
public String decrypt(String ciphertext, String context) {
    VaultTransitContext transitContext = VaultTransitContext.builder()
        .context(context)
        .build();
    
    VaultDecryptionResult result = vaultTemplate.opsForTransit()
        .decrypt(keyName, ciphertext, transitContext);
    
    return new String(result.getPlaintext());
}
```

**Llamadas a Vault:**
- **Endpoint:** `POST /v1/transit/decrypt/{key-name}`
- **Payload:** `{"ciphertext": "vault:v1:encrypted-data", "context": "base64-encoded-context"}`
- **Respuesta:** `{"data": {"plaintext": "base64-encoded-original-data"}}`
- **Documentación:** [Transit Secrets Engine - Decrypt Data](https://developer.hashicorp.com/vault/api-docs/secret/transit#decrypt-data)

### Autenticación en Diferentes Entornos

#### Desarrollo Local (Actual)
```yaml
spring:
  cloud:
    vault:
      uri: http://localhost:8200
      token: root  # Token estático de desarrollo
```

**Características:**
- Token estático configurado directamente
- Sin rotación automática
- Acceso completo para desarrollo

#### Kubernetes (Alternativa)
```yaml
spring:
  cloud:
    vault:
      uri: http://vault.vault.svc.cluster.local:8200
      authentication: KUBERNETES
      kubernetes:
        role: spring-vault-app
        kubernetes-path: kubernetes
        service-account-token-file: /var/run/secrets/kubernetes.io/serviceaccount/token
```

**Diferencias clave:**

1. **Método de Autenticación:**
   - **Local:** Token estático (`TokenAuthentication`)
   - **Kubernetes:** Service Account JWT (`KubernetesAuthentication`)

2. **Flujo de Autenticación en Kubernetes:**
   ```java
   // Automático con Spring Vault
   // 1. Lee el JWT del ServiceAccount desde el filesystem
   // 2. Envía POST /v1/auth/kubernetes/login con:
   //    - jwt: <service-account-token>
   //    - role: spring-vault-app
   // 3. Recibe token temporal de Vault
   // 4. Usa token para operaciones subsequentes
   ```

3. **Configuración de Vault para Kubernetes:**
   ```bash
   # Habilitar método de auth Kubernetes
   vault auth enable kubernetes
   
   # Configurar Kubernetes auth
   vault write auth/kubernetes/config \
     token_reviewer_jwt="<service-account-jwt>" \
     kubernetes_host="https://kubernetes.default.svc.cluster.local:443" \
     kubernetes_ca_cert=@ca.crt
   
   # Crear rol para la aplicación
   vault write auth/kubernetes/role/spring-vault-app \
     bound_service_account_names=spring-vault-sa \
     bound_service_account_namespaces=default \
     policies=spring-vault-policy \
     ttl=1h
   ```
   
   **Referencias de API:**
   - **Enable Auth Method:** [System Backend - Enable Auth Method](https://developer.hashicorp.com/vault/api-docs/system/auth#enable-auth-method)
   - **Configure Kubernetes Auth:** [Kubernetes Auth Method - Configure Method](https://developer.hashicorp.com/vault/api-docs/auth/kubernetes#configure-method)
   - **Create Role:** [Kubernetes Auth Method - Create Role](https://developer.hashicorp.com/vault/api-docs/auth/kubernetes#create-role)

4. **Políticas de Seguridad:**
   ```hcl
   # spring-vault-policy.hcl
   path "transit/encrypt/demo-key" {
     capabilities = ["update"]
   }
   
   path "transit/decrypt/demo-key" {
     capabilities = ["update"]
   }
   
   path "transit/keys/demo-key" {
     capabilities = ["read"]
   }
   ```

5. **Ventajas del Método Kubernetes:**
   - **Rotación automática:** Tokens se renuevan automáticamente
   - **Principio de menor privilegio:** Permisos específicos por rol
   - **Integración nativa:** Usa identidad del pod
   - **Sin secretos hardcodeados:** No tokens en configuración