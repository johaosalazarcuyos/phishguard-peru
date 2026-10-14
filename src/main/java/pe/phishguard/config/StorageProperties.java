package pe.phishguard.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("phishguard")
public record StorageProperties(String storageDir, long maxImageBytes) {
}
