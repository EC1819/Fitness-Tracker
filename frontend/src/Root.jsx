import { Suspense, lazy } from "react";
import App from "./App.jsx";

// The component gallery, at ?kitchen=1. lazy() puts it in its own file, which
// the browser only downloads when it's shown.
const Kitchen = lazy(() => import("./dev/Kitchen.jsx"));
const showKitchen = new URLSearchParams(window.location.search).get("kitchen") === "1";

export default function Root() {
    if (!showKitchen) return <App />;

    return (
        <Suspense fallback={null}>
            <Kitchen />
        </Suspense>
    );
}
