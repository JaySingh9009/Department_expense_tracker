package com.expense.demo.controller;

import com.expense.demo.dto.ExpenseClaimRequest;
import com.expense.demo.dto.ExpenseClaimResponse;
import com.expense.demo.dto.MonthlyFinanceSummaryResponse;
import com.expense.demo.dto.ReviewRequest;
import com.expense.demo.entity.ExpenseStatus;
import com.expense.demo.service.ExpenseClaimService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/claims")
public class ExpenseClaimController {

    private final ExpenseClaimService claimService;

    @Autowired
    public ExpenseClaimController(ExpenseClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping
    public ResponseEntity<ExpenseClaimResponse> createClaim(@Valid @RequestBody ExpenseClaimRequest request) {
        ExpenseClaimResponse response = claimService.createClaim(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<ExpenseClaimResponse>> getClaims(
            @RequestParam(required = false) String department,
            @RequestParam(required = false) ExpenseStatus status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year
    ) {
        List<ExpenseClaimResponse> responses = claimService.listClaims(department, status, category, month, year);
        return ResponseEntity.ok(responses);
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<ExpenseClaimResponse> approveClaim(
            @PathVariable Long id,
            @Valid @RequestBody ReviewRequest request
    ) {
        ExpenseClaimResponse response = claimService.approveClaim(id, request);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<ExpenseClaimResponse> rejectClaim(
            @PathVariable Long id,
            @Valid @RequestBody ReviewRequest request
    ) {
        ExpenseClaimResponse response = claimService.rejectClaim(id, request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/summary")
    public ResponseEntity<MonthlyFinanceSummaryResponse> getMonthlySummary(
            @RequestParam String department,
            @RequestParam Integer month,
            @RequestParam Integer year
    ) {
        // Enforce basic query validation directly on endpoint parameters
        if (department == null || department.trim().isEmpty()) {
            throw new IllegalArgumentException("Department name is required");
        }
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("Month must be between 1 and 12");
        }
        if (year < 2000) {
            throw new IllegalArgumentException("Year must be 2000 or later");
        }

        MonthlyFinanceSummaryResponse response = claimService.getMonthlySummary(department, month, year);
        return ResponseEntity.ok(response);
    }
}
