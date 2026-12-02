ALTER TABLE app_users ADD COLUMN nickname VARCHAR(40);
UPDATE app_users SET nickname = CONCAT('spicci_', REPLACE(CAST(id AS VARCHAR(36)), '-', ''));
ALTER TABLE app_users ALTER COLUMN nickname SET NOT NULL;
ALTER TABLE app_users ADD CONSTRAINT uq_user_nickname UNIQUE (nickname);

CREATE TABLE user_connections (
    id UUID PRIMARY KEY,
    first_user_id UUID NOT NULL REFERENCES app_users(id),
    second_user_id UUID NOT NULL REFERENCES app_users(id),
    invited_by UUID NOT NULL REFERENCES app_users(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    UNIQUE(first_user_id, second_user_id),
    CHECK(first_user_id <> second_user_id),
    CHECK(invited_by = first_user_id OR invited_by = second_user_id)
);
CREATE INDEX idx_connection_first ON user_connections(first_user_id);
CREATE INDEX idx_connection_second ON user_connections(second_user_id);

CREATE TABLE shared_entries (
    id UUID PRIMARY KEY,
    connection_id UUID NOT NULL REFERENCES user_connections(id),
    created_by UUID NOT NULL REFERENCES app_users(id),
    payer_id UUID NOT NULL REFERENCES app_users(id),
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('EXPENSE', 'SETTLEMENT')),
    amount_cents BIGINT NOT NULL CHECK(amount_cents BETWEEN 1 AND 100000000000),
    first_share_cents BIGINT NOT NULL CHECK(first_share_cents >= 0 AND first_share_cents <= amount_cents),
    entry_date DATE NOT NULL,
    note VARCHAR(100) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL
);
CREATE INDEX idx_shared_connection_date ON shared_entries(connection_id, entry_date);
CREATE INDEX idx_shared_payer_date ON shared_entries(payer_id, entry_date);
