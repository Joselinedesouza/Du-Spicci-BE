package it.duspicci;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import it.duspicci.repository.UserRepository;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.*;

import java.util.*;
import java.util.concurrent.*;

@SpringBootTest
class ApiIntegrationTests {
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    MockMvc mvc;
    static final String PASSWORD = "Prova-sicura-2026!";
    static final String MONTH = "2026-11";

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    class Client {
        MockHttpSession session;
        String csrf;
        String email;
        String categoryId;

        Client() throws Exception {
            token();
        }

        void token() throws Exception {
            var result =
                    mvc.perform(
                                    get("/api/auth/csrf")
                                            .session(
                                                    session == null
                                                            ? new MockHttpSession()
                                                            : session))
                            .andReturn();
            assertEquals(200, result.getResponse().getStatus());
            session = (MockHttpSession) result.getRequest().getSession();
            csrf = body(result).get("token").asText();
        }

        MvcResult send(MockHttpServletRequestBuilder request, Object payload, int status)
                throws Exception {
            request.session(session)
                    .header("X-CSRF-TOKEN", csrf)
                    .with(
                            r -> {
                                r.setRequestedSessionId(session.getId());
                                r.setRequestedSessionIdValid(true);
                                return r;
                            });
            if (payload != null)
                request.contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(payload));
            var result = mvc.perform(request).andReturn();
            assertEquals(
                    status,
                    result.getResponse().getStatus(),
                    result.getResponse().getContentAsString());
            return result;
        }

        void register() throws Exception {
            email = "test-" + UUID.randomUUID() + "@example.test";
            var response =
                    body(
                            send(
                                    post("/api/auth/register"),
                                    Map.of(
                                            "email",
                                            email,
                                            "password",
                                            PASSWORD,
                                            "displayName",
                                            "Utente prova"),
                                    201));
            assertFalse(response.has("password"));
            assertFalse(response.has("passwordHash"));
            assertEquals("USER", response.get("role").asText());
        }

        void login() throws Exception {
            send(post("/api/auth/login"), Map.of("email", email, "password", PASSWORD), 200);
            token();
            var ownCategories = body(send(get("/api/categories"), null, 200));
            categoryId = ownCategories.get(0).get("id").asText();
        }

        Map<String, Object> expense(long cents) {
            return Map.of(
                    "categoryId",
                    categoryId,
                    "amountCents",
                    cents,
                    "date",
                    "2026-11-18",
                    "note",
                    "Spesa test");
        }

        Map<String, Object> recurringRule(String month, long cents, int day) {
            return Map.of(
                    "effectiveMonth",
                    month,
                    "categoryId",
                    categoryId,
                    "amountCents",
                    cents,
                    "note",
                    "Affitto",
                    "dayOfMonth",
                    day,
                    "active",
                    true);
        }

        Client authenticated() throws Exception {
            register();
            login();
            return this;
        }
    }

    JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    Map<String, Object> budget(long cents) {
        return Map.of("amountCents", cents, "limits", Map.of());
    }

    Map<String, Object> saving(String type, long cents) {
        return Map.of(
                "type", type, "amountCents", cents, "date", "2026-11-18", "note", "Risparmio test");
    }

    @Test
    void registrationValidationAndPasswordHash() throws Exception {
        assertEquals(401, mvc.perform(get("/api/auth/me")).andReturn().getResponse().getStatus());
        assertEquals(
                401, mvc.perform(get("/api/categories")).andReturn().getResponse().getStatus());
        assertEquals(
                403,
                mvc.perform(
                                post("/api/auth/register")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        var client = new Client();
        client.register();
        var user = users.findByEmail(client.email).orElseThrow();
        assertNotEquals(PASSWORD, user.getPasswordHash());
        assertTrue(encoder.matches(PASSWORD, user.getPasswordHash()));
        client.send(
                post("/api/auth/register"),
                Map.of(
                        "email",
                        client.email.toUpperCase(Locale.ROOT),
                        "password",
                        PASSWORD,
                        "displayName",
                        "Altro"),
                409);
        client.send(
                post("/api/auth/register"),
                Map.of("email", "non-email", "password", "breve", "displayName", ""),
                400);
        client.send(
                post("/api/auth/register"),
                Map.of(
                        "email",
                        "test@example.test",
                        "password",
                        PASSWORD,
                        "displayName",
                        "Test",
                        "role",
                        "ADMIN"),
                400);
        client.send(
                post("/api/auth/login"),
                Map.of("email", client.email, "password", "password-errata"),
                401);
        client.login();
        assertEquals(
                client.email,
                body(client.send(get("/api/auth/me"), null, 200)).get("email").asText());
    }

    @Test
    void loginRotatesSessionAndCsrfAndLogoutInvalidatesIt() throws Exception {
        var client = new Client();
        client.register();
        var oldSessionId = client.session.getId();
        var oldToken = client.csrf;
        client.send(
                post("/api/auth/login"), Map.of("email", client.email, "password", PASSWORD), 200);
        assertNotEquals(oldSessionId, client.session.getId());
        client.csrf = oldToken;
        client.send(put("/api/budgets/" + MONTH), budget(100000), 403);
        client.token();
        client.send(put("/api/budgets/" + MONTH), budget(100000), 200);
        assertEquals(
                403,
                mvc.perform(post("/api/auth/logout").session(client.session))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        client.token();
        client.send(post("/api/auth/logout"), null, 204);
        assertTrue(client.session.isInvalid());
        assertEquals(401, mvc.perform(get("/api/auth/me")).andReturn().getResponse().getStatus());
    }

    @Test
    void dataIsIsolatedBetweenAccounts() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        alice.send(put("/api/budgets/" + MONTH), budget(100000), 200);
        var expense = body(alice.send(post("/api/expenses"), alice.expense(1250), 201));
        var id = expense.get("id").asText();
        bob.send(get("/api/expenses/" + id), null, 404);
        var updated = new HashMap<>(alice.expense(2000));
        updated.put("version", 0);
        bob.send(put("/api/expenses/" + id), updated, 404);
        bob.send(delete("/api/expenses/" + id).param("version", "0"), null, 404);
        assertEquals(
                0,
                body(bob.send(get("/api/budgets/" + MONTH), null, 200))
                        .get("amountCents")
                        .asLong());
        assertEquals(
                0,
                body(bob.send(get("/api/expenses").param("month", MONTH), null, 200))
                        .get("totalElements")
                        .asLong());
        alice.send(post("/api/savings"), saving("DEPOSIT", 1000), 201);
        assertEquals(
                0,
                body(bob.send(get("/api/savings/balance"), null, 200))
                        .get("balanceCents")
                        .asLong());
        assertEquals(
                0, body(bob.send(get("/api/savings"), null, 200)).get("totalElements").asLong());
        assertEquals(
                0,
                body(bob.send(get("/api/summary").param("month", MONTH), null, 200))
                        .get("spentCents")
                        .asLong());
    }

    @Test
    void monthlyTotalsAndSavingsRules() throws Exception {
        var client = new Client().authenticated();
        assertEquals(1, body(client.send(get("/api/categories"), null, 200)).size());
        client.send(put("/api/budgets/" + MONTH), budget(100000), 200);
        client.send(post("/api/expenses"), client.expense(1250), 201);
        client.send(post("/api/savings"), saving("DEPOSIT", 10000), 201);
        client.send(post("/api/savings"), saving("WITHDRAWAL", 2500), 201);
        var summary = body(client.send(get("/api/summary").param("month", MONTH), null, 200));
        assertEquals(1250, summary.get("spentCents").asLong());
        assertEquals(7500, summary.get("savedCents").asLong());
        assertEquals(91250, summary.get("availableCents").asLong());
        assertEquals(7500, summary.get("savingsBalanceCents").asLong());
        assertEquals(1250, summary.get("dailyExpenses").get(0).get("spentCents").asLong());
        client.send(post("/api/savings"), saving("WITHDRAWAL", 7501), 409);
        client.send(post("/api/savings"), saving("DEPOSIT", 91251), 409);
        client.send(post("/api/expenses"), client.expense(0), 400);
        var decimal = new HashMap<>(client.expense(100));
        decimal.put("amountCents", 1.5);
        client.send(post("/api/expenses"), decimal, 400);
        var invalid = new HashMap<>(client.expense(100));
        invalid.put("date", "2026-02-30");
        client.send(post("/api/expenses"), invalid, 400);
        client.send(get("/api/summary").param("month", "2026-99"), null, 400);
        client.send(get("/api/expenses").param("month", MONTH).param("size", "1000"), null, 400);
    }

    @Test
    void versionsPreventOverwritingAndCategoryLimitsApply() throws Exception {
        var client = new Client().authenticated();
        client.send(
                put("/api/budgets/" + MONTH),
                Map.of("amountCents", 100000, "limits", Map.of(client.categoryId, 15000)),
                200);
        client.send(
                put("/api/budgets/" + MONTH),
                Map.of(
                        "amountCents",
                        110000,
                        "limits",
                        Map.of(client.categoryId, 20000),
                        "version",
                        0),
                200);
        client.send(
                put("/api/budgets/" + MONTH),
                Map.of("amountCents", 120000, "limits", Map.of(), "version", 0),
                409);
        var entry = body(client.send(post("/api/expenses"), client.expense(100), 201));
        var id = entry.get("id").asText();
        var edit = new HashMap<>(client.expense(200));
        edit.put("version", 0);
        client.send(put("/api/expenses/" + id), edit, 200);
        client.send(put("/api/expenses/" + id), edit, 409);
        client.send(delete("/api/expenses/" + id).param("version", "0"), null, 409);
        var summary = body(client.send(get("/api/summary").param("month", MONTH), null, 200));
        assertEquals(110000, summary.get("budgetCents").asLong());
        for (var category : summary.get("categories"))
            if (category.get("categoryId").asText().equals(client.categoryId))
                assertEquals(20000, category.get("limitCents").asLong());
        client.send(delete("/api/expenses/" + id).param("version", "1"), null, 204);
        client.send(get("/api/expenses/" + id), null, 404);
    }

    @Test
    void expenseFiltersPaginationAndLiteralSearch() throws Exception {
        var client = new Client().authenticated();
        client.send(post("/api/expenses"), client.expense(100), 201);
        var second = new HashMap<>(client.expense(200));
        second.put("note", "Seconda spesa");
        client.send(post("/api/expenses"), second, 201);
        var discount = new HashMap<>(client.expense(300));
        discount.put("note", "Sconto 10% speciale");
        client.send(post("/api/expenses"), discount, 201);
        var result =
                body(
                        client.send(
                                get("/api/expenses")
                                        .param("month", MONTH)
                                        .param("categoryId", client.categoryId)
                                        .param("search", "SPESA")
                                        .param("size", "1")
                                        .param("page", "1"),
                                null,
                                200));
        assertEquals(2, result.get("totalElements").asLong());
        assertEquals(2, result.get("totalPages").asInt());
        assertEquals(1, result.get("items").size());
        assertEquals(1, result.get("page").asInt());
        assertEquals(
                1,
                body(client.send(
                                get("/api/expenses").param("month", MONTH).param("search", "%"),
                                null,
                                200))
                        .get("totalElements")
                        .asLong());
        assertEquals(
                3,
                body(client.send(
                                get("/api/expenses")
                                        .param("month", MONTH)
                                        .param("search", "")
                                        .param("categoryId", ""),
                                null,
                                200))
                        .get("totalElements")
                        .asLong());
        client.send(
                get("/api/expenses").param("month", MONTH).param("categoryId", "non-esiste"),
                null,
                400);
    }

    JsonNode monthExpenses(Client client, String month) throws Exception {
        return body(client.send(get("/api/expenses").param("month", month), null, 200));
    }

    @Test
    void usualBudgetIsInheritedWithoutChangingCustomizedOrPreviousMonths() throws Exception {
        var client = new Client().authenticated();
        client.send(put("/api/budgets/2026-12"), budget(130000), 200);
        client.send(
                put("/api/budgets/2026-11"),
                Map.of(
                        "amountCents",
                        100000,
                        "limits",
                        Map.of(client.categoryId, 20000),
                        "applyToFutureMonths",
                        true),
                200);

        var january = body(client.send(get("/api/budgets/2027-01"), null, 200));
        assertEquals(100000, january.get("amountCents").asLong());
        assertTrue(january.get("inherited").asBoolean());
        assertEquals(20000, january.get("limits").get(client.categoryId).asLong());
        assertEquals(
                130000,
                body(client.send(get("/api/budgets/2026-12"), null, 200))
                        .get("amountCents")
                        .asLong());
        assertEquals(
                0,
                body(client.send(get("/api/budgets/2026-10"), null, 200))
                        .get("amountCents")
                        .asLong());

        client.send(
                put("/api/budgets/2027-01"),
                Map.of(
                        "amountCents",
                        110000,
                        "limits",
                        Map.of(),
                        "applyToFutureMonths",
                        true,
                        "defaultStartMonth",
                        january.get("defaultStartMonth").asText(),
                        "defaultVersion",
                        january.get("defaultVersion").asLong()),
                200);
        assertEquals(
                110000,
                body(client.send(get("/api/budgets/2027-02"), null, 200))
                        .get("amountCents")
                        .asLong());
        assertEquals(
                100000,
                body(client.send(get("/api/budgets/2026-11"), null, 200))
                        .get("amountCents")
                        .asLong());
        assertEquals(
                130000,
                body(client.send(get("/api/budgets/2026-12"), null, 200))
                        .get("amountCents")
                        .asLong());

        client.send(
                put("/api/budgets/2027-03"),
                Map.of(
                        "amountCents",
                        120000,
                        "limits",
                        Map.of(),
                        "applyToFutureMonths",
                        true,
                        "defaultStartMonth",
                        "2026-11",
                        "defaultVersion",
                        0),
                409);
        var other = new Client().authenticated();
        assertEquals(
                0,
                body(other.send(get("/api/budgets/2027-02"), null, 200))
                        .get("amountCents")
                        .asLong());
    }

    @Test
    void recurringExpensesAreUniqueAndUseTheLastValidDayOfTheMonth() throws Exception {
        var client = new Client().authenticated();
        client.send(
                post("/api/recurring-expenses"), client.recurringRule("2026-11", 70000, 31), 201);
        assertEquals(0, monthExpenses(client, "2026-10").get("totalElements").asLong());
        assertEquals(
                "2026-11-30",
                monthExpenses(client, "2026-11").get("items").get(0).get("date").asText());
        assertEquals(
                "2027-01-31",
                monthExpenses(client, "2027-01").get("items").get(0).get("date").asText());
        assertEquals(
                "2027-02-28",
                monthExpenses(client, "2027-02").get("items").get(0).get("date").asText());
        assertEquals(
                "2028-02-29",
                monthExpenses(client, "2028-02").get("items").get(0).get("date").asText());

        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<String> openMonth =
                    () -> {
                        gate.await();
                        var result = monthExpenses(client, "2027-04");
                        assertEquals(1, result.get("totalElements").asLong());
                        return result.get("items").get(0).get("id").asText();
                    };
            var first = pool.submit(openMonth);
            var second = pool.submit(openMonth);
            gate.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
        assertEquals(1, monthExpenses(client, "2027-04").get("totalElements").asLong());
    }

    @Test
    void anExistingExpenseCanBecomeRecurringWithoutDuplicatingItsFirstMonth() throws Exception {
        var client = new Client().authenticated();
        var first = body(client.send(post("/api/expenses"), client.expense(70000), 201));
        var update = new HashMap<>(client.expense(70000));
        update.put("version", 0);
        update.put("recurring", true);
        client.send(put("/api/expenses/" + first.get("id").asText()), update, 200);

        assertEquals(1, monthExpenses(client, MONTH).get("totalElements").asLong());
        var december = monthExpenses(client, "2026-12");
        assertEquals(1, december.get("totalElements").asLong());
        assertEquals(70000, december.get("items").get(0).get("amountCents").asLong());
        assertFalse(december.get("items").get(0).get("recurringExpenseId").isNull());
    }

    @Test
    void changesToARecurringRulePreserveThePastAndSingleMonthExceptions() throws Exception {
        var client = new Client().authenticated();
        var rule =
                body(
                        client.send(
                                post("/api/recurring-expenses"),
                                client.recurringRule("2026-11", 70000, 1),
                                201));
        var december = monthExpenses(client, "2026-12").get("items").get(0);
        var edit = new HashMap<>(client.recurringRule("2026-12", 75000, 5));
        edit.put("version", rule.get("version").asLong());
        var changed =
                body(
                        client.send(
                                put("/api/recurring-expenses/" + rule.get("id").asText()),
                                edit,
                                200));

        assertEquals(
                70000,
                monthExpenses(client, "2026-11").get("items").get(0).get("amountCents").asLong());
        var updatedDecember = monthExpenses(client, "2026-12").get("items").get(0);
        assertEquals(december.get("id").asText(), updatedDecember.get("id").asText());
        assertEquals(75000, updatedDecember.get("amountCents").asLong());
        assertEquals("2026-12-05", updatedDecember.get("date").asText());

        client.send(
                put("/api/expenses/" + updatedDecember.get("id").asText()),
                Map.of(
                        "categoryId",
                        client.categoryId,
                        "amountCents",
                        80000,
                        "date",
                        "2026-12-05",
                        "note",
                        "Affitto con conguaglio",
                        "version",
                        updatedDecember.get("version").asLong()),
                200);
        edit.put("amountCents", 76000);
        edit.put("version", changed.get("version").asLong());
        client.send(put("/api/recurring-expenses/" + rule.get("id").asText()), edit, 200);

        var exception = monthExpenses(client, "2026-12").get("items").get(0);
        assertEquals(80000, exception.get("amountCents").asLong());
        assertTrue(exception.get("recurringEdited").asBoolean());
        assertEquals(
                76000,
                monthExpenses(client, "2027-01").get("items").get(0).get("amountCents").asLong());
    }

    @Test
    void deletingAMonthlyOccurrenceDoesNotRecreateItAndStoppingPreservesHistory() throws Exception {
        var client = new Client().authenticated();
        var rule =
                body(
                        client.send(
                                post("/api/recurring-expenses"),
                                client.recurringRule("2026-11", 70000, 1),
                                201));
        var december = monthExpenses(client, "2026-12").get("items").get(0);
        client.send(
                delete("/api/expenses/" + december.get("id").asText())
                        .param("version", december.get("version").asText()),
                null,
                204);
        assertEquals(0, monthExpenses(client, "2026-12").get("totalElements").asLong());
        assertEquals(1, monthExpenses(client, "2027-01").get("totalElements").asLong());

        var stop = new HashMap<>(client.recurringRule("2027-01", 70000, 1));
        stop.put("active", false);
        stop.put("version", rule.get("version").asLong());
        var stopped =
                body(
                        client.send(
                                put("/api/recurring-expenses/" + rule.get("id").asText()),
                                stop,
                                200));
        assertEquals(0, monthExpenses(client, "2027-01").get("totalElements").asLong());
        assertEquals(0, monthExpenses(client, "2027-02").get("totalElements").asLong());
        assertEquals(1, monthExpenses(client, "2026-11").get("totalElements").asLong());

        var resume = new HashMap<>(client.recurringRule("2027-03", 70000, 1));
        resume.put("version", stopped.get("version").asLong());
        client.send(put("/api/recurring-expenses/" + rule.get("id").asText()), resume, 200);
        assertEquals(1, monthExpenses(client, "2027-03").get("totalElements").asLong());
        assertEquals(0, monthExpenses(client, "2026-12").get("totalElements").asLong());
    }

    @Test
    void recurringRulesAreOwnedValidatedAndIncludedInSavingsAvailability() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        alice.send(put("/api/budgets/" + MONTH), budget(100000), 200);
        var rule =
                body(
                        alice.send(
                                post("/api/recurring-expenses"),
                                alice.recurringRule(MONTH, 70000, 1),
                                201));
        assertEquals(
                0,
                body(bob.send(get("/api/recurring-expenses").param("month", MONTH), null, 200))
                        .size());
        var edit = new HashMap<>(alice.recurringRule(MONTH, 80000, 1));
        edit.put("version", 0);
        bob.send(put("/api/recurring-expenses/" + rule.get("id").asText()), edit, 404);
        alice.send(post("/api/recurring-expenses"), alice.recurringRule(MONTH, 70000, 0), 400);
        alice.send(post("/api/savings"), saving("DEPOSIT", 30001), 409);
        alice.send(post("/api/savings"), saving("DEPOSIT", 30000), 201);
        assertEquals(
                0,
                body(alice.send(get("/api/summary").param("month", MONTH), null, 200))
                        .get("availableCents")
                        .asLong());
        assertEquals(0, monthExpenses(bob, MONTH).get("totalElements").asLong());
    }

    @Test
    void categoriesStartWithOneExampleAndBelongToEachAccount() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        var initial = body(alice.send(get("/api/categories"), null, 200));
        assertEquals(1, initial.size());
        assertEquals("Spesa di esempio", initial.get(0).get("name").asText());
        assertNotEquals(alice.categoryId, bob.categoryId);

        var edited =
                body(
                        alice.send(
                                put("/api/categories/" + alice.categoryId),
                                Map.of(
                                        "name",
                                        "Casa",
                                        "defaultLimitCents",
                                        80000,
                                        "color",
                                        "#AABBCC",
                                        "version",
                                        0),
                                200));
        assertEquals("Casa", edited.get("name").asText());
        assertEquals("#aabbcc", edited.get("color").asText());
        assertEquals(80000, edited.get("defaultLimitCents").asLong());
        alice.send(
                put("/api/categories/" + alice.categoryId),
                Map.of("name", "Vecchio", "defaultLimitCents", 0, "color", "#759186", "version", 0),
                409);
        bob.send(
                put("/api/categories/" + alice.categoryId),
                Map.of("name", "Non mia", "defaultLimitCents", 0, "color", "#759186", "version", 1),
                404);
        bob.send(delete("/api/categories/" + alice.categoryId).param("version", "1"), null, 404);
        var foreignExpense = new HashMap<>(bob.expense(500));
        foreignExpense.put("categoryId", alice.categoryId);
        bob.send(post("/api/expenses"), foreignExpense, 400);
        bob.send(
                put("/api/budgets/" + MONTH),
                Map.of("amountCents", 10000, "limits", Map.of(alice.categoryId, 1000)),
                400);
        var foreignRule = new HashMap<>(bob.recurringRule(MONTH, 500, 1));
        foreignRule.put("categoryId", alice.categoryId);
        bob.send(post("/api/recurring-expenses"), foreignRule, 400);
        bob.send(
                get("/api/expenses").param("month", MONTH).param("categoryId", alice.categoryId),
                null,
                400);
        assertEquals(
                "Spesa di esempio",
                body(bob.send(get("/api/categories"), null, 200)).get(0).get("name").asText());
    }

    @Test
    void categoriesCanBeAddedAndDeletedWithoutTheExampleReappearing() throws Exception {
        var client = new Client().authenticated();
        var created =
                body(
                        client.send(
                                post("/api/categories"),
                                Map.of(
                                        "name",
                                        "Sport",
                                        "defaultLimitCents",
                                        5000,
                                        "color",
                                        "#759186"),
                                201));
        assertEquals(2, body(client.send(get("/api/categories"), null, 200)).size());
        client.send(
                post("/api/categories"),
                Map.of("name", " SPORT ", "defaultLimitCents", 0, "color", "#759186"),
                409);
        client.send(
                delete("/api/categories/" + created.get("id").asText()).param("version", "0"),
                null,
                204);
        client.send(
                delete("/api/categories/" + client.categoryId).param("version", "0"), null, 204);
        assertEquals(0, body(client.send(get("/api/categories"), null, 200)).size());
        assertEquals(
                0,
                body(client.send(get("/api/summary").param("month", MONTH), null, 200))
                        .get("categories")
                        .size());
        assertEquals(0, body(client.send(get("/api/categories"), null, 200)).size());
        client.send(
                post("/api/categories"),
                Map.of("name", "Una nuova categoria", "defaultLimitCents", 0, "color", "#759186"),
                201);
    }

    @Test
    void categoryValidationAndCsrfAreEnforced() throws Exception {
        var client = new Client().authenticated();
        for (var invalid :
                List.of(
                        Map.of("name", " ", "defaultLimitCents", 0, "color", "#759186"),
                        Map.of("name", "Prova", "defaultLimitCents", -1, "color", "#759186"),
                        Map.of("name", "Prova", "defaultLimitCents", 0, "color", "red"),
                        Map.of(
                                "name",
                                "Prova",
                                "defaultLimitCents",
                                0,
                                "color",
                                "#759186",
                                "userId",
                                UUID.randomUUID().toString()))) {
            client.send(post("/api/categories"), invalid, 400);
        }
        assertEquals(
                403,
                mvc.perform(
                                post("/api/categories")
                                        .session(client.session)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        assertEquals(
                401,
                mvc.perform(
                                post("/api/categories")
                                        .with(
                                                org.springframework.security.test.web.servlet
                                                        .request
                                                        .SecurityMockMvcRequestPostProcessors
                                                        .csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andReturn()
                        .getResponse()
                        .getStatus());
    }

    @Test
    void deletingAUsedCategoryTransfersExpensesRulesAndBudgetLimitsAtomically() throws Exception {
        var client = new Client().authenticated();
        var other = new Client().authenticated();
        other.send(post("/api/expenses"), other.expense(900), 201);
        var target =
                body(client.send(
                                post("/api/categories"),
                                Map.of("name", "Casa", "defaultLimitCents", 0, "color", "#aabbcc"),
                                201))
                        .get("id")
                        .asText();
        client.send(
                put("/api/budgets/" + MONTH),
                Map.of(
                        "amountCents",
                        100000,
                        "limits",
                        Map.of(client.categoryId, 10000, target, 20000),
                        "applyToFutureMonths",
                        true),
                200);
        var expense = body(client.send(post("/api/expenses"), client.expense(500), 201));
        var rule =
                body(
                        client.send(
                                post("/api/recurring-expenses"),
                                client.recurringRule(MONTH, 700, 1),
                                201));
        client.send(
                delete("/api/categories/" + client.categoryId).param("version", "0"), null, 409);
        client.send(
                delete("/api/categories/" + client.categoryId)
                        .param("version", "0")
                        .param("replacementId", other.categoryId),
                null,
                404);
        client.send(
                delete("/api/categories/" + client.categoryId)
                        .param("version", "0")
                        .param("replacementId", target),
                null,
                204);

        var moved =
                body(client.send(get("/api/expenses/" + expense.get("id").asText()), null, 200));
        assertEquals(target, moved.get("categoryId").asText());
        assertEquals(500, moved.get("amountCents").asLong());
        assertEquals("2026-11-18", moved.get("date").asText());
        var summary = body(client.send(get("/api/summary").param("month", MONTH), null, 200));
        assertEquals(1200, summary.get("spentCents").asLong());
        assertEquals(1, summary.get("categories").size());
        var current = body(client.send(get("/api/budgets/" + MONTH), null, 200));
        assertEquals(30000, current.get("limits").get(target).asLong());
        assertFalse(current.get("limits").has(client.categoryId));
        assertEquals(
                30000,
                body(client.send(get("/api/budgets/2027-01"), null, 200))
                        .get("limits")
                        .get(target)
                        .asLong());
        assertEquals(
                target,
                monthExpenses(client, "2027-01").get("items").get(0).get("categoryId").asText());
        var movedRule =
                body(client.send(get("/api/recurring-expenses").param("month", MONTH), null, 200))
                        .get(0);
        assertEquals(target, movedRule.get("categoryId").asText());
        assertTrue(movedRule.get("version").asLong() > rule.get("version").asLong());
        var staleExpense = new HashMap<>(client.expense(999));
        staleExpense.put("categoryId", target);
        staleExpense.put("version", expense.get("version").asLong());
        client.send(put("/api/expenses/" + expense.get("id").asText()), staleExpense, 409);
        client.send(
                put("/api/budgets/" + MONTH),
                Map.of("amountCents", 200000, "limits", Map.of(target, 1), "version", 0),
                409);
        assertEquals(
                other.categoryId,
                monthExpenses(other, MONTH).get("items").get(0).get("categoryId").asText());
        assertEquals(1, body(client.send(get("/api/categories"), null, 200)).size());
    }

    @Test
    void transferringAnExcessiveCombinedLimitRollsBackEverything() throws Exception {
        var client = new Client().authenticated();
        var target =
                body(client.send(
                                post("/api/categories"),
                                Map.of(
                                        "name",
                                        "Destinazione",
                                        "defaultLimitCents",
                                        0,
                                        "color",
                                        "#759186"),
                                201))
                        .get("id")
                        .asText();
        client.send(
                put("/api/budgets/" + MONTH),
                Map.of(
                        "amountCents",
                        100000,
                        "limits",
                        Map.of(client.categoryId, 100000000000L, target, 1L)),
                200);
        var expense = body(client.send(post("/api/expenses"), client.expense(100), 201));
        client.send(
                delete("/api/categories/" + client.categoryId)
                        .param("version", "0")
                        .param("replacementId", target),
                null,
                400);
        assertEquals(2, body(client.send(get("/api/categories"), null, 200)).size());
        assertEquals(
                client.categoryId,
                body(client.send(get("/api/expenses/" + expense.get("id").asText()), null, 200))
                        .get("categoryId")
                        .asText());
    }

    @Test
    void concurrentWithdrawalsCannotOverdraw() throws Exception {
        var client = new Client().authenticated();
        client.send(put("/api/budgets/" + MONTH), budget(10000), 200);
        client.send(post("/api/savings"), saving("DEPOSIT", 1000), 201);
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> withdraw =
                    () -> {
                        gate.await();
                        return mvc.perform(
                                        post("/api/savings")
                                                .session(client.session)
                                                .header("X-CSRF-TOKEN", client.csrf)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        json.writeValueAsString(
                                                                saving("WITHDRAWAL", 800))))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            var first = pool.submit(withdraw);
            var second = pool.submit(withdraw);
            gate.countDown();
            var statuses =
                    new ArrayList<>(
                            List.of(
                                    first.get(15, TimeUnit.SECONDS),
                                    second.get(15, TimeUnit.SECONDS)));
            Collections.sort(statuses);
            assertEquals(List.of(201, 409), statuses);
        }
        assertEquals(
                200,
                body(client.send(get("/api/savings/balance"), null, 200))
                        .get("balanceCents")
                        .asLong());
    }

    String userId(Client client) throws Exception {
        return body(client.send(get("/api/auth/me"), null, 200)).get("id").asText();
    }

    @Test
    void notificationsArriveOnlyForTheOtherUserAndReadWatermarksPreserveNewEvents()
            throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        var other = new Client().authenticated();
        var nickname = body(bob.send(get("/api/auth/me"), null, 200)).get("nickname").asText();
        var invitation =
                body(
                        alice.send(
                                post("/api/shared/connections"),
                                Map.of("nickname", nickname),
                                201));
        String connection = invitation.get("id").asText();
        var incoming = body(bob.send(get("/api/shared/notifications"), null, 200));
        assertEquals(1, incoming.get("unreadCount").asLong());
        long inviteNotification = incoming.get("latestId").asLong();
        assertEquals(connection, incoming.get("items").get(0).get("connectionId").asText());
        assertEquals(
                0,
                body(alice.send(get("/api/shared/notifications"), null, 200))
                        .get("unreadCount")
                        .asLong());
        other.send(
                put("/api/shared/notifications/read"),
                Map.of("throughId", inviteNotification),
                204);
        assertEquals(
                1,
                body(bob.send(get("/api/shared/notifications"), null, 200))
                        .get("unreadCount")
                        .asLong());
        bob.send(
                post("/api/shared/connections/" + connection + "/respond"),
                Map.of("accept", true, "version", 0),
                200);
        assertEquals(
                1,
                body(alice.send(get("/api/shared/notifications"), null, 200))
                        .get("unreadCount")
                        .asLong());
        var entry =
                body(
                        alice.send(
                                post("/api/shared/connections/" + connection + "/expenses"),
                                sharedExpense(alice, 10000, 5000, "2026-11-18"),
                                201));
        bob.send(
                put("/api/shared/notifications/read"),
                Map.of("throughId", inviteNotification),
                204);
        incoming = body(bob.send(get("/api/shared/notifications"), null, 200));
        assertEquals(1, incoming.get("unreadCount").asLong());
        assertTrue(
                incoming.get("items").get(0).get("message").asText().contains("spesa condivisa"));
        bob.send(
                put("/api/shared/notifications/read"),
                Map.of("throughId", incoming.get("latestId").asLong()),
                204);
        assertEquals(
                0,
                body(bob.send(get("/api/shared/notifications"), null, 200))
                        .get("unreadCount")
                        .asLong());
        var correction = new HashMap<>(sharedExpense(alice, 10000, 4000, "2026-11-18"));
        correction.put("version", 0);
        alice.send(
                put(
                        "/api/shared/connections/"
                                + connection
                                + "/expenses/"
                                + entry.get("id").asText()),
                correction,
                200);
        assertEquals(
                1,
                body(bob.send(get("/api/shared/notifications"), null, 200))
                        .get("unreadCount")
                        .asLong());
        alice.send(
                delete(
                                "/api/shared/connections/"
                                        + connection
                                        + "/entries/"
                                        + entry.get("id").asText())
                        .param("version", "1"),
                null,
                204);
        assertEquals(
                2,
                body(bob.send(get("/api/shared/notifications"), null, 200))
                        .get("unreadCount")
                        .asLong());
        assertEquals(
                0,
                body(other.send(get("/api/shared/notifications"), null, 200)).get("items").size());
        assertEquals(
                401,
                mvc.perform(get("/api/shared/notifications"))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        assertEquals(
                403,
                mvc.perform(
                                put("/api/shared/notifications/read")
                                        .session(bob.session)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"throughId\":1}"))
                        .andReturn()
                        .getResponse()
                        .getStatus());
    }

    String connect(Client first, Client second) throws Exception {
        String nickname =
                body(second.send(get("/api/auth/me"), null, 200)).get("nickname").asText();
        var invitation =
                body(
                        first.send(
                                post("/api/shared/connections"),
                                Map.of("nickname", nickname),
                                201));
        String id = invitation.get("id").asText();
        second.send(
                post("/api/shared/connections/" + id + "/respond"),
                Map.of("accept", true, "version", invitation.get("version").asLong()),
                200);
        return id;
    }

    Map<String, Object> sharedExpense(Client payer, long total, long mine, String date)
            throws Exception {
        return Map.of(
                "payerId",
                userId(payer),
                "amountCents",
                total,
                "myShareCents",
                mine,
                "date",
                date,
                "note",
                "Cena condivisa");
    }

    JsonNode personalSummary(Client client, String month) throws Exception {
        return body(client.send(get("/api/summary").param("month", month), null, 200));
    }

    JsonNode sharedBalance(Client client, String connection) throws Exception {
        return body(
                client.send(
                        get("/api/shared/connections/" + connection + "/balance")
                                .param("month", MONTH),
                        null,
                        200));
    }

    @Test
    void nicknamesAreUniqueAndInvitationsRequireAcceptance() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        var stranger = new Client().authenticated();
        String nickname = "nick_" + UUID.randomUUID().toString().replace("-", "");
        var profile =
                body(
                        bob.send(
                                put("/api/auth/nickname"),
                                Map.of("nickname", nickname.toUpperCase(Locale.ROOT)),
                                200));
        assertEquals(nickname, profile.get("nickname").asText());
        alice.send(put("/api/auth/nickname"), Map.of("nickname", nickname), 409);
        alice.send(put("/api/auth/nickname"), Map.of("nickname", "non valido"), 400);
        bob.send(post("/api/shared/connections"), Map.of("nickname", nickname), 400);
        alice.send(
                post("/api/shared/connections"),
                Map.of("nickname", "assente_" + UUID.randomUUID().toString().replace("-", "")),
                404);
        var invitation =
                body(
                        alice.send(
                                post("/api/shared/connections"),
                                Map.of("nickname", nickname),
                                201));
        String id = invitation.get("id").asText();
        assertEquals("PENDING", invitation.get("status").asText());
        var incoming = body(bob.send(get("/api/shared/connections"), null, 200));
        assertTrue(incoming.get(0).get("incoming").asBoolean());
        assertFalse(incoming.toString().contains(alice.email));
        alice.send(get("/api/shared/connections/" + id + "/entries"), null, 409);
        alice.send(
                post("/api/shared/connections/" + id + "/respond"),
                Map.of("accept", true, "version", 0),
                409);
        stranger.send(get("/api/shared/connections/" + id + "/entries"), null, 404);
        bob.send(
                post("/api/shared/connections/" + id + "/respond"),
                Map.of("accept", true, "version", 0),
                200);
        alice.send(get("/api/shared/connections/" + id + "/entries"), null, 200);
        alice.send(post("/api/shared/connections"), Map.of("nickname", nickname), 409);
        assertEquals(0, body(stranger.send(get("/api/shared/connections"), null, 200)).size());
    }

    @Test
    void sharedCashFlowsAndPartialReimbursementsUpdateBothPersonalBudgets() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        String connection = connect(alice, bob);
        alice.send(put("/api/budgets/" + MONTH), budget(100000), 200);
        bob.send(put("/api/budgets/" + MONTH), budget(100000), 200);
        alice.send(
                post("/api/shared/connections/" + connection + "/expenses"),
                sharedExpense(alice, 10000, 4000, "2026-11-18"),
                201);
        assertEquals(90000, personalSummary(alice, MONTH).get("availableCents").asLong());
        assertEquals(10000, personalSummary(alice, MONTH).get("sharedPaidCents").asLong());
        assertEquals(100000, personalSummary(bob, MONTH).get("availableCents").asLong());
        assertEquals(6000, sharedBalance(alice, connection).get("balanceCents").asLong());
        assertEquals(-6000, sharedBalance(bob, connection).get("balanceCents").asLong());
        assertEquals(0, monthExpenses(alice, MONTH).get("totalElements").asLong());
        bob.send(
                post("/api/shared/connections/" + connection + "/settlements"),
                Map.of("amountCents", 2000, "date", "2026-11-19", "note", "Rimborso parziale"),
                201);
        assertEquals(92000, personalSummary(alice, MONTH).get("availableCents").asLong());
        assertEquals(2000, personalSummary(alice, MONTH).get("sharedReceivedCents").asLong());
        assertEquals(98000, personalSummary(bob, MONTH).get("availableCents").asLong());
        assertEquals(4000, sharedBalance(alice, connection).get("balanceCents").asLong());
        bob.send(
                post("/api/shared/connections/" + connection + "/settlements"),
                Map.of("amountCents", 4001, "date", "2026-11-19", "note", "Troppo"),
                409);
        alice.send(
                post("/api/shared/connections/" + connection + "/settlements"),
                Map.of("amountCents", 1, "date", "2026-11-19", "note", "Non ho debiti"),
                409);
        bob.send(
                post("/api/shared/connections/" + connection + "/settlements"),
                Map.of("amountCents", 4000, "date", "2026-11-20", "note", "Saldo"),
                201);
        assertEquals(96000, personalSummary(alice, MONTH).get("availableCents").asLong());
        assertEquals(94000, personalSummary(bob, MONTH).get("availableCents").asLong());
        assertEquals(0, sharedBalance(alice, connection).get("balanceCents").asLong());
        assertEquals(0, sharedBalance(bob, connection).get("balanceCents").asLong());
        bob.send(post("/api/savings"), saving("DEPOSIT", 94001), 409);
    }

    @Test
    void sharedEntriesArePrivateVersionedAndCorrectableByTheirCreator() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        var stranger = new Client().authenticated();
        String connection = connect(alice, bob);
        var created =
                body(
                        alice.send(
                                post("/api/shared/connections/" + connection + "/expenses"),
                                sharedExpense(bob, 101, 50, "2026-11-18"),
                                201));
        String id = created.get("id").asText();
        var bobView =
                body(bob.send(get("/api/shared/connections/" + connection + "/entries"), null, 200))
                        .get("items")
                        .get(0);
        assertEquals(51, bobView.get("myShareCents").asLong());
        assertFalse(bobView.get("editable").asBoolean());
        var edit = new HashMap<>(sharedExpense(alice, 200, 60, "2026-11-18"));
        edit.put("version", 0);
        bob.send(put("/api/shared/connections/" + connection + "/expenses/" + id), edit, 403);
        stranger.send(put("/api/shared/connections/" + connection + "/expenses/" + id), edit, 404);
        alice.send(put("/api/shared/connections/" + connection + "/expenses/" + id), edit, 200);
        alice.send(put("/api/shared/connections/" + connection + "/expenses/" + id), edit, 409);
        assertEquals(200, personalSummary(alice, MONTH).get("sharedPaidCents").asLong());
        assertEquals(0, personalSummary(bob, MONTH).get("sharedPaidCents").asLong());
        assertEquals(140, sharedBalance(alice, connection).get("balanceCents").asLong());
        alice.send(
                delete("/api/shared/connections/" + connection + "/entries/" + id)
                        .param("version", "0"),
                null,
                409);
        alice.send(
                delete("/api/shared/connections/" + connection + "/entries/" + id)
                        .param("version", "1"),
                null,
                204);
        assertEquals(0, personalSummary(alice, MONTH).get("sharedPaidCents").asLong());
        assertEquals(0, sharedBalance(alice, connection).get("balanceCents").asLong());
    }

    @Test
    void reimbursementsUseTheirOwnMonthAndCanBeCorrectedWithoutLosingTheExpense() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        String connection = connect(alice, bob);
        alice.send(
                post("/api/shared/connections/" + connection + "/expenses"),
                sharedExpense(alice, 10000, 5000, "2026-11-18"),
                201);
        var refund =
                body(
                        bob.send(
                                post("/api/shared/connections/" + connection + "/settlements"),
                                Map.of(
                                        "amountCents",
                                        5000,
                                        "date",
                                        "2026-12-01",
                                        "note",
                                        "Saldo dicembre"),
                                201));
        assertEquals(-10000, personalSummary(alice, MONTH).get("availableCents").asLong());
        assertEquals(5000, personalSummary(alice, "2026-12").get("availableCents").asLong());
        assertEquals(-5000, personalSummary(bob, "2026-12").get("availableCents").asLong());
        assertEquals(0, personalSummary(bob, MONTH).get("sharedPaidCents").asLong());
        bob.send(
                delete(
                                "/api/shared/connections/"
                                        + connection
                                        + "/entries/"
                                        + refund.get("id").asText())
                        .param("version", "0"),
                null,
                204);
        assertEquals(-5000, sharedBalance(bob, connection).get("balanceCents").asLong());
        assertEquals(0, personalSummary(alice, "2026-12").get("availableCents").asLong());
    }

    @Test
    void sharedAmountsParticipantsAndInvitationsAreValidated() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        var other = new Client().authenticated();
        String connection = connect(alice, bob);
        alice.send(
                post("/api/shared/connections/" + connection + "/expenses"),
                sharedExpense(alice, 100, 101, "2026-11-18"),
                400);
        alice.send(
                post("/api/shared/connections/" + connection + "/expenses"),
                sharedExpense(other, 100, 50, "2026-11-18"),
                400);
        alice.send(
                post("/api/shared/connections/" + connection + "/expenses"),
                sharedExpense(alice, 100, 50, "1800-01-01"),
                400);
        alice.send(
                get("/api/shared/connections/" + connection + "/entries").param("size", "101"),
                null,
                400);
        alice.send(
                get("/api/shared/connections/" + connection + "/balance").param("month", "2026-99"),
                null,
                400);
        var nickname = body(other.send(get("/api/auth/me"), null, 200)).get("nickname").asText();
        var pending =
                body(
                        alice.send(
                                post("/api/shared/connections"),
                                Map.of("nickname", nickname),
                                201));
        other.send(
                post("/api/shared/connections/" + pending.get("id").asText() + "/respond"),
                Map.of("accept", false, "version", 0),
                200);
        alice.send(
                get("/api/shared/connections/" + pending.get("id").asText() + "/entries"),
                null,
                409);
        assertEquals(0, body(other.send(get("/api/shared/connections"), null, 200)).size());
    }

    @Test
    void simultaneousReimbursementsCannotPayTheSameDebtTwice() throws Exception {
        var alice = new Client().authenticated();
        var bob = new Client().authenticated();
        String connection = connect(alice, bob);
        alice.send(
                post("/api/shared/connections/" + connection + "/expenses"),
                sharedExpense(alice, 10000, 5000, "2026-11-18"),
                201);
        var gate = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            Callable<Integer> operation =
                    () -> {
                        gate.await();
                        return mvc.perform(
                                        post("/api/shared/connections/"
                                                        + connection
                                                        + "/settlements")
                                                .session(bob.session)
                                                .header("X-CSRF-TOKEN", bob.csrf)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        json.writeValueAsString(
                                                                Map.of(
                                                                        "amountCents",
                                                                        4000,
                                                                        "date",
                                                                        "2026-11-18",
                                                                        "note",
                                                                        "Rimborso concorrente"))))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            var first = workers.submit(operation);
            var second = workers.submit(operation);
            gate.countDown();
            var statuses =
                    new ArrayList<>(
                            List.of(
                                    first.get(15, TimeUnit.SECONDS),
                                    second.get(15, TimeUnit.SECONDS)));
            Collections.sort(statuses);
            assertEquals(List.of(201, 409), statuses);
        }
        assertEquals(-1000, sharedBalance(bob, connection).get("balanceCents").asLong());
        assertEquals(4000, personalSummary(bob, MONTH).get("sharedPaidCents").asLong());
    }
}
