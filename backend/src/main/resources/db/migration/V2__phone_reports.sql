-- Phone reports: a dispatcher files an emergency for a caller who has no NAJDA account.

ALTER TABLE public.incidents
    ALTER COLUMN citizen_id DROP NOT NULL,
    ADD COLUMN reported_by_id bigint,   -- the dispatcher who took the call
    ADD COLUMN caller_name    text,     -- encrypted by the application (AES-256-GCM)
    ADD COLUMN caller_phone   text;     -- encrypted by the application (AES-256-GCM)

ALTER TABLE public.incidents
    ADD CONSTRAINT fk_incidents_reported_by
        FOREIGN KEY (reported_by_id) REFERENCES public.users(id),
    DROP CONSTRAINT ck_incidents_source,
    ADD CONSTRAINT ck_incidents_source
        CHECK (source IN ('CITIZEN_APP', 'SENSOR_DEVICE', 'PHONE_CALL')),
    DROP CONSTRAINT ck_incidents_location_source,
    ADD CONSTRAINT ck_incidents_location_source
        CHECK (location_source IN ('GPS', 'MANUAL_PIN', 'FIXED_INSTALLATION', 'DISPATCHER_PIN')),
    -- A phone report has a dispatcher and no citizen; every other report has a citizen and no caller details.
    ADD CONSTRAINT ck_incidents_phone_call CHECK (
        (source = 'PHONE_CALL' AND citizen_id IS NULL AND reported_by_id IS NOT NULL)
        OR
        (source <> 'PHONE_CALL' AND citizen_id IS NOT NULL AND reported_by_id IS NULL
            AND caller_name IS NULL AND caller_phone IS NULL)
    );

-- A double click or a retry can never create the same phone report twice.
CREATE UNIQUE INDEX uq_incidents_reporter_client_request
    ON public.incidents (reported_by_id, client_request_id)
    WHERE reported_by_id IS NOT NULL AND client_request_id IS NOT NULL;
