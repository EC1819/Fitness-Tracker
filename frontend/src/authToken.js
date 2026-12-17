import { getToken } from "./api";

// The login token is a JWT: three parts joined by dots, where the middle one
// is JSON in base64. Its "sub" (subject) is the username. This only reads the
// token to show an initial; the backend is what checks that it's genuine.
export function getUsername() {
    try {
        const payload = getToken().split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
        const bytes = Uint8Array.from(atob(payload), (char) => char.charCodeAt(0));
        return JSON.parse(new TextDecoder().decode(bytes)).sub ?? "";
    } catch {
        return ""; // no token, or not a readable one
    }
}

// "manny" -> "M", "emmanuel.c" -> "EC"
export function initialsOf(name) {
    return name
        .split(/[\s._-]+/)
        .filter(Boolean)
        .slice(0, 2)
        .map((part) => part[0].toUpperCase())
        .join("");
}
