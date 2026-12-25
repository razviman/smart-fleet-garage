package com.example.ai_service.agent;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;

/**
 * Wraps an MCP tool: writes "toolName({arguments})" into the call log from the ToolContext, so the UI can show
 * which tools the agent used, then forwards the call to the MCP server.
 * The ToolContext itself is not forwarded: it is local data of this request.
 */
public class LoggingToolCallback implements ToolCallback {

    public static final String CALL_LOG = "toolCalls";

    private final ToolCallback delegate;

    public LoggingToolCallback(ToolCallback delegate) {
        this.delegate = delegate;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        return delegate.call(toolInput);
    }

    @Override
    @SuppressWarnings("unchecked")
    public String call(String toolInput, ToolContext toolContext) {
        if (toolContext != null && toolContext.getContext().get(CALL_LOG) instanceof List<?> log) {
            ((List<String>) log).add(getToolDefinition().name() + "(" + toolInput + ")");
        }
        return delegate.call(toolInput);
    }
}
