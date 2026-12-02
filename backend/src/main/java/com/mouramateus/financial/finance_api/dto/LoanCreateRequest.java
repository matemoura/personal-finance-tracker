package com.mouramateus.financial.finance_api.dto;

import com.mouramateus.financial.finance_api.entity.LoanType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanCreateRequest(
        @NotBlank String personName,
        String description,
        @NotNull @Positive BigDecimal amount,
        @NotNull LocalDate dateLent,
        LocalDate expectedReturnDate,
        LoanType type,        // opcional: sem valor, assume LENT (emprestei)
        Long billId,          // opcional, só BORROWED: conta a pagar que o empréstimo ajudou a pagar
        Long transactionId    // opcional, só BORROWED: transação de despesa (não combina com billId)
) {}
