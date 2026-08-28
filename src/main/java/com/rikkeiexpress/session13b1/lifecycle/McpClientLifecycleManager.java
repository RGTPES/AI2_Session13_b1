package com.rikkeiexpress.session13b1.lifecycle;

import io.modelcontextprotocol.client.McpSyncClient;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Component
public class McpClientLifecycleManager {

    private static final Duration GRACE_PERIOD = Duration.ofSeconds(3);

    private final McpSyncClient postgresMcpClient;
    private final McpSyncClient filesystemMcpClient;

    public McpClientLifecycleManager(
            @Qualifier("postgresMcpClient") McpSyncClient postgresMcpClient,
            @Qualifier("filesystemMcpClient") McpSyncClient filesystemMcpClient
    ) {
        this.postgresMcpClient = postgresMcpClient;
        this.filesystemMcpClient = filesystemMcpClient;
    }

    @PreDestroy
    public void shutdown() {
        // Snapshot only descendants owned by this JVM. Never use taskkill /IM node.exe.
        List<ProcessHandle> ownedProcesses = ProcessHandle.current().descendants().toList();

        closeClient("Postgres", postgresMcpClient);
        closeClient("FileSystem", filesystemMcpClient);
        waitForExit(ownedProcesses, GRACE_PERIOD);

        List<ProcessHandle> survivors = new ArrayList<>(ownedProcesses.stream()
                .filter(ProcessHandle::isAlive)
                .toList());
        survivors.sort(Comparator.comparingLong(ProcessHandle::pid).reversed());

        survivors.forEach(process -> {
            log.warn("Terminating orphaned MCP subprocess pid={} command={}",
                    process.pid(), process.info().command().orElse("unknown"));
            process.destroy();
        });
        waitForExit(survivors, GRACE_PERIOD);
        survivors.stream()
                .filter(ProcessHandle::isAlive)
                .forEach(ProcessHandle::destroyForcibly);
    }

    private void closeClient(String name, McpSyncClient client) {
        try {
            client.closeGracefully();
            log.info("Closed {} MCP client gracefully", name);
        }
        catch (Exception exception) {
            log.warn("Could not close {} MCP client gracefully", name, exception);
        }
    }

    private void waitForExit(List<ProcessHandle> processes, Duration timeout) {
        Instant deadline = Instant.now().plus(timeout);
        for (ProcessHandle process : processes) {
            if (!process.isAlive()) {
                continue;
            }
            Duration remaining = Duration.between(Instant.now(), deadline);
            if (remaining.isNegative() || remaining.isZero()) {
                return;
            }
            try {
                process.onExit().get(remaining.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
            }
            catch (Exception ignored) {
                // The fallback destroy/destroyForcibly phase handles remaining processes.
            }
        }
    }
}
