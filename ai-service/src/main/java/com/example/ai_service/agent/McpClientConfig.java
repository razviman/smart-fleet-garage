package com.example.ai_service.agent;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import io.modelcontextprotocol.common.McpTransportContext;
import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

/**
 * ai-service is an MCP client of fleet-service (connection "fleet" in application.properties).
 * The starter connects, asks the server for its tools (tools/list) and exposes them as ToolCallbacks.
 *
 * The user's JWT must travel with every MCP request, so fleet-service knows whose data the agent touches:
 * 1. transportContextProvider runs on the thread that calls the tool (the user's HTTP request thread)
 *    and copies the Authorization header of that request into the MCP transport context;
 * 2. the request customizer runs just before each HTTP request to /mcp and puts the header back on it.
 */
@Configuration
public class McpClientConfig {

    static final String AUTHORIZATION = "authorization";

    @Bean
    public McpClientCustomizer<McpClient.SyncSpec> userTokenContextProvider() {
        return (connectionName, spec) -> spec.transportContextProvider(() -> {
            String authorization = currentAuthorizationHeader();
            return authorization == null
                    ? McpTransportContext.EMPTY
                    : McpTransportContext.create(Map.of(AUTHORIZATION, authorization));
        });
    }

    @Bean
    public McpSyncHttpClientRequestCustomizer forwardUserToken() {
        return (builder, method, uri, body, context) -> {
            Object authorization = context.get(AUTHORIZATION);
            if (authorization != null) {
                builder.header(HttpHeaders.AUTHORIZATION, authorization.toString());
            }
        };
    }

    private static String currentAuthorizationHeader() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        }
        return null;
    }
}
