package com.mouramateus.financial.finance_api.dto;

import java.math.BigDecimal;

public record CardInvoiceResponse(
        int year,
        int month,
        BigDecimal total,
        BigDecimal borrowedAmount, // quanto da fatura veio de empréstimos vinculados (0 se nenhum)
        String borrowedFrom        // de quem foi emprestado, separado por vírgula (null se nenhum)
) {}
