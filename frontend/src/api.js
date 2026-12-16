export const API_URL = import.meta.env.VITE_API_URL ?? "http://localhost:8080"

const TOKEN_KEY = "ft_token";

export function getToken() {
    try {
        return localStorage.getItem(TOKEN_KEY);
    } catch {
        return null;
    }
}

export function setToken(token) {
    try {
        localStorage.setItem(TOKEN_KEY, token);
    } catch {
        // storage unavailable (e.g. private browsing) - nothing we can do
    }
}

export function clearToken() {
    try {
        localStorage.removeItem(TOKEN_KEY);
    } catch {
        // storage unavailable - nothing we can do
    }
}

let unauthorizedHandler = null;

export function setUnauthorizedHandler(handler) {
    unauthorizedHandler = handler;
}

export function apiFetch(path, options = {}) {
    const token = getToken();
    const headers = { ...options.headers };
    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }

    return fetch(`${API_URL}${path}`, { ...options, headers }).then((res) => {
        if (res.status === 401 && path !== "/api/auth/login") {
            clearToken();
            if (unauthorizedHandler) unauthorizedHandler();
        }
        return res;
    });
}