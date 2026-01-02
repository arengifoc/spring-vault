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

#### Kubernetes (Producción)

##### Configuración de la Aplicación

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

**Parámetros de Autenticación Kubernetes:**

- **`authentication: KUBERNETES`** - Especifica el método de autenticación a usar
- **`role`** - Nombre del rol configurado en Vault que define los permisos (ej: `spring-vault-app`)
- **`kubernetes-path`** - Ruta del método de autenticación en Vault (default: `kubernetes`)
- **`service-account-token-file`** - Ubicación del JWT del ServiceAccount (default: `/var/run/secrets/kubernetes.io/serviceaccount/token`)

##### Configuración con LifecycleAwareSessionManager

Para un manejo inteligente y automático de sesiones con renovación de tokens, configurar `LifecycleAwareSessionManager`:

```java
@Configuration
@EnableVault
public class VaultConfig extends AbstractVaultConfiguration {
    
    @Value("${spring.cloud.vault.uri}")
    private String vaultUri;
    
    @Value("${spring.cloud.vault.kubernetes.role}")
    private String kubernetesRole;
    
    @Value("${spring.cloud.vault.kubernetes.kubernetes-path:kubernetes}")
    private String kubernetesPath;
    
    @Value("${spring.cloud.vault.kubernetes.service-account-token-file}")
    private String serviceAccountTokenFile;
    
    @Override
    public VaultEndpoint vaultEndpoint() {
        return VaultEndpoint.from(URI.create(vaultUri));
    }
    
    @Override
    public ClientAuthentication clientAuthentication() {
        // Configuración de Kubernetes Authentication
        KubernetesAuthenticationOptions options = KubernetesAuthenticationOptions
            .builder()
            .path(kubernetesPath)
            .role(kubernetesRole)
            .jwtSupplier(() -> {
                try {
                    return new String(Files.readAllBytes(
                        Paths.get(serviceAccountTokenFile)));
                } catch (IOException e) {
                    throw new VaultException("Failed to read service account token", e);
                }
            })
            .build();
            
        return new KubernetesAuthentication(options, restOperations());
    }
    
    @Bean
    @Override
    public SessionManager sessionManager() {
        // LifecycleAwareSessionManager maneja automáticamente:
        // - Renovación proactiva de tokens antes de expiración
        // - Re-autenticación automática si el token expira
        // - Revocación de tokens al shutdown de la aplicación
        return new LifecycleAwareSessionManager(
            clientAuthentication(),
            taskScheduler(),
            restOperations()
        );
    }
    
    @Bean
    public TaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("vault-");
        scheduler.initialize();
        return scheduler;
    }
    
    @Bean
    public VaultTemplate vaultTemplate() {
        return new VaultTemplate(vaultEndpoint(), clientAuthentication(), 
                                sessionManager());
    }
}
```

**Características de LifecycleAwareSessionManager:**

1. **Renovación Automática de Tokens:**
   - Monitorea el TTL del token actual
   - Renueva el token automáticamente antes de expiración (por defecto al 80% del TTL)
   - Evita interrupciones por tokens expirados

2. **Re-autenticación Automática:**
   - Si falla la renovación, intenta re-autenticarse automáticamente
   - Usa el JWT del ServiceAccount para obtener nuevo token de Vault
   - Transparente para la aplicación

3. **Gestión del Ciclo de Vida:**
   - Revoca tokens al apagar la aplicación (shutdown graceful)
   - Limpia recursos apropiadamente
   - Sigue las mejores prácticas de seguridad

4. **Configuración del TaskScheduler:**
   - Necesario para ejecutar tareas de renovación en background
   - Pool de threads dedicado para operaciones de Vault
   - Configurable según necesidades de la aplicación

##### Flujo de Autenticación en Kubernetes

**Diferencias clave:**

1. **Método de Autenticación:**
   - **Local:** Token estático (`TokenAuthentication`)
   - **Kubernetes:** Service Account JWT (`KubernetesAuthentication`)

2. **Flujo Detallado:**
   ```
   1. Spring Boot App inicia en Kubernetes Pod
   2. KubernetesAuthentication lee JWT del archivo:
      /var/run/secrets/kubernetes.io/serviceaccount/token
   3. Envía POST /v1/auth/kubernetes/login con:
      {
        "jwt": "<service-account-jwt-token>",
        "role": "spring-vault-app"
      }
   4. Vault valida el JWT con Kubernetes API Server
   5. Vault responde con token temporal + lease info:
      {
        "auth": {
          "client_token": "hvs.CAES...",
          "lease_duration": 3600,
          "renewable": true,
          "policies": ["spring-vault-policy"]
        }
      }
   6. LifecycleAwareSessionManager almacena token y programa renovación
   7. A los ~2880 segundos (80% de 3600s), renueva automáticamente:
      POST /v1/auth/token/renew-self
   8. Aplicación usa token para operaciones transit
   ```

**Referencias de API:**
- **Kubernetes Login:** [Kubernetes Auth Method - Login](https://developer.hashicorp.com/vault/api-docs/auth/kubernetes#login)
- **Token Renewal:** [Token Auth Method - Renew Token](https://developer.hashicorp.com/vault/api-docs/auth/token#renew-a-token-self)

##### Configuración de Vault para Kubernetes

**Paso 1: Habilitar el método de autenticación Kubernetes**
```bash
vault auth enable kubernetes
```

**Paso 2: Configurar la integración con Kubernetes**
```bash
# Obtener el JWT del revisor de tokens (desde dentro del cluster)
TOKEN_REVIEWER_JWT=$(kubectl get secret vault-auth-token -n vault \
  -o jsonpath='{.data.token}' | base64 -d)

# Obtener el certificado CA de Kubernetes
KUBERNETES_CA_CERT=$(kubectl config view --raw --minify --flatten \
  -o jsonpath='{.clusters[0].cluster.certificate-authority-data}' | base64 -d)

# Configurar Vault
vault write auth/kubernetes/config \
  token_reviewer_jwt="${TOKEN_REVIEWER_JWT}" \
  kubernetes_host="https://kubernetes.default.svc.cluster.local:443" \
  kubernetes_ca_cert="${KUBERNETES_CA_CERT}"
```

**Parámetros de Configuración:**
- **`token_reviewer_jwt`** - JWT de un ServiceAccount con permisos para validar tokens (TokenReview API)
- **`kubernetes_host`** - URL del API Server de Kubernetes (desde dentro del cluster)
- **`kubernetes_ca_cert`** - Certificado CA para verificar la conexión TLS con Kubernetes API

**Paso 3: Crear ServiceAccount en Kubernetes**
```yaml
# serviceaccount.yaml
apiVersion: v1
kind: ServiceAccount
metadata:
  name: spring-vault-sa
  namespace: default
---
apiVersion: rbac.authorization.k8s.io/v1
kind: ClusterRoleBinding
metadata:
  name: role-tokenreview-binding
roleRef:
  apiGroup: rbac.authorization.k8s.io
  kind: ClusterRole
  name: system:auth-delegator
subjects:
- kind: ServiceAccount
  name: vault-auth
  namespace: vault
```

**Paso 4: Crear rol en Vault para la aplicación**
```bash
vault write auth/kubernetes/role/spring-vault-app \
  bound_service_account_names=spring-vault-sa \
  bound_service_account_namespaces=default \
  policies=spring-vault-policy \
  ttl=1h \
  max_ttl=24h
```

**Parámetros del Rol:**
- **`bound_service_account_names`** - Nombres de ServiceAccounts permitidos (puede usar `*` para todos)
- **`bound_service_account_namespaces`** - Namespaces permitidos (separados por coma)
- **`policies`** - Políticas de Vault a asignar (definen permisos)
- **`ttl`** - Tiempo de vida del token (ej: `1h`, `30m`)
- **`max_ttl`** - TTL máximo para renovaciones
- **`audience`** (opcional) - Audiencia requerida en el JWT

**Paso 5: Crear política de acceso**
```bash
vault policy write spring-vault-policy - <<EOF
# Permisos para operaciones transit
path "transit/encrypt/demo-key" {
  capabilities = ["update"]
}

path "transit/decrypt/demo-key" {
  capabilities = ["update"]
}

path "transit/keys/demo-key" {
  capabilities = ["read"]
}

# Permiso para renovar el propio token
path "auth/token/renew-self" {
  capabilities = ["update"]
}

# Permiso para lookup del propio token
path "auth/token/lookup-self" {
  capabilities = ["read"]
}
EOF
```

**Paso 6: Deployment con ServiceAccount**
```yaml
# deployment.yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: spring-vault-app
  namespace: default
spec:
  replicas: 2
  selector:
    matchLabels:
      app: spring-vault-app
  template:
    metadata:
      labels:
        app: spring-vault-app
    spec:
      serviceAccountName: spring-vault-sa  # ServiceAccount asociado
      containers:
      - name: app
        image: spring-vault-transit-demo:1.0.0
        ports:
        - containerPort: 8080
        env:
        - name: SPRING_CLOUD_VAULT_URI
          value: "http://vault.vault.svc.cluster.local:8200"
        - name: SPRING_CLOUD_VAULT_AUTHENTICATION
          value: "KUBERNETES"
        - name: SPRING_CLOUD_VAULT_KUBERNETES_ROLE
          value: "spring-vault-app"
        - name: SPRING_CLOUD_VAULT_KUBERNETES_SERVICE_ACCOUNT_TOKEN_FILE
          value: "/var/run/secrets/kubernetes.io/serviceaccount/token"
        - name: VAULT_TRANSIT_KEY
          value: "demo-key"
        volumeMounts:
        - name: service-account-token
          mountPath: /var/run/secrets/kubernetes.io/serviceaccount
          readOnly: true
      volumes:
      - name: service-account-token
        projected:
          sources:
          - serviceAccountToken:
              path: token
              expirationSeconds: 7200  # Token se renueva cada 2h
```

**Referencias de API:**
- **Enable Auth Method:** [System Backend - Enable Auth Method](https://developer.hashicorp.com/vault/api-docs/system/auth#enable-auth-method)
- **Configure Kubernetes Auth:** [Kubernetes Auth Method - Configure Method](https://developer.hashicorp.com/vault/api-docs/auth/kubernetes#configure-method)
- **Create Role:** [Kubernetes Auth Method - Create Role](https://developer.hashicorp.com/vault/api-docs/auth/kubernetes#create-role)

##### Ventajas del Método Kubernetes con LifecycleAwareSessionManager

1. **Seguridad Mejorada:**
   - No hay tokens hardcodeados en configuración
   - Tokens temporales con TTL limitado
   - Principio de menor privilegio mediante políticas granulares
   - Identidad basada en ServiceAccount de Kubernetes

2. **Gestión Automática:**
   - Renovación proactiva de tokens sin intervención manual
   - Re-autenticación automática en caso de fallo
   - Revocación limpia al apagar la aplicación
   - Menos riesgo de interrupciones por tokens expirados

3. **Integración Nativa:**
   - Usa identidad del pod automáticamente
   - JWT inyectado por Kubernetes
   - No requiere configuración adicional de credenciales
   - Compatible con service mesh y políticas de red

4. **Observabilidad:**
   - Logs detallados de renovaciones y re-autenticaciones
   - Métricas de salud del SessionManager
   - Fácil troubleshooting de problemas de autenticación

##### Troubleshooting Autenticación Kubernetes

**Verificar JWT del ServiceAccount:**
```bash
kubectl exec -it <pod-name> -- cat /var/run/secrets/kubernetes.io/serviceaccount/token
```

**Verificar configuración de Vault:**
```bash
vault read auth/kubernetes/config
vault read auth/kubernetes/role/spring-vault-app
```

**Logs de la aplicación:**
```bash
# Buscar mensajes de autenticación y renovación
kubectl logs <pod-name> | grep -i "vault\|authentication\|session"
```

**Errores comunes:**
- **403 Permission denied:** Verificar políticas y binding del rol
- **Invalid JWT:** ServiceAccount no coincide con `bound_service_account_names`
- **Connection refused:** Verificar que Vault sea accesible desde el pod
- **Token renewal failed:** TTL puede ser muy corto, aumentar `max_ttl`

## Seguridad y Mejores Prácticas
