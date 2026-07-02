package com.expense.demo.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MonthlyFinanceSummaryResponse {
    private String department;
    private Integer month;
    private Integer year;
    private BigDecimal budgetAmount;
    private Boolean budgetExists;
    private BigDecimal totalApprovedAmount;
    private BigDecimal totalPendingAmount;
    private BigDecimal remainingBudget;
    private Long pendingCount;
    private Long approvedCount;
    private Long rejectedCount;
}
