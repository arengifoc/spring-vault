#!/bin/bash

# Script para configurar Vault en desarrollo usando Docker
# NOTA: Solo para desarrollo - NO usar en producción

echo "=== Configurando Vault con Docker para Demo ==="

# Variables
VAULT_CONTAINER_NAME="vault-dev"
VAULT_PORT="8200"
VAULT_DEV_ROOT_TOKEN="root"
TRANSIT_KEY_NAME="demo-key"

# Función para verificar si Docker está disponible
check_docker() {
    if ! command -v docker &> /dev/null; then
        echo "Error: Docker no está instalado o no está en el PATH"
        exit 1
    fi
}

# Función para verificar si Vault está corriendo
check_vault() {
    curl -s http://localhost:$VAULT_PORT/v1/sys/health > /dev/null
    return $?
}

# Función para esperar a que Vault esté listo
wait_for_vault() {
    echo "Esperando a que Vault esté listo..."
    for ((i=1; i<=30; i++)); do
        if check_vault; then
            echo "Vault está listo!"
            return 0
        fi
        echo "Intento $i/30..."
        sleep 2
    done
    echo "Error: Vault no respondió después de 60 segundos"
    return 1
}

# Verificar Docker
check_docker

# Verificar si ya existe un contenedor con el mismo nombre
if docker ps -a --format "table {{.Names}}" | grep -q "^$VAULT_CONTAINER_NAME$"; then
    echo "Contenedor $VAULT_CONTAINER_NAME ya existe."
    
    # Si está corriendo, verificar si responde
    if docker ps --format "table {{.Names}}" | grep -q "^$VAULT_CONTAINER_NAME$"; then
        if check_vault; then
            echo "Vault ya está corriendo y responde correctamente."
        else
            echo "Contenedor está corriendo pero Vault no responde. Reiniciando..."
            docker stop $VAULT_CONTAINER_NAME
            docker start $VAULT_CONTAINER_NAME
            wait_for_vault || exit 1
        fi
    else
        echo "Iniciando contenedor existente..."
        docker start $VAULT_CONTAINER_NAME
        wait_for_vault || exit 1
    fi
else
    echo "Creando y iniciando nuevo contenedor de Vault..."
    docker run -d \
        --name $VAULT_CONTAINER_NAME \
        --cap-add=IPC_LOCK \
        -p $VAULT_PORT:8200 \
        -e VAULT_ADDR=http://localhost:8200 \
        -e VAULT_TOKEN=root \
        -e VAULT_DEV_ROOT_TOKEN_ID=$VAULT_DEV_ROOT_TOKEN \
        hashicorp/vault:1.21.0
    
    wait_for_vault || exit 1
fi

echo ""
echo "Configurando motor de secretos transit..."

# Habilitar el motor de secretos transit
echo "Habilitando motor de secretos transit..."
docker exec $VAULT_CONTAINER_NAME vault secrets enable transit

# Crear clave de cifrado
echo "Creando clave de cifrado: $TRANSIT_KEY_NAME"
docker exec $VAULT_CONTAINER_NAME vault write -f transit/keys/$TRANSIT_KEY_NAME

# Verificar configuración
echo "Verificando configuración..."
docker exec $VAULT_CONTAINER_NAME vault read transit/keys/$TRANSIT_KEY_NAME

echo ""
echo "=== Configuración Completada ==="
echo "Vault está corriendo en: http://localhost:$VAULT_PORT"
echo "Token de desarrollo: $VAULT_DEV_ROOT_TOKEN"
echo "Clave de transit: $TRANSIT_KEY_NAME"
echo "Contenedor Docker: $VAULT_CONTAINER_NAME"
echo ""
echo "Variables de entorno para la aplicación:"
echo "export VAULT_URI=http://localhost:$VAULT_PORT"
echo "export VAULT_TOKEN=$VAULT_DEV_ROOT_TOKEN"
echo "export VAULT_TRANSIT_KEY=$TRANSIT_KEY_NAME"
echo ""
echo "Para probar manualmente:"
echo "docker exec $VAULT_CONTAINER_NAME vault write transit/encrypt/$TRANSIT_KEY_NAME plaintext=\$(echo 'hello world' | base64)"
echo ""
echo "Para detener Vault:"
echo "docker stop $VAULT_CONTAINER_NAME"
echo ""
echo "Para eliminar completamente:"
echo "docker stop $VAULT_CONTAINER_NAME && docker rm $VAULT_CONTAINER_NAME"