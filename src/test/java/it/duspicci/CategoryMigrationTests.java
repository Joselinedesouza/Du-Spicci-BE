package it.duspicci;

import static org.junit.jupiter.api.Assertions.*;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.sql.*;
import java.util.UUID;

class CategoryMigrationTests {
    @Test
    void migrationKeepsExistingDataAndGivesAnUnusedAccountOneExample() throws Exception {
        String url =
                "jdbc:h2:mem:category-migration-"
                        + UUID.randomUUID()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        // La stessa connessione resta viva durante migrazione e verifica dei vincoli H2.
        var dataSource = new SingleConnectionDataSource(url, "sa", "", true);
        Flyway.configure().dataSource(dataSource).target("3").load().migrate();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID empty = UUID.randomUUID();
        UUID budget = UUID.randomUUID();
        UUID usual = UUID.randomUUID();
        UUID rule = UUID.randomUUID();
        try (var connection = dataSource.getConnection()) {
            for (UUID user : new UUID[] {alice, bob, empty}) {
                execute(
                        connection,
                        "INSERT INTO app_users"
                                + " (id,email,display_name,password_hash,role,created_at) VALUES"
                                + " (?,?,'Prova','hash','USER',CURRENT_TIMESTAMP)",
                        user,
                        user + "@example.test");
            }
            for (UUID user : new UUID[] {alice, bob}) {
                execute(
                        connection,
                        "INSERT INTO expenses"
                            + " (id,user_id,category_id,amount_cents,expense_date,note,version,recurring_edited)"
                            + " VALUES (?,?,'cibo',1234,DATE '2026-11-01','Spesa"
                            + " precedente',0,FALSE)",
                        UUID.randomUUID(),
                        user);
            }
            execute(
                    connection,
                    "INSERT INTO monthly_budgets (id,user_id,budget_month,amount_cents,version)"
                            + " VALUES (?,?,'2026-11',100000,0)",
                    budget,
                    alice);
            execute(
                    connection,
                    "INSERT INTO budget_limits (budget_id,category_id,limit_cents) VALUES"
                            + " (?,'cibo',5000)",
                    budget);
            execute(
                    connection,
                    "INSERT INTO budget_defaults (id,user_id,start_month,amount_cents,version)"
                            + " VALUES (?,?,'2026-11',100000,0)",
                    usual,
                    alice);
            execute(
                    connection,
                    "INSERT INTO budget_default_limits (default_id,category_id,limit_cents) VALUES"
                            + " (?,'affitto',70000)",
                    usual);
            execute(
                    connection,
                    "INSERT INTO recurring_expenses (id,user_id,updated_at,version) VALUES"
                            + " (?,?,CURRENT_TIMESTAMP,0)",
                    rule,
                    alice);
            execute(
                    connection,
                    "INSERT INTO recurring_expense_changes"
                        + " (id,recurring_expense_id,start_month,category_id,amount_cents,note,day_of_month,active)"
                        + " VALUES (?,?,'2026-11','affitto',70000,'Affitto precedente',1,TRUE)",
                    UUID.randomUUID(),
                    rule);
        }

        assertEquals(
                1,
                Flyway.configure()
                        .dataSource(dataSource)
                        .target("4")
                        .load()
                        .migrate()
                        .migrationsExecuted);
        try (var connection = dataSource.getConnection()) {
            assertEquals(
                    2,
                    number(connection, "SELECT COUNT(*) FROM categories WHERE user_id = ?", alice));
            assertEquals(
                    1,
                    number(connection, "SELECT COUNT(*) FROM categories WHERE user_id = ?", bob));
            assertEquals(
                    1,
                    number(
                            connection,
                            "SELECT COUNT(*) FROM categories WHERE user_id = ? AND name = 'Spesa di"
                                    + " esempio'",
                            empty));
            assertEquals(
                    0, number(connection, "SELECT COUNT(*) FROM categories WHERE user_id IS NULL"));
            assertEquals(
                    0,
                    number(
                            connection,
                            "SELECT COUNT(*) FROM categories WHERE id IN ('cibo','affitto')"));
            assertEquals(
                    2,
                    number(
                            connection,
                            "SELECT COUNT(*) FROM expenses e JOIN categories c ON c.id ="
                                + " e.category_id WHERE c.user_id = e.user_id AND e.amount_cents ="
                                + " 1234 AND e.expense_date = DATE '2026-11-01'"));
            assertEquals(
                    1,
                    number(
                            connection,
                            "SELECT COUNT(*) FROM budget_limits l JOIN categories c ON c.id ="
                                    + " l.category_id WHERE c.user_id = ? AND l.limit_cents = 5000",
                            alice));
            assertEquals(
                    1,
                    number(
                            connection,
                            "SELECT COUNT(*) FROM budget_default_limits l JOIN categories c ON c.id"
                                + " = l.category_id WHERE c.user_id = ? AND l.limit_cents = 70000",
                            alice));
            assertEquals(
                    1,
                    number(
                            connection,
                            "SELECT COUNT(*) FROM recurring_expense_changes r JOIN categories c ON"
                                + " c.id = r.category_id WHERE c.user_id = ? AND r.amount_cents ="
                                + " 70000",
                            alice));
        }
    }

    private void execute(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            statement.executeUpdate();
        }
    }

    private long number(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            try (var result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}
