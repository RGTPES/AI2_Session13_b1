package com.rikkeiexpress.session13b1.runner;

import io.modelcontextprotocol.client.McpSyncClient;
import lombok.extern.slf4j.Slf4j;
import com.rikkeiexpress.session13b1.config.McpConnectionProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class McpConnectionVerifier implements ApplicationRunner {

    private final McpSyncClient postgresMcpClient;
    private final McpSyncClient filesystemMcpClient;
    private final McpConnectionProperties properties;
    private final ConfigurableApplicationContext applicationContext;

    public McpConnectionVerifier(
            @Qualifier("postgresMcpClient") McpSyncClient postgresMcpClient,
            @Qualifier("filesystemMcpClient") McpSyncClient filesystemMcpClient,
            McpConnectionProperties properties,
            ConfigurableApplicationContext applicationContext
    ) {
        this.postgresMcpClient = postgresMcpClient;
        this.filesystemMcpClient = filesystemMcpClient;
        this.properties = properties;
        this.applicationContext = applicationContext;
    }

    @Override
    public void run(ApplicationArguments args) {
        int postgresToolCount = postgresMcpClient.listTools().tools().size();
        int filesystemToolCount = filesystemMcpClient.listTools().tools().size();

        log.info("MCP verification OK - Postgres tools: {}, FileSystem tools: {}",
                postgresToolCount, filesystemToolCount);

        if (properties.isExitAfterVerification()) {
            log.info("Verification-only mode complete; closing Spring context");
            applicationContext.close();
        }
    }
}
