import { apiFetch } from "./api";
import { describeFetchError } from "./errorMessages";

// Gym wifi can hang without ever failing. Give up after this long, so you get
// a message and a button instead of waiting forever.
const TIMEOUT_MS = 30_000;

// apiFetch with a time limit, for writes. When no answer came back it rejects
// with a readable message and isUnclear: the server may still have done it.
export function sendRequest(path, options) {
    return apiFetch(path, { ...options, signal: AbortSignal.timeout(TIMEOUT_MS) }).catch((err) => {
        const error = new Error(
            err.name === "TimeoutError"
                ? "The server didn't answer. Check your connection and try again."
                : describeFetchError(err)
        );
        error.isUnclear = true;
        throw error;
    });
}

// The options for a request that sends JSON.
export function jsonOptions(method, body) {
    return {
        method,
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
    };
}
