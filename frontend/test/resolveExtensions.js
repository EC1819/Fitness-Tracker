// TEST SETUP ONLY, loaded by "npm test" before the tests (node --import).
//
// The app's files import each other without the ".js" ending
// (import { plural } from "./planFormat"), which Vite allows. Node's own
// loader needs the full file name, so without this the tests couldn't import
// the app's code. This resolve hook retries a relative import with ".js"
// added. It changes nothing for Vite or the built app.
import { registerHooks } from "node:module";

registerHooks({
    resolve(specifier, context, nextResolve) {
        try {
            return nextResolve(specifier, context);
        } catch (error) {
            const isRelative = specifier.startsWith("./") || specifier.startsWith("../");
            if (error.code === "ERR_MODULE_NOT_FOUND" && isRelative && !specifier.endsWith(".js")) {
                return nextResolve(`${specifier}.js`, context);
            }
            throw error;
        }
    },
});
