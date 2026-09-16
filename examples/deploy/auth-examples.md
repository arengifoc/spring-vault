# Ejemplos de despliegue por metodo de autenticacion

Este archivo muestra ejemplos didacticos para ejecutar la aplicacion con Token, Kubernetes y AppRole.

## 1) Docker + Token

```bash
docker run -d \
  --name spring-vault-token \
  -p 8080:8080 \
  -e VAULT_URI=http://host.docker.internal:8200 \
  -e VAULT_AUTH_METHOD=token \
  -e VAULT_TOKEN=root \
  -e VAULT_TRANSIT_KEY=demo-key \
  spring-vault-transit-demo:1.0.0
```

## 2) Docker + AppRole

```bash
docker run -d \
  --name spring-vault-approle \
  -p 8080:8080 \
  -e VAULT_URI=http://vault.my-domain:8200 \
  -e VAULT_AUTH_METHOD=approle \
  -e VAULT_APPROLE_PATH=approle \
  -e VAULT_ROLE_ID=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx \
  -e VAULT_SECRET_ID=yyyyyyyy-yyyy-yyyy-yyyy-yyyyyyyyyyyy \
  -e VAULT_TRANSIT_KEY=demo-key \
  spring-vault-transit-demo:1.0.0
```

## 3) Kubernetes + Kubernetes Auth

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: spring-vault-app
spec:
  replicas: 1
  selector:
    matchLabels:
      app: spring-vault-app
  template:
    metadata:
      labels:
        app: spring-vault-app
    spec:
      serviceAccountName: spring-vault-sa
      containers:
      - name: app
        image: spring-vault-transit-demo:1.0.0
        env:
        - name: VAULT_URI
          value: http://vault.vault.svc.cluster.local:8200
        - name: VAULT_AUTH_METHOD
          value: kubernetes
        - name: VAULT_KUBERNETES_PATH
          value: kubernetes
        - name: VAULT_KUBERNETES_ROLE
          value: spring-vault-app
        - name: VAULT_KUBERNETES_TOKEN_FILE
          value: /var/run/secrets/kubernetes.io/serviceaccount/token
        - name: VAULT_TRANSIT_KEY
          value: demo-key
```

## Verificacion rapida

```bash
curl http://localhost:8080/actuator/health
```
