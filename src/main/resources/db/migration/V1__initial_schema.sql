CREATE TABLE app_users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    display_name VARCHAR(80) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE categories (
    id VARCHAR(30) PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    default_limit_cents BIGINT NOT NULL CHECK (default_limit_cents >= 0),
    color VARCHAR(7) NOT NULL,
    display_order INTEGER NOT NULL
);

INSERT INTO categories (id, name, default_limit_cents, color, display_order) VALUES
('affitto', 'Affitto & casa', 70000, '#759186', 1),
('utenze', 'Luce & gas', 18000, '#c4ae6d', 2),
('cibo', 'Cibo & spesa', 35000, '#a3b483', 3),
('trasporti', 'Trasporti', 12000, '#8fabb4', 4),
('salute', 'Salute & benessere', 10000, '#c39d9c', 5),
('extra', 'Shopping & extra', 18000, '#a998b5', 6),
('abbonamenti', 'Abbonamenti', 6000, '#85a8a0', 7),
('istruzione', 'Studio & formazione', 10000, '#b7a379', 8),
('altro', 'Altre spese', 10000, '#9da591', 9);

CREATE TABLE monthly_budgets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    budget_month VARCHAR(7) NOT NULL,
    amount_cents BIGINT NOT NULL CHECK (amount_cents BETWEEN 0 AND 100000000000),
    version BIGINT NOT NULL,
    CONSTRAINT uq_budget_user_month UNIQUE (user_id, budget_month)
);

CREATE TABLE budget_limits (
    budget_id UUID NOT NULL REFERENCES monthly_budgets(id) ON DELETE CASCADE,
    category_id VARCHAR(30) NOT NULL REFERENCES categories(id),
    limit_cents BIGINT NOT NULL CHECK (limit_cents BETWEEN 0 AND 100000000000),
    PRIMARY KEY (budget_id, category_id)
);

CREATE TABLE expenses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    category_id VARCHAR(30) NOT NULL REFERENCES categories(id),
    amount_cents BIGINT NOT NULL CHECK (amount_cents BETWEEN 1 AND 100000000000),
    expense_date DATE NOT NULL,
    note VARCHAR(100) NOT NULL,
    version BIGINT NOT NULL
);
CREATE INDEX idx_expense_user_date ON expenses(user_id, expense_date);

CREATE TABLE saving_movements (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_users(id),
    amount_cents BIGINT NOT NULL CHECK (amount_cents BETWEEN -100000000000 AND 100000000000 AND amount_cents <> 0),
    movement_date DATE NOT NULL,
    note VARCHAR(100) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_saving_user_date ON saving_movements(user_id, movement_date);
