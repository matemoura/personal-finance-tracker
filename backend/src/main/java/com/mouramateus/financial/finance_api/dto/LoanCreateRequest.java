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
        Long transactionId,   // opcional, só BORROWED: transação de despesa (não combina com billId)
        Long cardId,          // opcional, só BORROWED: cartão da fatura que o empréstimo ajudou a pagar
        Integer invoiceYear,  // com cardId: ano da fatura
        Integer invoiceMonth  // com cardId: mês da fatura (1-12)
) {
    /** Sem vínculo a fatura de cartão. */
    public LoanCreateRequest(String personName, String description, BigDecimal amount, LocalDate dateLent,
                             LocalDate expectedReturnDate, LoanType type, Long billId, Long transactionId) {
        this(personName, description, amount, dateLent, expectedReturnDate, type, billId, transactionId,
                null, null, null);
    }
}
