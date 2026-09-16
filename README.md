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
- `VAULT_URI` - URL de Vault (default: http://vault.default.svc.cluster.local:8200)
- `VAULT_AUTH_METHOD` - Método de autenticación: `token`, `kubernetes`, `approle` (default: `token`)
- `VAULT_TOKEN` - Token de autenticación (cuando `VAULT_AUTH_METHOD=token`)
- `VAULT_KUBERNETES_PATH` - Path auth kubernetes en Vault (default: `kubernetes`)
- `VAULT_KUBERNETES_ROLE` - Rol Kubernetes en Vault (cuando `VAULT_AUTH_METHOD=kubernetes`)
- `VAULT_KUBERNETES_TOKEN_FILE` - Ruta del JWT de ServiceAccount (default: `/var/run/secrets/kubernetes.io/serviceaccount/token`)
- `VAULT_APPROLE_PATH` - Path auth AppRole en Vault (default: `approle`)
- `VAULT_ROLE_ID` - Role ID de AppRole (cuando `VAULT_AUTH_METHOD=approle`)
- `VAULT_SECRET_ID` - Secret ID de AppRole (cuando `VAULT_AUTH_METHOD=approle`)
- `VAULT_TRANSIT_KEY` - Nombre de la clave transit (default: `demo-key`)

Ejemplo listo para copiar de variables:
- [`.env.example`](.env.example)

Ejemplos de despliegue (Docker/Kubernetes) por método:
- [`examples/deploy/auth-examples.md`](examples/deploy/auth-examples.md)

### application.yml
```yaml
spring:
  vault:
    uri: ${VAULT_URI:http://vault.default.svc.cluster.local:8200}
    authentication: ${VAULT_AUTH_METHOD:token}
    token: ${VAULT_TOKEN:}
    kubernetes:
      path: ${VAULT_KUBERNETES_PATH:kubernetes}
      role: ${VAULT_KUBERNETES_ROLE:}
      service-account-token-file: ${VAULT_KUBERNETES_TOKEN_FILE:/var/run/secrets/kubernetes.io/serviceaccount/token}
    app-role:
      path: ${VAULT_APPROLE_PATH:approle}
      role-id: ${VAULT_ROLE_ID:}
      secret-id: ${VAULT_SECRET_ID:}
    transit:
      key-name: ${VAULT_TRANSIT_KEY:demo-key}
    kv:
      enabled: false
  application:
    name: spring-vault-transit-demo
```

### Configuración TLS/SSL

Para conexiones seguras con Vault (HTTPS), es necesario configurar la validación de certificados TLS.

#### Opción 1: Usando Truststore (Recomendado para Producción)

```yaml
spring:
  cloud:
    vault:
      uri: https://vault.example.com:8200  # Usar HTTPS
      ssl:
        trust-store: file:/etc/vault/certs/truststore.jks
        trust-store-password: ${TRUSTSTORE_PASSWORD}
        trust-store-type: JKS  # Opcional: JKS (default), PKCS12
```

**Parámetros SSL disponibles:**
- `trust-store` - Ruta al Java KeyStore con certificados CA confiables
- `trust-store-password` - Contraseña del truststore (usar variable de entorno)
- `trust-store-type` - Tipo de keystore: `JKS`, `PKCS12`, `PEM`

**Crear truststore desde certificado CA:**
```bash
# Desde certificado PEM
keytool -import -trustcacerts \
  -alias vault-ca \
  -file /path/to/vault-ca.crt \
  -keystore truststore.jks \
  -storepass changeit

# Verificar contenido
keytool -list -keystore truststore.jks -storepass changeit
```

#### Opción 2: Usando Certificado PEM Directamente

```yaml
spring:
  cloud:
    vault:
      uri: https://vault.example.com:8200
      ssl:
        cert-auth-path: file:/etc/vault/certs/ca.crt
```

#### Opción 3: Configuración Programática con SslConfiguration

Para casos más complejos, configurar en `VaultConfig.java`:

```java
@Configuration
@EnableVault
public class VaultConfig extends AbstractVaultConfiguration {
    
    @Value("${spring.cloud.vault.uri}")
    private String vaultUri;
    
    @Value("${spring.cloud.vault.ssl.trust-store:}")
    private String trustStore;
    
    @Value("${spring.cloud.vault.ssl.trust-store-password:}")
    private String trustStorePassword;
    
    @Override
    public VaultEndpoint vaultEndpoint() {
        return VaultEndpoint.from(URI.create(vaultUri));
    }
    
    @Override
    public ClientAuthentication clientAuthentication() {
        return new TokenAuthentication(vaultToken);
    }
    
    @Override
    public SslConfiguration sslConfiguration() {
        if (StringUtils.hasText(trustStore)) {
            KeyStoreConfiguration keystore = KeyStoreConfiguration.of(
                new FileSystemResource(trustStore),
                trustStorePassword.toCharArray()
            );
            return SslConfiguration.forTrustStore(keystore);
        }
        
        // Sin configuración TLS (solo para desarrollo)
        return SslConfiguration.unconfigured();
    }
}
```

**Cargar certificado PEM personalizado:**
```java
@Override
public SslConfiguration sslConfiguration() {
    try {
        // Cargar certificado CA desde classpath o filesystem
        Resource caResource = new ClassPathResource("vault-ca.crt");
        // O: new FileSystemResource("/etc/vault/certs/ca.crt")
        
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        Certificate cert = cf.generateCertificate(caResource.getInputStream());
        
        // Crear truststore en memoria
        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null);
        trustStore.setCertificateEntry("vault-ca", cert);
        
        return SslConfiguration.create(trustStore);
    } catch (Exception e) {
        throw new VaultException("Failed to load CA certificate", e);
    }
}
```

#### Configuración en Kubernetes

**ConfigMap con certificado CA:**
```yaml
apiVersion: v1
kind: ConfigMap
metadata:
  name: vault-ca-cert
  namespace: default
data:
  ca.crt: |
    -----BEGIN CERTIFICATE-----
    MIIDXTCCAkWgAwIBAgIJAKL3Xz...
    -----END CERTIFICATE-----
```

**Deployment con certificado montado:**
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: spring-vault-app
spec:
  template:
    spec:
      containers:
      - name: app
        image: spring-vault-transit-demo:1.0.0
        env:
        - name: SPRING_CLOUD_VAULT_URI
          value: "https://vault.vault.svc.cluster.local:8200"
        - name: SPRING_CLOUD_VAULT_SSL_CERT_AUTH_PATH
          value: "file:/etc/vault/certs/ca.crt"
        volumeMounts:
        - name: vault-ca
          mountPath: /etc/vault/certs
          readOnly: true
      volumes:
      - name: vault-ca
        configMap:
          name: vault-ca-cert
```

**Con Secret para truststore:**
```yaml
apiVersion: v1
kind: Secret
metadata:
  name: vault-tls-secret
type: Opaque
data:
  truststore.jks: <base64-encoded-jks>
  truststore-password: Y2hhbmdlaXQ=  # base64 de "changeit"
---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: spring-vault-app
spec:
  template:
    spec:
      containers:
      - name: app
        image: spring-vault-transit-demo:1.0.0
        env:
        - name: SPRING_CLOUD_VAULT_URI
          value: "https://vault.vault.svc.cluster.local:8200"
        - name: SPRING_CLOUD_VAULT_SSL_TRUST_STORE
          value: "file:/etc/vault/certs/truststore.jks"
        - name: SPRING_CLOUD_VAULT_SSL_TRUST_STORE_PASSWORD
          valueFrom:
            secretKeyRef:
              name: vault-tls-secret
              key: truststore-password
        volumeMounts:
        - name: vault-truststore
          mountPath: /etc/vault/certs
          readOnly: true
      volumes:
      - name: vault-truststore
        secret:
          secretName: vault-tls-secret
          items:
          - key: truststore.jks
            path: truststore.jks
```

#### Deshabilitar Verificación TLS (Solo Desarrollo)

```yaml
spring:
  cloud:
    vault:
      uri: https://localhost:8200
      ssl:
        enabled-protocols: TLSv1.2,TLSv1.3
        verify: false  # NUNCA usar en producción
```

**O mediante código:**
```java
@Override
public SslConfiguration sslConfiguration() {
    // ADVERTENCIA: Solo para desarrollo local
    return SslConfiguration.create(
        SSLContext.getDefault(),
        (hostname, session) -> true  // Trust all certificates
    );
}
```

**⚠️ Advertencia de Seguridad:** Deshabilitar la verificación TLS elimina protección contra ataques man-in-the-middle. Solo usar en entornos de desarrollo aislados.

#### Troubleshooting TLS

**Verificar conectividad TLS:**
```bash
# Verificar certificado del servidor
openssl s_client -connect vault.example.com:8200 -showcerts

# Verificar que el CA está en el truststore
keytool -list -keystore truststore.jks -storepass changeit | grep vault-ca

# Test de conexión desde el pod
kubectl exec -it <pod-name> -- curl -v https://vault.vault.svc.cluster.local:8200/v1/sys/health
```

**Errores comunes:**
- **`SSLHandshakeException`** - Certificado no confiable o expirado
  - Solución: Verificar que el CA correcto está en el truststore
  
- **`CertificateException: No subject alternative names`** - Hostname no coincide
  - Solución: Verificar que el certificado incluye el hostname/IP en SAN
  
- **`FileNotFoundException: truststore.jks`** - Ruta incorrecta
  - Solución: Verificar que el archivo está montado correctamente en el pod

- **`IOException: Invalid keystore format`** - Formato incorrecto
  - Solución: Verificar el tipo de keystore (JKS vs PKCS12)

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
Este proyecto permite cambiar el método de autenticación sin modificar código Java,
solo cambiando variables de entorno.

Archivos de referencia:
- [`.env.example`](.env.example)
- [`examples/deploy/auth-examples.md`](examples/deploy/auth-examples.md)

#### Cargar variables desde archivo `.env`

Si quieres evitar exportar variables manualmente en cada sesión, puedes partir de `.env.example`.

```bash
cp .env.example .env
```

Luego edita `.env` y deja habilitada solo la sección del método que usarás.

##### Opción A: Docker Compose

Compose carga automáticamente el archivo `.env` del directorio actual.

Ejemplo mínimo de `compose.yaml`:

```yaml
services:
  app:
    image: spring-vault-transit-demo:1.0.0
    ports:
      - "8080:8080"
    env_file:
      - .env
```

Ejecución:

```bash
docker compose up -d
```

##### Opción B: `direnv` (terminal local)

`direnv` carga variables automáticamente cuando entras al directorio del proyecto.

1. Instala `direnv` en tu sistema.
2. Crea un archivo `.envrc`:

```bash
dotenv .env
```

3. Autoriza el directorio:

```bash
direnv allow
```

Desde ese momento, al entrar a la carpeta del proyecto tendrás cargadas las variables de `.env`.

Valor esperado en `VAULT_AUTH_METHOD`:
- `token`
- `kubernetes`
- `approle`

#### Opción 1: Token (simple para local/dev)

```bash
export VAULT_URI=http://localhost:8200
export VAULT_AUTH_METHOD=token
export VAULT_TOKEN=root
export VAULT_TRANSIT_KEY=demo-key
```

**Cuándo usarlo:** desarrollo local rápido o pruebas manuales.

#### Opción 2: Kubernetes Auth (ideal dentro de cluster)

```bash
export VAULT_URI=http://vault.vault.svc.cluster.local:8200
export VAULT_AUTH_METHOD=kubernetes
export VAULT_KUBERNETES_PATH=kubernetes
export VAULT_KUBERNETES_ROLE=spring-vault-app
export VAULT_KUBERNETES_TOKEN_FILE=/var/run/secrets/kubernetes.io/serviceaccount/token
export VAULT_TRANSIT_KEY=demo-key
```

**Qué hace la app:**
- Lee el JWT del ServiceAccount desde `VAULT_KUBERNETES_TOKEN_FILE`.
- Hace login en Vault con el rol `VAULT_KUBERNETES_ROLE`.
- Usa el token resultante para operaciones Transit.

#### Opción 3: AppRole (ideal para VMs, jobs y entornos no-K8s)

```bash
export VAULT_URI=http://vault.my-domain:8200
export VAULT_AUTH_METHOD=approle
export VAULT_APPROLE_PATH=approle
export VAULT_ROLE_ID=<tu-role-id>
export VAULT_SECRET_ID=<tu-secret-id>
export VAULT_TRANSIT_KEY=demo-key
```

**Qué hace la app:**
- Envía `role_id` + `secret_id` al endpoint `auth/approle/login`.
- Recibe un token de Vault y lo utiliza para cifrar/descifrar.

#### Ejemplo didáctico por entorno

**Caso A (local):** usa Token.

```bash
VAULT_AUTH_METHOD=token VAULT_TOKEN=root mvn spring-boot:run
```

**Caso B (pod en Kubernetes):** usa Kubernetes Auth.

```yaml
env:
  - name: VAULT_AUTH_METHOD
    value: kubernetes
  - name: VAULT_KUBERNETES_ROLE
    value: spring-vault-app
  - name: VAULT_KUBERNETES_TOKEN_FILE
    value: /var/run/secrets/kubernetes.io/serviceaccount/token
```

**Caso C (servidor Linux fuera de K8s):** usa AppRole.

```bash
VAULT_AUTH_METHOD=approle \
VAULT_ROLE_ID=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx \
VAULT_SECRET_ID=yyyyyyyy-yyyy-yyyy-yyyy-yyyyyyyyyyyy \
java -jar target/spring-vault-transit-demo-1.0.0.jar
```

#### Validaciones configuradas en la app

La aplicación falla al iniciar si faltan credenciales requeridas para el método elegido:
- `token` requiere `VAULT_TOKEN`
- `kubernetes` requiere `VAULT_KUBERNETES_ROLE`
- `approle` requiere `VAULT_ROLE_ID` y `VAULT_SECRET_ID`

Esto evita errores silenciosos y facilita troubleshooting temprano.

## Seguridad y Mejores Prácticas
