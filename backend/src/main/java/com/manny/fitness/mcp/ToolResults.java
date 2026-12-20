package com.manny.fitness.mcp;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.function.Supplier;

// Turns what a tool returns or throws into the answer Claude gets. It does for tools what GlobalExceptionHandler does
// for the controllers, which tools never go through.
@Component
public class ToolResults {

    private static final Logger log = LoggerFactory.getLogger(ToolResults.class);

    private final JsonMapper jsonMapper;

    public ToolResults(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    // Supplier: the tool passes its work in as a lambda, so every tool shares this one try/catch.
    public CallToolResult answer(Supplier<Object> work) {
        try {
            return result(jsonMapper.writeValueAsString(work.get()), false);
        } catch (ToolInputException ex) {
            return result(ex.getMessage(), true);
        } catch (RuntimeException ex) {
            // The details could hold SQL or class names, so they stay in the log.
            log.error("An MCP tool failed", ex);
            return result("Something went wrong on the server, so this didn't finish. The details are in its log.", true);
        }
    }

    private static CallToolResult result(String text, boolean isError) {
        return CallToolResult.builder().addTextContent(text).isError(isError).build();
    }
}
