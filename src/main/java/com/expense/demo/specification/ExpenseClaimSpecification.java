package com.expense.demo.specification;

import com.expense.demo.entity.ExpenseClaim;
import com.expense.demo.entity.ExpenseStatus;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;

public class ExpenseClaimSpecification {

    public static Specification<ExpenseClaim> filterClaims(
            String department,
            ExpenseStatus status,
            String category,
            Integer month,
            Integer year
    ) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (department != null && !department.trim().isEmpty()) {
                predicates.add(builder.equal(builder.lower(root.get("department")), department.trim().toLowerCase()));
            }

            if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }

            if (category != null && !category.trim().isEmpty()) {
                predicates.add(builder.equal(builder.lower(root.get("expenseCategory")), category.trim().toLowerCase()));
            }

            if (month != null) {
                predicates.add(builder.equal(builder.function("MONTH", Integer.class, root.get("expenseDate")), month));
            }

            if (year != null) {
                predicates.add(builder.equal(builder.function("YEAR", Integer.class, root.get("expenseDate")), year));
            }

            return builder.and(predicates.toArray(new Predicate[0]));
        };
    }
}
