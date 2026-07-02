package com.expense.demo.repository;

import com.expense.demo.entity.ExpenseClaim;
import com.expense.demo.entity.ExpenseStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface ExpenseClaimRepository extends JpaRepository<ExpenseClaim, Long>, JpaSpecificationExecutor<ExpenseClaim> {

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM ExpenseClaim e WHERE LOWER(e.department) = LOWER(:department) AND MONTH(e.expenseDate) = :month AND YEAR(e.expenseDate) = :year AND e.status = :status")
    BigDecimal sumExpensesByStatus(
            @Param("department") String department,
            @Param("month") int month,
            @Param("year") int year,
            @Param("status") ExpenseStatus status
    );

    @Query("SELECT COUNT(e) FROM ExpenseClaim e WHERE LOWER(e.department) = LOWER(:department) AND MONTH(e.expenseDate) = :month AND YEAR(e.expenseDate) = :year AND e.status = :status")
    long countExpensesByStatus(
            @Param("department") String department,
            @Param("month") int month,
            @Param("year") int year,
            @Param("status") ExpenseStatus status
    );
}
