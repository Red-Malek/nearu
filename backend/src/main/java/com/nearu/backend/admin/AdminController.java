package com.nearu.backend.admin;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nearu.backend.admin.AdminService.AdminCategory;
import com.nearu.backend.admin.AdminService.AdminReview;

/**
 * US17 endpoints. SecurityConfig reserves /api/admin/** to the ADMIN role:
 * a customer or a provider gets 403 "Votre compte n'a pas accès à cette fonctionnalité."
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    public record CreateCategoryRequest(String name) {
    }

    /** Both fields are optional: send only what changes. */
    public record UpdateCategoryRequest(String name, Boolean active) {
    }

    public record ReviewVisibilityRequest(boolean hidden) {
    }

    private final AdminService service;

    public AdminController(AdminService service) {
        this.service = service;
    }

    @GetMapping("/categories")
    public List<AdminCategory> categories() {
        return service.listCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCategory createCategory(@AuthenticationPrincipal Jwt jwt, @RequestBody CreateCategoryRequest body) {
        return service.createCategory(UUID.fromString(jwt.getSubject()), body.name());
    }

    @PatchMapping("/categories/{id}")
    public AdminCategory updateCategory(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody UpdateCategoryRequest body) {
        return service.updateCategory(UUID.fromString(jwt.getSubject()), id, body.name(), body.active());
    }

    @GetMapping("/reviews")
    public List<AdminReview> reviews() {
        return service.listReviews();
    }

    @PatchMapping("/reviews/{id}/visibility")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setReviewVisibility(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody ReviewVisibilityRequest body) {
        service.setReviewHidden(UUID.fromString(jwt.getSubject()), id, body.hidden());
    }
}
