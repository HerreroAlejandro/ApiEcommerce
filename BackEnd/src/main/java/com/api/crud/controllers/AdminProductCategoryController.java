package com.api.crud.controllers;

import com.api.crud.DTO.ProductCategoryCreateRequestDTO;
import com.api.crud.DTO.ProductCategoryResponseDTO;
import com.api.crud.DTO.ProductCategoryStatusRequestDTO;
import com.api.crud.services.ProductCategoryService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/categories")
public class AdminProductCategoryController {

    private final ProductCategoryService categories;

    public AdminProductCategoryController(ProductCategoryService categories) {
        this.categories = categories;
    }

    @GetMapping
    public ResponseEntity<List<ProductCategoryResponseDTO>> getCategories() {
        return ResponseEntity.ok(categories.getAllCategories());
    }

    @PostMapping
    public ResponseEntity<ProductCategoryResponseDTO> createCategory(
            @Valid @RequestBody ProductCategoryCreateRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(categories.create(request));
    }

    @PatchMapping("/{id}/active")
    public ResponseEntity<ProductCategoryResponseDTO> setCategoryActive(
            @PathVariable @Positive Long id,
            @Valid @RequestBody ProductCategoryStatusRequestDTO request) {
        return ResponseEntity.ok(categories.setActive(id, request.getActive()));
    }
}
