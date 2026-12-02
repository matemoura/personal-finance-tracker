package com.mouramateus.financial.finance_api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record BillResponse(
        Long id,
        String description,
        BigDecimal amount,
        LocalDate dueDate,
        boolean paid,
        LocalDate paidDate,
        String status,
        Long categoryId,
        String categoryName,
        String categoryIcon,
        Long transactionId,
        BigDecimal borrowedAmount, // quanto da conta veio de empréstimos vinculados (0 se nenhum)
        String borrowedFrom        // de quem foi emprestado, separado por vírgula (null se nenhum)
) {}
