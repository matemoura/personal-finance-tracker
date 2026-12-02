package com.mouramateus.financial.finance_api.dto;

import java.math.BigDecimal;

public class DashboardSummaryResponse {

    private BigDecimal totalIncome;
    private BigDecimal totalExpenses;
    private BigDecimal balance;
    private BigDecimal pendingInvoicesMonth;
    private BigDecimal pendingInvoicesTotal;

    /**
     * @param pendingInvoicesMonth compras de cartão deste mês cuja fatura ainda não foi paga
     *                             (já estão em totalExpenses, mas ainda não saíram do dinheiro)
     * @param pendingInvoicesTotal faturas em aberto de todos os meses até este (inclusive),
     *                             ainda não descontadas do saldo acumulado
     */
    public DashboardSummaryResponse(
            BigDecimal totalIncome,
            BigDecimal totalExpenses,
            BigDecimal balance,
            BigDecimal pendingInvoicesMonth,
            BigDecimal pendingInvoicesTotal
    ) {
        this.totalIncome = totalIncome;
        this.totalExpenses = totalExpenses;
        this.balance = balance;
        this.pendingInvoicesMonth = pendingInvoicesMonth;
        this.pendingInvoicesTotal = pendingInvoicesTotal;
    }

    public BigDecimal getTotalIncome() {
        return totalIncome;
    }

    public BigDecimal getTotalExpenses() {
        return totalExpenses;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getPendingInvoicesMonth() {
        return pendingInvoicesMonth;
    }

    public BigDecimal getPendingInvoicesTotal() {
        return pendingInvoicesTotal;
    }
}
