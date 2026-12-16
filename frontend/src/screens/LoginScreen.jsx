import { useState } from "react";
import { apiFetch, setToken } from "../api";
import { formatFieldErrors, describeFetchError } from "../errorMessages";
import { requiredError } from "../formValidation";
import ErrorMessage from "../components/ErrorMessage.jsx";

const LABELS = {
    username: "Username",
    password: "Password",
};

const WRONG_LOGIN_MESSAGE = "Wrong username or password.";

function validate({ username, password }) {
    const errors = {};

    const usernameError = requiredError(username);
    if (usernameError) errors.username = usernameError;

    const passwordError = requiredError(password);
    if (passwordError) errors.password = passwordError;

    return errors;
}

export default function LoginScreen({ onLogin }) {
    const [username, setUsername] = useState("");
    const [password, setPassword] = useState("");
    const [formErrors, setFormErrors] = useState([]);

    function handleSubmit(event) {
        event.preventDefault();

        const clientErrors = validate({ username, password });
        if (Object.keys(clientErrors).length > 0) {
            setFormErrors(formatFieldErrors(clientErrors, LABELS));
            return;
        }

        setFormErrors([]);

        apiFetch(`/api/auth/login`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ username, password }),
        })
            .then((res) => {
                if (!res.ok) {
                    setFormErrors([WRONG_LOGIN_MESSAGE]);
                    return;
                }
                return res.json().then((data) => {
                    setToken(data.token);
                    onLogin();
                });
            })
            .catch((err) => setFormErrors([describeFetchError(err)]));
    }

    return (
        <section>
            <div className="card">
                <h2>Log in</h2>
                <form onSubmit={handleSubmit} noValidate>
                    <label>
                        Username *
                        <input
                            type="text"
                            value={username}
                            onChange={(e) => {
                                setUsername(e.target.value);
                                setFormErrors([]);
                            }}
                        />
                    </label>
                    <label>
                        Password *
                        <input
                            type="password"
                            value={password}
                            onChange={(e) => {
                                setPassword(e.target.value);
                                setFormErrors([]);
                            }}
                        />
                    </label>
                    <p className="form-note">* Required</p>
                    <button type="submit" className="btn-primary">
                        Log in
                    </button>
                </form>
                <ErrorMessage messages={formErrors} />
            </div>
        </section>
    );
}
