package com.rikkeiexpress.session13b1.config;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.client.transport.ServerParameters;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@Slf4j
@Configuration
@EnableConfigurationProperties(McpConnectionProperties.class)
public class McpClientConfig {

    @Bean("postgresMcpClient")
    public McpSyncClient postgresMcpClient(McpConnectionProperties properties) {
        ServerParameters parameters = windowsNpxParameters(
                "@modelcontextprotocol/server-postgres",
                properties.getPostgresUrl()
        );
        return initializeClient("Postgres", parameters, properties);
    }

    @Bean("filesystemMcpClient")
    public McpSyncClient filesystemMcpClient(McpConnectionProperties properties) {
        String normalizedRoot = normalizeWindowsPath(properties.getFilesystemRoot());
        ServerParameters parameters = windowsNpxParameters(
                "@modelcontextprotocol/server-filesystem",
                normalizedRoot
        );
        return initializeClient("FileSystem", parameters, properties);
    }

    private McpSyncClient initializeClient(
            String serverName,
            ServerParameters parameters,
            McpConnectionProperties properties
    ) {
        StdioClientTransport transport = new StdioClientTransport(
                parameters,
                McpJsonDefaults.getMapper()
        );

        McpSyncClient client = McpClient.sync(transport)
                .initializationTimeout(properties.getInitializationTimeout())
                .requestTimeout(properties.getRequestTimeout())
                .build();

        log.info("Initializing {} MCP server (handshake timeout: {})",
                serverName, properties.getInitializationTimeout());
        try {
            client.initialize();
            log.info("Connected successfully to {} MCP server", serverName);
            return client;
        }
        catch (RuntimeException initializationFailure) {
            // @PreDestroy is unavailable when bean creation itself fails.
            try {
                client.closeGracefully();
            }
            catch (Exception closeFailure) {
                initializationFailure.addSuppressed(closeFailure);
            }
            throw initializationFailure;
        }
    }

    private ServerParameters windowsNpxParameters(String packageName, String argument) {
        return ServerParameters.builder("cmd.exe")
                // ProcessBuilder cannot execute npx.cmd directly. cmd.exe resolves it for us.
                .args(List.of("/c", "npx", "-y", packageName, argument))
                .build();
    }

    static String normalizeWindowsPath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalArgumentException("The filesystem MCP root must not be blank");
        }

        Path normalized = Paths.get(rawPath.replace('\\', '/'))
                .toAbsolutePath()
                .normalize();
        return normalized.toString().replace('\\', '/');
    }
}
