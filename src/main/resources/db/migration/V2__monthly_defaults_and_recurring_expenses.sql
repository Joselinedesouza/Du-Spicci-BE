CREATE TABLE budget_defaults (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    start_month VARCHAR(7) NOT NULL,
    amount_cents BIGINT NOT NULL CHECK (amount_cents BETWEEN 0 AND 100000000000),
    version BIGINT NOT NULL,
    UNIQUE (user_id, start_month)
);

CREATE TABLE budget_default_limits (
    default_id UUID NOT NULL REFERENCES budget_defaults(id) ON DELETE CASCADE,
    category_id VARCHAR(30) NOT NULL REFERENCES categories(id),
    limit_cents BIGINT NOT NULL CHECK (limit_cents BETWEEN 0 AND 100000000000),
    PRIMARY KEY (default_id, category_id)
);

CREATE TABLE recurring_expenses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL
);
CREATE INDEX idx_recurring_user ON recurring_expenses(user_id);

-- Ogni modifica decorre da un mese: le regole precedenti conservano lo storico.
CREATE TABLE recurring_expense_changes (
    id UUID PRIMARY KEY,
    recurring_expense_id UUID NOT NULL REFERENCES recurring_expenses(id),
    start_month VARCHAR(7) NOT NULL,
    category_id VARCHAR(30) NOT NULL REFERENCES categories(id),
    amount_cents BIGINT NOT NULL CHECK (amount_cents BETWEEN 1 AND 100000000000),
    note VARCHAR(100) NOT NULL,
    day_of_month INTEGER NOT NULL CHECK (day_of_month BETWEEN 1 AND 31),
    active BOOLEAN NOT NULL,
    UNIQUE (recurring_expense_id, start_month)
);

-- Eliminare una sola mensilità non deve farla ricomparire al prossimo accesso.
CREATE TABLE recurring_expense_skips (
    id UUID PRIMARY KEY,
    recurring_expense_id UUID NOT NULL REFERENCES recurring_expenses(id),
    expense_month VARCHAR(7) NOT NULL,
    UNIQUE (recurring_expense_id, expense_month)
);

ALTER TABLE expenses ADD COLUMN recurring_expense_id UUID REFERENCES recurring_expenses(id);
ALTER TABLE expenses ADD COLUMN recurring_month VARCHAR(7);
ALTER TABLE expenses ADD COLUMN recurring_edited BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE expenses ADD CONSTRAINT uq_recurring_expense_month UNIQUE (recurring_expense_id, recurring_month);
