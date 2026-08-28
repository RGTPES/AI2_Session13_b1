package com.rikkeiexpress.session13b1.config;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@NoArgsConstructor
@ConfigurationProperties(prefix = "rikkei.mcp")
public class McpConnectionProperties {

    private String postgresUrl;
    private String filesystemRoot;
    private Duration initializationTimeout = Duration.ofSeconds(30);
    private Duration requestTimeout = Duration.ofSeconds(20);
    private boolean exitAfterVerification;
}
