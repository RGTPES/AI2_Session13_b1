package com.rikkeiexpress.session13b1.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class McpClientConfigTest {

    @Test
    void normalizesWindowsBackslashesAndParentSegments() {
        String result = McpClientConfig.normalizeWindowsPath("C:\\data\\temp\\..\\logistics\\");

        assertThat(result).isEqualTo("C:/data/logistics");
    }
}
