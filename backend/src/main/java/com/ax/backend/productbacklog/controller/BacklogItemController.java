package com.ax.backend.productbacklog.controller;
import com.ax.backend.productbacklog.model.dto.BacklogItemRequest;
import com.ax.backend.productbacklog.model.dto.BacklogItemResponse;
import com.ax.backend.productbacklog.service.BacklogItemService;
import com.ax.backend.auth.model.entity.User;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;

@RestController
@RequestMapping("/backlog")
@RequiredArgsConstructor // Lombok will generate a constructor with required arguments (final fields)
public class BacklogItemController {
    private final BacklogItemService service;

    @GetMapping
    public ResponseEntity<List<BacklogItemResponse>> getBacklog() {
        return ResponseEntity.ok(service.getAllBacklogItems());
    }

    @GetMapping("/{id}")
    public ResponseEntity<BacklogItemResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getBacklogItem(id));
    }


    @PreAuthorize("hasAnyRole('DEVELOPER', 'CUSTOMER')")
    @PostMapping
    public ResponseEntity<BacklogItemResponse> createItem(
            @RequestBody @Valid BacklogItemRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createBacklogItem(request, currentUser));
    }

    @PreAuthorize("hasAnyRole('DEVELOPER', 'CUSTOMER')")
    @PatchMapping("/{id}")
    public ResponseEntity<BacklogItemResponse> updateBacklogItem(
            @PathVariable Long id,
            @RequestBody BacklogItemRequest request,
            @AuthenticationPrincipal User currentUser
    ) {
        return ResponseEntity.ok(service.updateBacklogItem(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItem(@PathVariable Long id) {
        service.deleteBacklogItem(id);
        return ResponseEntity.noContent().build();
    }
}
