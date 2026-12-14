-- Forward declaration of some functions/procedures.
-- The function itself will be overwritten by an included script or by a user script.
-- These declarations only ensure that everything compiles. Existing functions are left untouched,
-- otherwise a change of this file alone would reset them to the stubs.

DO $$ BEGIN
    IF to_regprocedure('description_change(record, record, record)') IS NULL THEN
        CREATE FUNCTION description_change(vdr RECORD, xml RECORD, toinsert RECORD) RETURNS text AS $f$
        BEGIN
            return null;
        END;
        $f$ LANGUAGE plpgsql;
    END IF;

    IF to_regprocedure('create_searchtimer_filename(record, record, record)') IS NULL THEN
        CREATE FUNCTION create_searchtimer_filename(merge RECORD, vdr RECORD, xml RECORD) RETURNS text AS $f$
        BEGIN
            return null;
        END;
        $f$ LANGUAGE plpgsql;
    END IF;
END $$;
