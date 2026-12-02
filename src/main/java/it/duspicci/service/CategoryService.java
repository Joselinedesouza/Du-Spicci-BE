package it.duspicci.service;

import it.duspicci.dto.BudgetDtos.CategoryResponse;
import it.duspicci.dto.CategoryDtos.CategoryRequest;
import it.duspicci.entity.Category;
import it.duspicci.exception.ApiException;
import it.duspicci.repository.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional
public class CategoryService {
    private final UserRepository users;
    private final CategoryRepository categories;
    private final ExpenseRepository expenses;
    private final RecurringChangeRepository changes;
    private final RecurringExpenseRepository recurring;
    private final BudgetRepository budgets;
    private final BudgetDefaultRepository defaults;

    public CategoryService(
            UserRepository users,
            CategoryRepository categories,
            ExpenseRepository expenses,
            RecurringChangeRepository changes,
            RecurringExpenseRepository recurring,
            BudgetRepository budgets,
            BudgetDefaultRepository defaults) {
        this.users = users;
        this.categories = categories;
        this.expenses = expenses;
        this.changes = changes;
        this.recurring = recurring;
        this.budgets = budgets;
        this.defaults = defaults;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(UUID userId) {
        return categories.findByUserIdOrderByDisplayOrderAscIdAsc(userId).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    public void createExample(UUID userId) {
        create(userId, new CategoryRequest("Spesa di esempio", 0L, "#759186", null));
    }

    public CategoryResponse create(UUID userId, CategoryRequest request) {
        lockUser(userId);
        if (request.version() != null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "Non inviare version per una nuova categoria.");
        }
        var category = new Category();
        category.setId(UUID.randomUUID().toString().replace("-", "").substring(0, 28));
        category.setUserId(userId);
        int lastOrder =
                categories.findByUserIdOrderByDisplayOrderAscIdAsc(userId).stream()
                        .mapToInt(Category::getDisplayOrder)
                        .max()
                        .orElse(-1);
        category.setDisplayOrder(lastOrder + 1);
        apply(category, request);
        return CategoryResponse.from(categories.saveAndFlush(category));
    }

    public CategoryResponse update(UUID userId, String id, CategoryRequest request) {
        lockUser(userId);
        var category = ownedCategory(userId, id);
        checkVersion(category, request.version());
        apply(category, request);
        return CategoryResponse.from(categories.saveAndFlush(category));
    }

    public void delete(UUID userId, String id, Long version, String replacementId) {
        lockUser(userId);
        var category = ownedCategory(userId, id);
        checkVersion(category, version);
        boolean hasExpenses = expenses.existsByUserIdAndCategoryId(userId, id);
        boolean hasRules = changes.hasCategory(userId, id);
        if (replacementId != null) {
            ownedCategory(userId, replacementId);
            if (id.equals(replacementId)) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST, "Scegli una categoria diversa come destinazione.");
            }
        } else if (hasExpenses || hasRules) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Questa categoria è usata in spese o ricorrenze. Scegli una categoria a cui"
                        + " trasferirle.");
        }

        // Conserviamo tutti i movimenti e le regole, cambiando soltanto la loro categoria.
        if (replacementId != null) {
            expenses.moveCategory(userId, id, replacementId);
            recurring.markCategoryChanged(userId, id, java.time.Instant.now());
            changes.moveCategory(userId, id, replacementId);
        }
        for (var budget : budgets.findByUserId(userId)) {
            moveLimit(budget.getLimits(), id, replacementId);
        }
        for (var budget : defaults.findByUserId(userId)) {
            moveLimit(budget.getLimits(), id, replacementId);
        }
        budgets.flush();
        defaults.flush();
        categories.delete(category);
        categories.flush();
    }

    private void moveLimit(Map<String, Long> limits, String id, String replacementId) {
        Long oldLimit = limits.remove(id);
        if (oldLimit == null || replacementId == null) return;
        long combined = oldLimit + limits.getOrDefault(replacementId, 0L);
        if (combined > 100000000000L) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "La somma dei limiti supera l'importo consentito. Riduci i limiti prima del"
                        + " trasferimento.");
        }
        limits.put(replacementId, combined);
    }

    private void apply(Category category, CategoryRequest request) {
        String name = request.name().trim();
        String normalized = name.toLowerCase(Locale.ROOT);
        if (categories.existsByUserIdAndNormalizedNameAndIdNot(
                category.getUserId(), normalized, category.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "Hai già una categoria con questo nome.");
        }
        category.setName(name);
        category.setNormalizedName(normalized);
        category.setDefaultLimitCents(request.defaultLimitCents());
        category.setColor(request.color().toLowerCase(Locale.ROOT));
    }

    private Category ownedCategory(UUID userId, String id) {
        return categories
                .findByIdAndUserId(id, userId)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.NOT_FOUND, "Categoria non trovata."));
    }

    private void checkVersion(Category category, Long version) {
        if (version == null || !version.equals(category.getVersion())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "La categoria è cambiata. Ricarica i dati e riprova.");
        }
    }

    private void lockUser(UUID userId) {
        users.findForUpdate(userId)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessione non valida."));
    }
}
