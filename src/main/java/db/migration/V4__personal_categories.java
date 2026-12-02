package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.*;
import java.util.*;

/** Trasforma le categorie condivise in categorie personali, conservando i riferimenti esistenti. */
public class V4__personal_categories extends BaseJavaMigration {
    private record OldCategory(String id, String name, long limit, String color, int order) {}

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        execute(
                connection,
                "ALTER TABLE categories ADD COLUMN user_id UUID REFERENCES app_users(id)");
        execute(connection, "ALTER TABLE categories ADD COLUMN normalized_name VARCHAR(80)");
        execute(connection, "ALTER TABLE categories ADD COLUMN version BIGINT NOT NULL DEFAULT 0");

        List<OldCategory> original = readCategories(connection);
        List<UUID> users = new ArrayList<>();
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT id FROM app_users")) {
            while (rows.next()) users.add(rows.getObject(1, UUID.class));
        }

        for (UUID userId : users) {
            Set<String> used = usedCategories(connection, userId);
            for (OldCategory category : original) {
                if (!used.contains(category.id())) continue;
                String newId = newId();
                insert(connection, userId, newId, category);
                replaceReferences(connection, userId, category.id(), newId);
            }
            if (used.isEmpty()) {
                insert(
                        connection,
                        userId,
                        newId(),
                        new OldCategory("", "Spesa di esempio", 0, "#759186", 0));
            }
        }

        execute(connection, "DELETE FROM categories WHERE user_id IS NULL");
        execute(connection, "ALTER TABLE categories ALTER COLUMN user_id SET NOT NULL");
        execute(connection, "ALTER TABLE categories ALTER COLUMN normalized_name SET NOT NULL");
        execute(
                connection,
                "ALTER TABLE categories ADD CONSTRAINT uq_category_user_name UNIQUE (user_id,"
                    + " normalized_name)");
        execute(connection, "CREATE INDEX idx_category_user ON categories(user_id)");
    }

    private List<OldCategory> readCategories(Connection connection) throws SQLException {
        List<OldCategory> categories = new ArrayList<>();
        try (var statement = connection.createStatement();
                var rows =
                        statement.executeQuery(
                                "SELECT id, name, default_limit_cents, color, display_order FROM"
                                    + " categories ORDER BY display_order")) {
            while (rows.next())
                categories.add(
                        new OldCategory(
                                rows.getString(1),
                                rows.getString(2),
                                rows.getLong(3),
                                rows.getString(4),
                                rows.getInt(5)));
        }
        return categories;
    }

    private Set<String> usedCategories(Connection connection, UUID userId) throws SQLException {
        Set<String> result = new HashSet<>();
        List<String> queries =
                List.of(
                        "SELECT category_id FROM expenses WHERE user_id = ?",
                        "SELECT l.category_id FROM budget_limits l JOIN monthly_budgets b ON b.id ="
                            + " l.budget_id WHERE b.user_id = ?",
                        "SELECT l.category_id FROM budget_default_limits l JOIN budget_defaults b"
                            + " ON b.id = l.default_id WHERE b.user_id = ?",
                        "SELECT c.category_id FROM recurring_expense_changes c JOIN"
                            + " recurring_expenses r ON r.id = c.recurring_expense_id WHERE"
                            + " r.user_id = ?");
        for (String query : queries) {
            try (var statement = connection.prepareStatement(query)) {
                statement.setObject(1, userId);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) result.add(rows.getString(1));
                }
            }
        }
        return result;
    }

    private void insert(Connection connection, UUID userId, String id, OldCategory category)
            throws SQLException {
        try (var statement =
                connection.prepareStatement(
                        "INSERT INTO categories (id, user_id, name, normalized_name,"
                            + " default_limit_cents, color, display_order, version) VALUES (?, ?,"
                            + " ?, ?, ?, ?, ?, 0)")) {
            statement.setString(1, id);
            statement.setObject(2, userId);
            statement.setString(3, category.name());
            statement.setString(4, category.name().trim().toLowerCase(Locale.ROOT));
            statement.setLong(5, category.limit());
            statement.setString(6, category.color());
            statement.setInt(7, category.order());
            statement.executeUpdate();
        }
    }

    private void replaceReferences(Connection connection, UUID userId, String oldId, String newId)
            throws SQLException {
        List<String> queries =
                List.of(
                        "UPDATE expenses SET category_id = ? WHERE category_id = ? AND user_id = ?",
                        "UPDATE budget_limits SET category_id = ? WHERE category_id = ? AND"
                            + " budget_id IN (SELECT id FROM monthly_budgets WHERE user_id = ?)",
                        "UPDATE budget_default_limits SET category_id = ? WHERE category_id = ? AND"
                            + " default_id IN (SELECT id FROM budget_defaults WHERE user_id = ?)",
                        "UPDATE recurring_expense_changes SET category_id = ? WHERE category_id = ?"
                            + " AND recurring_expense_id IN (SELECT id FROM recurring_expenses"
                            + " WHERE user_id = ?)");
        for (String query : queries) {
            try (var statement = connection.prepareStatement(query)) {
                statement.setString(1, newId);
                statement.setString(2, oldId);
                statement.setObject(3, userId);
                statement.executeUpdate();
            }
        }
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 28);
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
