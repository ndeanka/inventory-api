-- Creates a pharmacy with its first owner. Run once per pharmacy, as the database superuser (organizations, users and memberships have no row-level security):
--
--   docker exec -i jsc-postgres psql -U postgres -d inventory \
--     -v org_name='Pharmacy name' \
--     -v owner_sub='auth0|the-owner-user-id' \
--     -v owner_email='owner@pharmacy.example' \
--     < scripts/create-first-owner.sql
--
-- owner_sub is the Auth0 user id (the token's "sub"); owner_email must match the verified email on that account.

\set ON_ERROR_STOP on

BEGIN;

WITH new_org AS (
    INSERT INTO organizations (id, name, status, created_at, updated_at)
    VALUES (gen_random_uuid(), :'org_name', 'ACTIVE', now(), now())
    RETURNING id
),
new_user AS (
    INSERT INTO users (id, idp_subject, email, created_at, updated_at)
    VALUES (gen_random_uuid(), :'owner_sub', lower(:'owner_email'), now(), now())
    RETURNING id
)
INSERT INTO memberships (organization_id, user_id, role, status, created_at, updated_at)
SELECT new_org.id, new_user.id, 'OWNER', 'ACTIVE', now(), now()
FROM new_org, new_user;

COMMIT;
