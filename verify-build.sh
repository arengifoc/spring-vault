#!/bin/bash

echo "Spring Vault Transit Demo - Verificación de Construcción"
echo "============================================================"

# Verificar si Java está instalado
if ! command -v java &> /dev/null; then
    echo "ERROR: Java no está instalado. Se necesita Java 17+"
    exit 1
fi

# Verificar versión de Java
JAVA_VERSION=$(java -version 2>&1 | head -n1 | cut -d'"' -f2 | cut -d'.' -f1)
if [ "$JAVA_VERSION" -lt 17 ]; then
    echo "ERROR: Se necesita Java 17+. Versión actual: $JAVA_VERSION"
    echo "INFO: Usando Docker para compilar..."
    USE_DOCKER=true
else
    echo "OK: Java $JAVA_VERSION encontrado"
    USE_DOCKER=false
fi

# Verificar Maven si no usamos Docker
if [ "$USE_DOCKER" = false ]; then
    if ! command -v mvn &> /dev/null; then
        echo "ERROR: Maven no está instalado. Usando Docker..."
        USE_DOCKER=true
    else
        echo "OK: Maven encontrado"
    fi
fi

echo ""
echo "Compilando proyecto..."

if [ "$USE_DOCKER" = true ]; then
    echo "INFO: Usando Docker para compilar..."
    docker run --rm -v "$(pwd)":/app -w /app maven:3.9.4-eclipse-temurin-17 mvn clean compile -q
    if [ $? -eq 0 ]; then
        echo "OK: Compilación exitosa con Docker"
    else
        echo "ERROR: Error en la compilación con Docker"
        exit 1
    fi
else
    echo "INFO: Usando Maven local..."
    mvn clean compile -q
    if [ $? -eq 0 ]; then
        echo "OK: Compilación exitosa con Maven local"
    else
        echo "ERROR: Error en la compilación con Maven local"
        exit 1
    fi
fi

echo ""
echo "Verificando estructura del proyecto..."

# Verificar archivos clave
files_to_check=(
    "src/main/java/com/example/springvaulttransit/SpringVaultTransitApplication.java"
    "src/main/java/com/example/springvaulttransit/config/VaultConfig.java"
    "src/main/java/com/example/springvaulttransit/service/CryptographyService.java"
    "src/main/java/com/example/springvaulttransit/controller/CryptographyController.java"
    "src/main/resources/application.yml"
    "Dockerfile"
    "scripts/setup-vault-dev.sh"
    "pom.xml"
)

all_present=true
for file in "${files_to_check[@]}"; do
    if [ -f "$file" ]; then
        echo "OK: $file"
    else
        echo "ERROR: $file - FALTANTE"
        all_present=false
    fi
done

if [ "$all_present" = true ]; then
    echo ""
    echo "Verificación completada exitosamente!"
    echo ""
    echo "Próximos pasos:"
    echo "1. Configurar Hashicorp Vault con Docker"
    echo "2. Compilar JAR: mvn clean package -DskipTests"
    echo "3. Crear imagen Docker: docker build -t spring-vault-transit-demo:1.0.0 ."
    echo "4. Ejecutar aplicación con Docker"
    echo ""
    echo "Ver README.md para instrucciones detalladas"
else
    echo ""
    echo "ERROR: Algunos archivos están faltantes. Revisar el proyecto."
    exit 1
fi