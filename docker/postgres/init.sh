#!/bin/bash
set -e

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" <<-EOSQL
    CREATE DATABASE userdb;
    CREATE DATABASE orderdb;
    GRANT ALL PRIVILEGES ON DATABASE userdb TO $POSTGRES_USER;
    GRANT ALL PRIVILEGES ON DATABASE orderdb TO $POSTGRES_USER;
    -- Debezium CDC: role needs REPLICATION to create logical slots
    ALTER ROLE $POSTGRES_USER WITH REPLICATION;
EOSQL

for db in userdb orderdb; do
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$db" <<-EOSQL
        -- Ensure Debezium pgoutput publication can be created later
        CREATE EXTENSION IF NOT EXISTS pgcrypto;
EOSQL
done
