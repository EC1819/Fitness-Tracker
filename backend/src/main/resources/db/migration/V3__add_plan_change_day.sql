-- A proposal for a day that does not exist yet has no program_day_id, so the weekday is stored here.
ALTER TABLE plan_changes
    ADD COLUMN day_of_week INT CHECK (day_of_week BETWEEN 1 AND 7);

-- Older rows take the weekday from their day. It stays NULL if that day was deleted.
UPDATE plan_changes c
SET day_of_week = d.day_of_week
FROM program_days d
WHERE c.program_day_id = d.id;

-- Counts the updates of a row, so two requests at the same instant cannot both decide one proposal.
ALTER TABLE plan_changes
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
