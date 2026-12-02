package it.duspicci.controller;

import it.duspicci.dto.BudgetDtos.CategoryResponse;
import it.duspicci.dto.CategoryDtos.CategoryRequest;
import it.duspicci.security.SpicciPrincipal;
import it.duspicci.service.CategoryService;

import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {
    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<CategoryResponse> list(@AuthenticationPrincipal SpicciPrincipal user) {
        return service.list(user.getId());
    }

    @PostMapping
    public ResponseEntity<CategoryResponse> create(
            @AuthenticationPrincipal SpicciPrincipal user,
            @Valid @RequestBody CategoryRequest request) {
        var result = service.create(user.getId(), request);
        return ResponseEntity.created(URI.create("/api/categories/" + result.id())).body(result);
    }

    @PutMapping("/{id}")
    public CategoryResponse update(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable String id,
            @Valid @RequestBody CategoryRequest request) {
        return service.update(user.getId(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable String id,
            @RequestParam Long version,
            @RequestParam(required = false) String replacementId) {
        service.delete(user.getId(), id, version, replacementId);
    }
}
