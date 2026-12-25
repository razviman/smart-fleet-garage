package com.example.ai_service.agent;

import io.modelcontextprotocol.common.McpTransportContext;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.net.URI;
import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** The agent's MCP plumbing, tested without a server: the MCP tool is a Mockito mock. */
class McpClientPartsTest {

    @Test
    void loggingToolCallbackRecordsTheCallAndForwardsItWithoutTheLocalContext() {
        ToolCallback mcpTool = mock(ToolCallback.class);
        when(mcpTool.getToolDefinition()).thenReturn(
                ToolDefinition.builder().name("listMyVehicles").description("d").inputSchema("{}").build());
        when(mcpTool.call("{}")).thenReturn("[{\"id\":2}]");
        List<String> log = new ArrayList<>();

        String result = new LoggingToolCallback(mcpTool)
                .call("{}", new ToolContext(Map.of(LoggingToolCallback.CALL_LOG, log)));

        assertThat(result).isEqualTo("[{\"id\":2}]");
        assertThat(log).containsExactly("listMyVehicles({})");
        verify(mcpTool).call("{}");
        verify(mcpTool, never()).call(eq("{}"), any(ToolContext.class));
    }

    @Test
    void requestCustomizerPutsTheUsersTokenOnTheMcpRequest() {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://fleet-service:8081/mcp"));
        McpTransportContext context = McpTransportContext.create(Map.of(McpClientConfig.AUTHORIZATION, "Bearer user-jwt"));

        new McpClientConfig().forwardUserToken().customize(builder, "POST", builder.build().uri(), "{}", context);

        assertThat(builder.build().headers().firstValue("Authorization")).contains("Bearer user-jwt");
    }

    @Test
    void withoutATokenNoHeaderIsAdded() {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://fleet-service:8081/mcp"));

        new McpClientConfig().forwardUserToken().customize(builder, "POST", builder.build().uri(), "{}", McpTransportContext.EMPTY);

        assertThat(builder.build().headers().firstValue("Authorization")).isEmpty();
    }
}
