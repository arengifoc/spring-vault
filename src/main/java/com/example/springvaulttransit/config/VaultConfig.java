package com.example.springvaulttransit.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.vault.VaultException;
import org.springframework.vault.authentication.AppRoleAuthentication;
import org.springframework.vault.authentication.AppRoleAuthenticationOptions;
import org.springframework.vault.authentication.ClientAuthentication;
import org.springframework.vault.authentication.KubernetesAuthentication;
import org.springframework.vault.authentication.KubernetesAuthenticationOptions;
import org.springframework.vault.authentication.TokenAuthentication;
import org.springframework.vault.client.VaultEndpoint;
import org.springframework.vault.config.AbstractVaultConfiguration;
import org.springframework.vault.core.VaultTemplate;
import org.springframework.vault.core.VaultTransitOperations;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;

@Configuration
public class VaultConfig extends AbstractVaultConfiguration {

    @Value("${spring.vault.uri}")
    private String vaultUri;

    @Value("${spring.vault.authentication:token}")
    private String authMethod;

    @Value("${spring.vault.token:}")
    private String vaultToken;

    @Value("${spring.vault.kubernetes.path:kubernetes}")
    private String kubernetesPath;

    @Value("${spring.vault.kubernetes.role:}")
    private String kubernetesRole;

    @Value("${spring.vault.kubernetes.service-account-token-file:/var/run/secrets/kubernetes.io/serviceaccount/token}")
    private String kubernetesTokenFile;

    @Value("${spring.vault.app-role.path:approle}")
    private String appRolePath;

    @Value("${spring.vault.app-role.role-id:}")
    private String appRoleId;

    @Value("${spring.vault.app-role.secret-id:}")
    private String appRoleSecretId;

    @Override
    public VaultEndpoint vaultEndpoint() {
        return VaultEndpoint.from(URI.create(vaultUri));
    }

    @Override
    public ClientAuthentication clientAuthentication() {
        String auth = authMethod.toLowerCase(Locale.ROOT);

        switch (auth) {
            case "token":
                if (!StringUtils.hasText(vaultToken)) {
                    throw new IllegalStateException("spring.vault.token (VAULT_TOKEN) is required when spring.vault.authentication=token");
                }
                return new TokenAuthentication(vaultToken);
            case "kubernetes":
                return kubernetesAuthentication();
            case "approle":
            case "app-role":
                return appRoleAuthentication();
            default:
                throw new IllegalStateException("Unsupported spring.vault.authentication: " + authMethod
                    + ". Supported values: token, kubernetes, approle");
        }
    }

    private ClientAuthentication kubernetesAuthentication() {
        if (!StringUtils.hasText(kubernetesRole)) {
            throw new IllegalStateException("spring.vault.kubernetes.role (VAULT_KUBERNETES_ROLE) is required when spring.vault.authentication=kubernetes");
        }

        KubernetesAuthenticationOptions options = KubernetesAuthenticationOptions.builder()
            .path(kubernetesPath)
            .role(kubernetesRole)
            .jwtSupplier(() -> readKubernetesJwt(kubernetesTokenFile))
            .build();

        return new KubernetesAuthentication(options, restOperations());
    }

    private ClientAuthentication appRoleAuthentication() {
        if (!StringUtils.hasText(appRoleId) || !StringUtils.hasText(appRoleSecretId)) {
            throw new IllegalStateException("spring.vault.app-role.role-id (VAULT_ROLE_ID) and spring.vault.app-role.secret-id (VAULT_SECRET_ID) are required when spring.vault.authentication=approle");
        }

        AppRoleAuthenticationOptions options = AppRoleAuthenticationOptions.builder()
            .path(appRolePath)
            .roleId(AppRoleAuthenticationOptions.RoleId.provided(appRoleId))
            .secretId(AppRoleAuthenticationOptions.SecretId.provided(appRoleSecretId))
            .build();

        return new AppRoleAuthentication(options, restOperations());
    }

    private String readKubernetesJwt(String tokenFile) {
        try {
            return Files.readString(Paths.get(tokenFile)).trim();
        } catch (IOException e) {
            throw new VaultException("Unable to read Kubernetes service account token from: " + tokenFile, e);
        }
    }

    @Bean
    public VaultTransitOperations vaultTransitOperations(VaultTemplate vaultTemplate) {
        return vaultTemplate.opsForTransit();
    }
}