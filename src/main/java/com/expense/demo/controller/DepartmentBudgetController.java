package com.expense.demo.controller;

import com.expense.demo.dto.DepartmentBudgetRequest;
import com.expense.demo.dto.DepartmentBudgetResponse;
import com.expense.demo.service.DepartmentBudgetService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/budgets")
public class DepartmentBudgetController {

    private final DepartmentBudgetService budgetService;

    @Autowired
    public DepartmentBudgetController(DepartmentBudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @PostMapping
    public ResponseEntity<DepartmentBudgetResponse> createBudget(@Valid @RequestBody DepartmentBudgetRequest request) {
        DepartmentBudgetResponse response = budgetService.createBudget(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<DepartmentBudgetResponse> updateBudget(
            @PathVariable Long id,
            @Valid @RequestBody DepartmentBudgetRequest request
    ) {
        DepartmentBudgetResponse response = budgetService.updateBudget(id, request);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<DepartmentBudgetResponse>> getBudgets(
            @RequestParam(required = false) String department,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer year
    ) {
        List<DepartmentBudgetResponse> responses = budgetService.listBudgets(department, month, year);
        return ResponseEntity.ok(responses);
    }
}
