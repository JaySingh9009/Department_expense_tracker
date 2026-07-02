package com.expense.demo.service;

import com.expense.demo.dto.*;
import com.expense.demo.entity.ExpenseClaim;
import com.expense.demo.entity.ExpenseStatus;
import com.expense.demo.exception.BudgetExceededException;
import com.expense.demo.exception.DuplicateResourceException;
import com.expense.demo.exception.InvalidStatusTransitionException;
import com.expense.demo.repository.DepartmentBudgetRepository;
import com.expense.demo.repository.ExpenseClaimRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class ExpenseClaimServiceTests {

    @Autowired
    private ExpenseClaimService claimService;

    @Autowired
    private DepartmentBudgetService budgetService;

    @Autowired
    private ExpenseClaimRepository claimRepository;

    @Autowired
    private DepartmentBudgetRepository budgetRepository;

    @BeforeEach
    void setUp() {
        claimRepository.deleteAll();
        budgetRepository.deleteAll();
    }

    @Test
    void testCreateClaim_ShouldForcePending() {
        ExpenseClaimRequest request = new ExpenseClaimRequest(
                "John Doe", "Engineering", "Travel",
                BigDecimal.valueOf(150.00), LocalDate.of(2026, 6, 15), "Travel to client site"
        );
        ExpenseClaimResponse response = claimService.createClaim(request);

        assertNotNull(response.getId());
        assertEquals("John Doe", response.getEmployeeName());
        assertEquals(ExpenseStatus.PENDING, response.getStatus());
        assertEquals(0, response.getAmount().compareTo(BigDecimal.valueOf(150.00)));
    }

    @Test
    void testCreateBudget_ShouldPreventDuplicates() {
        DepartmentBudgetRequest request1 = new DepartmentBudgetRequest("HR", 6, 2026, BigDecimal.valueOf(1000.00));
        budgetService.createBudget(request1);

        DepartmentBudgetRequest request2 = new DepartmentBudgetRequest("HR", 6, 2026, BigDecimal.valueOf(1500.00));
        assertThrows(DuplicateResourceException.class, () -> budgetService.createBudget(request2));
    }

    @Test
    void testApproveClaim_WithinBudget_ShouldSucceed() {
        // Create budget
        budgetService.createBudget(new DepartmentBudgetRequest("Engineering", 6, 2026, BigDecimal.valueOf(1000.00)));

        // Create claim
        ExpenseClaimResponse claim = claimService.createClaim(new ExpenseClaimRequest(
                "John", "Engineering", "Software",
                BigDecimal.valueOf(400.00), LocalDate.of(2026, 6, 10), "IDE License"
        ));

        // Approve
        ReviewRequest reviewRequest = new ReviewRequest("Approved by manager");
        ExpenseClaimResponse approvedClaim = claimService.approveClaim(claim.getId(), reviewRequest);

        assertEquals(ExpenseStatus.APPROVED, approvedClaim.getStatus());
        assertEquals("Approved by manager", approvedClaim.getReviewRemark());
    }

    @Test
    void testApproveClaim_NoBudget_ShouldFail() {
        // Create claim for Engineering, but NO budget exists
        ExpenseClaimResponse claim = claimService.createClaim(new ExpenseClaimRequest(
                "John", "Engineering", "Software",
                BigDecimal.valueOf(400.00), LocalDate.of(2026, 6, 10), "IDE License"
        ));

        ReviewRequest reviewRequest = new ReviewRequest("Approve");
        BudgetExceededException ex = assertThrows(BudgetExceededException.class,
                () -> claimService.approveClaim(claim.getId(), reviewRequest));
        assertTrue(ex.getMessage().contains("No budget defined"));
    }

    @Test
    void testApproveClaim_ExceedBudget_ShouldFail() {
        // Budget = 500
        budgetService.createBudget(new DepartmentBudgetRequest("Engineering", 6, 2026, BigDecimal.valueOf(500.00)));

        // Claim 1 = 300
        ExpenseClaimResponse claim1 = claimService.createClaim(new ExpenseClaimRequest(
                "John", "Engineering", "Software",
                BigDecimal.valueOf(300.00), LocalDate.of(2026, 6, 10), "IDE License"
        ));

        // Claim 2 = 250
        ExpenseClaimResponse claim2 = claimService.createClaim(new ExpenseClaimRequest(
                "Alice", "Engineering", "Hardware",
                BigDecimal.valueOf(250.00), LocalDate.of(2026, 6, 12), "Monitor"
        ));

        ReviewRequest reviewRequest = new ReviewRequest("Approve");
        claimService.approveClaim(claim1.getId(), reviewRequest);

        // Approving claim2 should exceed budget (300 + 250 = 550 > 500)
        BudgetExceededException ex = assertThrows(BudgetExceededException.class,
                () -> claimService.approveClaim(claim2.getId(), reviewRequest));
        assertTrue(ex.getMessage().contains("Budget exceeded"));
    }

    @Test
    void testFinalizedClaim_StatusTransition_ShouldFail() {
        budgetService.createBudget(new DepartmentBudgetRequest("HR", 6, 2026, BigDecimal.valueOf(1000.00)));

        ExpenseClaimResponse claim = claimService.createClaim(new ExpenseClaimRequest(
                "John", "HR", "Office",
                BigDecimal.valueOf(100.00), LocalDate.of(2026, 6, 10), "Supplies"
        ));

        ReviewRequest review = new ReviewRequest("Review remark");
        claimService.approveClaim(claim.getId(), review);

        // Try to reject already approved claim
        assertThrows(InvalidStatusTransitionException.class,
                () -> claimService.rejectClaim(claim.getId(), review));
    }

    @Test
    void testMonthlyFinanceSummary() {
        budgetService.createBudget(new DepartmentBudgetRequest("Sales", 6, 2026, BigDecimal.valueOf(1000.00)));

        // Approved
        ExpenseClaimResponse claim1 = claimService.createClaim(new ExpenseClaimRequest(
                "John", "Sales", "Travel",
                BigDecimal.valueOf(200.00), LocalDate.of(2026, 6, 10), "Hotel"
        ));
        claimService.approveClaim(claim1.getId(), new ReviewRequest("Ok"));

        // Pending
        claimService.createClaim(new ExpenseClaimRequest(
                "Alice", "Sales", "Travel",
                BigDecimal.valueOf(150.00), LocalDate.of(2026, 6, 12), "Flight"
        ));

        // Rejected
        ExpenseClaimResponse claim3 = claimService.createClaim(new ExpenseClaimRequest(
                "Bob", "Sales", "Meals",
                BigDecimal.valueOf(50.00), LocalDate.of(2026, 6, 15), "Dinner"
        ));
        claimService.rejectClaim(claim3.getId(), new ReviewRequest("No dinner reimbursed"));

        MonthlyFinanceSummaryResponse summary = claimService.getMonthlySummary("Sales", 6, 2026);

        assertEquals("Sales", summary.getDepartment());
        assertEquals(0, summary.getBudgetAmount().compareTo(BigDecimal.valueOf(1000.00)));
        assertEquals(0, summary.getTotalApprovedAmount().compareTo(BigDecimal.valueOf(200.00)));
        assertEquals(0, summary.getTotalPendingAmount().compareTo(BigDecimal.valueOf(150.00)));
        assertEquals(0, summary.getRemainingBudget().compareTo(BigDecimal.valueOf(800.00)));
        assertEquals(1L, summary.getPendingCount());
        assertEquals(1L, summary.getApprovedCount());
        assertEquals(1L, summary.getRejectedCount());
    }
}
