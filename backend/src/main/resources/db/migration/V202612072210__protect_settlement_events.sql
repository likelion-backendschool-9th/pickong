CREATE FUNCTION reject_settlement_event_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Settlement events are append only' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER settlement_events_append_only BEFORE UPDATE OR DELETE ON settlement_events
    FOR EACH ROW EXECUTE FUNCTION reject_settlement_event_mutation();
