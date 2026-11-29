package com.mouramateus.financial.finance_api.dto;

import java.math.BigDecimal;

/**
 * totalLent/totalReturned/totalPending/pendingCount cobrem só o dinheiro que
 * emprestei (a receber); totalBorrowed/totalPaid/totalOwed/owedCount cobrem o
 * que peguei emprestado (a pagar).
 */
public record LoanSummaryResponse(
        BigDecimal totalLent,
        BigDecimal totalReturned,
        BigDecimal totalPending,
        long pendingCount,
        BigDecimal totalBorrowed,
        BigDecimal totalPaid,
        BigDecimal totalOwed,
        long owedCount
) {}
