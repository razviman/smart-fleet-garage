package com.example.proiect_tpd.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * fleet-service is also an MCP server. MCP (Model Context Protocol) is a standard way to offer tools to any AI agent:
 * the agent asks "tools/list" and gets names, descriptions and JSON schemas, then sends "tools/call" with arguments.
 * Transport: Streamable HTTP, JSON-RPC messages sent with POST to /mcp.
 */
@Configuration
public class McpServerConfig {

    public static final String AUTHORIZATION = "authorization";

    /** The @Tool methods of FleetMcpTools become MCP tools (the starter converts every ToolCallbackProvider bean). */
    @Bean
    public ToolCallbackProvider fleetToolCallbacks(FleetMcpTools fleetMcpTools) {
        return MethodToolCallbackProvider.builder().toolObjects(fleetMcpTools).build();
    }

    /**
     * Same transport the starter would build, plus a context extractor: it copies the caller's Authorization header
     * into the MCP transport context, where the tools can read it to know which user is calling.
     * (By default the transport context is empty.)
     */
    @Bean
    public WebMvcStreamableServerTransportProvider webMvcStreamableServerTransportProvider(
            JsonMapper jsonMapper, McpServerStreamableHttpProperties properties) {
        return WebMvcStreamableServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
                .mcpEndpoint(properties.getMcpEndpoint())
                .keepAliveInterval(properties.getKeepAliveInterval())
                .disallowDelete(properties.isDisallowDelete())
                .contextExtractor(request -> {
                    String authorization = request.headers().firstHeader(HttpHeaders.AUTHORIZATION);
                    return authorization == null
                            ? McpTransportContext.EMPTY
                            : McpTransportContext.create(Map.of(AUTHORIZATION, authorization));
                })
                .build();
    }
}
