-- Where a workout came from: APP (logged in the app) or IMPORT (history loaded by the import job).
-- Every existing row gets 'APP' from the default. No other table or row is changed.
-- client_id is already UNIQUE (V4: workouts_client_id_key), so no new index.
ALTER TABLE workouts
    ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'APP',
    ADD CONSTRAINT workouts_source_valid CHECK (source IN ('APP', 'IMPORT')),
    ADD CONSTRAINT workouts_import_has_client_id CHECK (source = 'APP' OR client_id IS NOT NULL);
