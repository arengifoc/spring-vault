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

### Archivo de configuración de Spring

La aplicación usa el archivo [`src/main/resources/application.yml`](src/main/resources/application.yml), que Spring Boot carga automáticamente al iniciar.

Notas importantes:
- Este proyecto usa `application.yml` (no `application.yaml`).
- La mayor parte de la configuración se inyecta con variables de entorno (`VAULT_URI`, `VAULT_AUTH_METHOD`, etc.).
- Para HTTPS hacia Vault, la forma recomendada en este repo es configurar truststore a nivel JVM con `JAVA_TOOL_OPTIONS`.

### Configuración TLS/SSL (recomendada para este proyecto)

Para conexiones seguras con Vault (HTTPS), usa truststore Java + `docker-compose.yaml`.

#### 1) Crear `vault-truststore.jks`

```bash
mkdir -p certs

keytool -importcert -trustcacerts \
  -alias vault-ca \
  -file /ruta/a/ca.crt \
  -keystore certs/vault-truststore.jks \
  -storepass changeit \
  -noprompt

keytool -list -keystore certs/vault-truststore.jks -storepass changeit
```

#### 2) Referenciarlo desde [`docker-compose.yaml`](docker-compose.yaml)

```yaml
services:
  demo-transit:
    environment:
      VAULT_URI: "https://vault.miempresa.com"
      JAVA_TOOL_OPTIONS: "-Djavax.net.ssl.trustStore=/app/certs/vault-truststore.jks -Djavax.net.ssl.trustStorePassword=${TRUSTSTORE_PASSWORD}"
    volumes:
      - ./certs/vault-truststore.jks:/app/certs/vault-truststore.jks:ro
```

#### 3) Levantar servicios

```bash
docker compose up -d
```

#### Troubleshooting rápido

- `SSLHandshakeException`: el CA no coincide o falta en el truststore.
- `CertificateException: No subject alternative names`: el hostname de `VAULT_URI` no está en el certificado.
- `FileNotFoundException: truststore.jks`: ruta o volumen incorrecto.
- `Invalid keystore format`: formato/archivo de truststore inválido.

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
