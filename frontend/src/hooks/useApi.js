import { useCallback, useEffect, useState } from "react";
import { apiFetch } from "../api";
import { describeFetchError } from "../errorMessages";

// Loads a GET endpoint and reports how it's going:
//   status: "loading" | "ready" | "error", plus data, errorMsg and reload().
// notFoundIsEmpty: a 404 means "there is none", so data is null and it isn't
// an error.
export function useApi(path, { notFoundIsEmpty = false } = {}) {
    const [attempt, setAttempt] = useState(0);
    const [result, setResult] = useState(null);

    // Names one request. A result with another key belongs to an older path or
    // attempt, so it counts as still loading.
    const requestKey = `${attempt} ${path}`;

    useEffect(() => {
        let isCurrent = true;

        apiFetch(path)
            .then((res) => {
                if (notFoundIsEmpty && res.status === 404) return null;
                if (!res.ok) throw new Error(`Server error: ${res.status}`);
                return res.json();
            })
            .then((data) => {
                if (isCurrent) setResult({ requestKey, status: "ready", data });
            })
            .catch((err) => {
                if (!isCurrent) return;
                setResult({ requestKey, status: "error", errorMsg: describeFetchError(err) });
            });

        // Runs when the path changes or the screen closes: a late answer to
        // this request is then ignored.
        return () => {
            isCurrent = false;
        };
    }, [path, notFoundIsEmpty, requestKey]);

    const reload = useCallback(() => setAttempt((prev) => prev + 1), []);

    const current = result?.requestKey === requestKey ? result : null;
    return {
        status: current?.status ?? "loading",
        data: current?.data ?? null,
        errorMsg: current?.errorMsg ?? "",
        reload,
    };
}
