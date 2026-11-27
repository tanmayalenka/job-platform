package com.example.jobplatform.common.secrets;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;

import java.time.Duration;
import java.util.Map;

@Service
public class SecretsProvider {

    private final SecretsManagerClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    private final Cache<String, Map<String, String>> cache =
            Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofMinutes(10))
                    .maximumSize(50)
                    .recordStats()
                    .build();

    public SecretsProvider(SecretsManagerClient client) {
        this.client = client;
    }

    public Map<String, String> get(String secretId) {
        return cache.get(secretId, this::fetch);
    }

    public String getValue(String secretId, String key) {
        String value = get(secretId).get(key);
        if (value == null) {
            throw new IllegalStateException("Key '" + key + "' not found in secret " + secretId);
        }
        return value;
    }

    /** Explicit invalidation — call this from a rotation listener if you add one. */
    public void invalidate(String secretId) {
        cache.invalidate(secretId);
    }

    private Map<String, String> fetch(String secretId) {
        GetSecretValueResponse resp = client.getSecretValue(
                GetSecretValueRequest.builder().secretId(secretId).build());
        try {
            return mapper.readValue(resp.secretString(),
                    new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Cannot parse secret " + secretId, e);
        }
    }
}