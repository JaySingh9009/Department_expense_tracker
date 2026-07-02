package com.expense.demo.repository;

import com.expense.demo.entity.DepartmentBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DepartmentBudgetRepository extends JpaRepository<DepartmentBudget, Long> {

    Optional<DepartmentBudget> findByDepartmentAndMonthAndYear(String department, Integer month, Integer year);

    @Query("SELECT b FROM DepartmentBudget b WHERE " +
           "(:department IS NULL OR LOWER(b.department) = LOWER(:department)) AND " +
           "(:month IS NULL OR b.month = :month) AND " +
           "(:year IS NULL OR b.year = :year)")
    List<DepartmentBudget> findByFilters(
            @Param("department") String department,
            @Param("month") Integer month,
            @Param("year") Integer year
    );
}
