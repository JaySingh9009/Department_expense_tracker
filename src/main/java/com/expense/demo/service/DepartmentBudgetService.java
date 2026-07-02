package com.expense.demo.service;

import com.expense.demo.dto.DepartmentBudgetRequest;
import com.expense.demo.dto.DepartmentBudgetResponse;
import com.expense.demo.entity.DepartmentBudget;
import com.expense.demo.exception.DuplicateResourceException;
import com.expense.demo.exception.ResourceNotFoundException;
import com.expense.demo.repository.DepartmentBudgetRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class DepartmentBudgetService {

    private final DepartmentBudgetRepository budgetRepository;

    @Autowired
    public DepartmentBudgetService(DepartmentBudgetRepository budgetRepository) {
        this.budgetRepository = budgetRepository;
    }

    @Transactional
    public DepartmentBudgetResponse createBudget(DepartmentBudgetRequest request) {
        // Enforce uniqueness check at application layer
        Optional<DepartmentBudget> existing = budgetRepository.findByDepartmentAndMonthAndYear(
                request.getDepartment(),
                request.getMonth(),
                request.getYear()
        );
        if (existing.isPresent()) {
            throw new DuplicateResourceException(String.format(
                    "Budget already exists for department '%s' in month %d of year %d",
                    request.getDepartment(), request.getMonth(), request.getYear()
            ));
        }

        DepartmentBudget budget = DepartmentBudget.builder()
                .department(request.getDepartment())
                .month(request.getMonth())
                .year(request.getYear())
                .budgetAmount(request.getBudgetAmount())
                .build();

        DepartmentBudget saved = budgetRepository.save(budget);
        return convertToResponse(saved);
    }

    @Transactional
    public DepartmentBudgetResponse updateBudget(Long id, DepartmentBudgetRequest request) {
        DepartmentBudget budget = budgetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Budget not found with ID: " + id));

        // Enforce uniqueness check for the updated department, month, and year
        Optional<DepartmentBudget> existing = budgetRepository.findByDepartmentAndMonthAndYear(
                request.getDepartment(),
                request.getMonth(),
                request.getYear()
        );
        if (existing.isPresent() && !existing.get().getId().equals(id)) {
            throw new DuplicateResourceException(String.format(
                    "Cannot update budget. Another budget already exists for department '%s' in month %d of year %d",
                    request.getDepartment(), request.getMonth(), request.getYear()
            ));
        }

        budget.setDepartment(request.getDepartment());
        budget.setMonth(request.getMonth());
        budget.setYear(request.getYear());
        budget.setBudgetAmount(request.getBudgetAmount());

        DepartmentBudget updated = budgetRepository.save(budget);
        return convertToResponse(updated);
    }

    @Transactional(readOnly = true)
    public List<DepartmentBudgetResponse> listBudgets(String department, Integer month, Integer year) {
        List<DepartmentBudget> budgets = budgetRepository.findByFilters(department, month, year);
        return budgets.stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    private DepartmentBudgetResponse convertToResponse(DepartmentBudget budget) {
        return DepartmentBudgetResponse.builder()
                .id(budget.getId())
                .department(budget.getDepartment())
                .month(budget.getMonth())
                .year(budget.getYear())
                .budgetAmount(budget.getBudgetAmount())
                .build();
    }
}
