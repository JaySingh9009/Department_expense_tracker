package com.expense.demo.service;

import com.expense.demo.dto.ExpenseClaimRequest;
import com.expense.demo.dto.ExpenseClaimResponse;
import com.expense.demo.dto.MonthlyFinanceSummaryResponse;
import com.expense.demo.dto.ReviewRequest;
import com.expense.demo.entity.DepartmentBudget;
import com.expense.demo.entity.ExpenseClaim;
import com.expense.demo.entity.ExpenseStatus;
import com.expense.demo.exception.BudgetExceededException;
import com.expense.demo.exception.InvalidStatusTransitionException;
import com.expense.demo.exception.ResourceNotFoundException;
import com.expense.demo.repository.DepartmentBudgetRepository;
import com.expense.demo.repository.ExpenseClaimRepository;
import com.expense.demo.specification.ExpenseClaimSpecification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ExpenseClaimService {

    private final ExpenseClaimRepository claimRepository;
    private final DepartmentBudgetRepository budgetRepository;

    @Autowired
    public ExpenseClaimService(ExpenseClaimRepository claimRepository, DepartmentBudgetRepository budgetRepository) {
        this.claimRepository = claimRepository;
        this.budgetRepository = budgetRepository;
    }

    @Transactional
    public ExpenseClaimResponse createClaim(ExpenseClaimRequest request) {
        ExpenseClaim claim = ExpenseClaim.builder()
                .employeeName(request.getEmployeeName())
                .department(request.getDepartment())
                .expenseCategory(request.getExpenseCategory())
                .amount(request.getAmount())
                .expenseDate(request.getExpenseDate())
                .description(request.getDescription())
                .status(ExpenseStatus.PENDING) // Always PENDING on creation
                .build();

        ExpenseClaim saved = claimRepository.save(claim);
        return convertToResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ExpenseClaimResponse> listClaims(
            String department,
            ExpenseStatus status,
            String category,
            Integer month,
            Integer year
    ) {
        Specification<ExpenseClaim> spec = ExpenseClaimSpecification.filterClaims(department, status, category, month, year);
        List<ExpenseClaim> claims = claimRepository.findAll(spec);
        return claims.stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public ExpenseClaimResponse approveClaim(Long id, ReviewRequest request) {
        ExpenseClaim claim = claimRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expense claim not found with ID: " + id));

        // Enforce state transition rules
        if (claim.getStatus() != ExpenseStatus.PENDING) {
            throw new InvalidStatusTransitionException(String.format(
                    "Only PENDING claims can be approved. Current status: %s", claim.getStatus()
            ));
        }

        LocalDate date = claim.getExpenseDate();
        int month = date.getMonthValue();
        int year = date.getYear();

        // Enforce Budget Control (FR-4)
        Optional<DepartmentBudget> budgetOpt = budgetRepository.findByDepartmentAndMonthAndYear(
                claim.getDepartment(), month, year
        );

        if (budgetOpt.isEmpty()) {
            throw new BudgetExceededException(String.format(
                    "Cannot approve expense. No budget defined for department '%s' in month %d of year %d. Please set a budget first.",
                    claim.getDepartment(), month, year
            ));
        }

        BigDecimal budgetLimit = budgetOpt.get().getBudgetAmount();
        BigDecimal totalApproved = claimRepository.sumExpensesByStatus(
                claim.getDepartment(), month, year, ExpenseStatus.APPROVED
        );

        BigDecimal newTotal = totalApproved.add(claim.getAmount());

        if (newTotal.compareTo(budgetLimit) > 0) {
            throw new BudgetExceededException(String.format(
                    "Budget exceeded for department '%s' in %d/%d. Available Budget: %s, Current Spent: %s, Claim Amount: %s",
                    claim.getDepartment(), month, year, budgetLimit, totalApproved, claim.getAmount()
            ));
        }

        // Finalize state changes
        claim.setStatus(ExpenseStatus.APPROVED);
        claim.setReviewRemark(request.getReviewRemark());

        ExpenseClaim updated = claimRepository.save(claim);
        return convertToResponse(updated);
    }

    @Transactional
    public ExpenseClaimResponse rejectClaim(Long id, ReviewRequest request) {
        ExpenseClaim claim = claimRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expense claim not found with ID: " + id));

        // Enforce state transition rules
        if (claim.getStatus() != ExpenseStatus.PENDING) {
            throw new InvalidStatusTransitionException(String.format(
                    "Only PENDING claims can be rejected. Current status: %s", claim.getStatus()
            ));
        }

        claim.setStatus(ExpenseStatus.REJECTED);
        claim.setReviewRemark(request.getReviewRemark());

        ExpenseClaim updated = claimRepository.save(claim);
        return convertToResponse(updated);
    }

    @Transactional(readOnly = true)
    public MonthlyFinanceSummaryResponse getMonthlySummary(String department, int month, int year) {
        Optional<DepartmentBudget> budgetOpt = budgetRepository.findByDepartmentAndMonthAndYear(department, month, year);

        BigDecimal totalApproved = claimRepository.sumExpensesByStatus(department, month, year, ExpenseStatus.APPROVED);
        BigDecimal totalPending = claimRepository.sumExpensesByStatus(department, month, year, ExpenseStatus.PENDING);

        long pendingCount = claimRepository.countExpensesByStatus(department, month, year, ExpenseStatus.PENDING);
        long approvedCount = claimRepository.countExpensesByStatus(department, month, year, ExpenseStatus.APPROVED);
        long rejectedCount = claimRepository.countExpensesByStatus(department, month, year, ExpenseStatus.REJECTED);

        BigDecimal budgetAmount;
        boolean budgetExists;
        BigDecimal remainingBudget;

        if (budgetOpt.isPresent()) {
            budgetAmount = budgetOpt.get().getBudgetAmount();
            budgetExists = true;
            remainingBudget = budgetAmount.subtract(totalApproved);
        } else {
            // Graceful handling (FR-6)
            budgetAmount = BigDecimal.ZERO;
            budgetExists = false;
            remainingBudget = BigDecimal.ZERO;
        }

        return MonthlyFinanceSummaryResponse.builder()
                .department(department)
                .month(month)
                .year(year)
                .budgetAmount(budgetAmount)
                .budgetExists(budgetExists)
                .totalApprovedAmount(totalApproved)
                .totalPendingAmount(totalPending)
                .remainingBudget(remainingBudget)
                .pendingCount(pendingCount)
                .approvedCount(approvedCount)
                .rejectedCount(rejectedCount)
                .build();
    }

    private ExpenseClaimResponse convertToResponse(ExpenseClaim claim) {
        return ExpenseClaimResponse.builder()
                .id(claim.getId())
                .employeeName(claim.getEmployeeName())
                .department(claim.getDepartment())
                .expenseCategory(claim.getExpenseCategory())
                .amount(claim.getAmount())
                .expenseDate(claim.getExpenseDate())
                .description(claim.getDescription())
                .status(claim.getStatus())
                .reviewRemark(claim.getReviewRemark())
                .createdAt(claim.getCreatedAt())
                .updatedAt(claim.getUpdatedAt())
                .build();
    }
}
