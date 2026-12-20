package com.manny.fitness.mcp;

// Claude sent something a tool can't use. The message is sent back to Claude, so it has to say what to fix.
public class ToolInputException extends RuntimeException {

    public ToolInputException(String message) {
        super(message);
    }
}
