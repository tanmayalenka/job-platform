package com.example.jobplatform.common.secrets;

import org.springframework.stereotype.Service;

/**
 * Convenience wrapper around SecretsProvider for the two API secrets.
 * Secret layout (JSON):
 *   { "endpoint": "https://...", "auth_key": "..." }
 */
@Service
public class ApiCredentialsService {

    private final SecretsProvider provider;

    public ApiCredentialsService(SecretsProvider provider) {
        this.provider = provider;
    }

    public ApiCredentials load(String secretName) {
        return new ApiCredentials(
                provider.getValue(secretName, "endpoint"),
                provider.getValue(secretName, "auth_key"));
    }
}