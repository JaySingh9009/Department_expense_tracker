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
public class DepartmentBudgetResponse {
    private Long id;
    private String department;
    private Integer month;
    private Integer year;
    private BigDecimal budgetAmount;
}
