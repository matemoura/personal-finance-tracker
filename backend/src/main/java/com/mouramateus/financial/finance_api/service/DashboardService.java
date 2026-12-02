package com.mouramateus.financial.finance_api.service;

import com.mouramateus.financial.finance_api.dto.DashboardSummaryResponse;
import com.mouramateus.financial.finance_api.dto.ExpensesByCategoryResponse;
import com.mouramateus.financial.finance_api.entity.Card;
import com.mouramateus.financial.finance_api.entity.CardInvoicePayment;
import com.mouramateus.financial.finance_api.entity.CategoryType;
import com.mouramateus.financial.finance_api.entity.Transaction;
import com.mouramateus.financial.finance_api.entity.User;
import com.mouramateus.financial.finance_api.entity.Loan;
import com.mouramateus.financial.finance_api.entity.LoanRepayment;
import com.mouramateus.financial.finance_api.entity.LoanType;
import com.mouramateus.financial.finance_api.repository.CardInvoicePaymentRepository;
import com.mouramateus.financial.finance_api.repository.LoanRepository;
import com.mouramateus.financial.finance_api.repository.TransactionRepository;
import com.mouramateus.financial.finance_api.repository.UserRepository;
import com.mouramateus.financial.finance_api.util.CardBilling;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final CardInvoicePaymentRepository cardInvoicePaymentRepository;
    private final LoanRepository loanRepository;

    public DashboardService(
            TransactionRepository transactionRepository,
            UserRepository userRepository,
            CardInvoicePaymentRepository cardInvoicePaymentRepository,
            LoanRepository loanRepository
    ) {
        this.loanRepository = loanRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.cardInvoicePaymentRepository = cardInvoicePaymentRepository;
    }

    public DashboardSummaryResponse getSummary(int year, int month) {

        String email = SecurityContextHolder.getContext().getAuthentication().getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow();

        YearMonth target = YearMonth.of(year, month);
        List<Transaction> periodTransactions = transactionsForPeriod(user, target);

        BigDecimal income = sumWhere(periodTransactions, t -> t.getType() == CategoryType.INCOME);
        BigDecimal expense = sumWhere(periodTransactions, t -> t.getType() == CategoryType.EXPENSE);

        BigDecimal accumulatedBalance = calculateCashBalance(user, target.atEndOfMonth());
        PendingInvoices pending = pendingInvoices(user, target);

        return new DashboardSummaryResponse(income, expense, accumulatedBalance, pending.month(), pending.untilMonth());
    }

    private record PendingInvoices(BigDecimal month, BigDecimal untilMonth) {
    }

    /**
     * Quanto das despesas de cartão ainda não saiu do dinheiro, para a tela
     * poder mostrar o saldo de hoje e o saldo "com as faturas pagas".
     *
     * month: compras do mês pedido cuja fatura não tem pagamento nenhum (o
     * estado de agora, mesmo que o pagamento seja de outra data).
     *
     * untilMonth: faturas de todos os meses até o pedido que ainda não tinham
     * sido pagas no fim dele (sem pagamento ou pagas só depois) — exatamente o
     * que o saldo acumulado, que desconta a fatura na data do pagamento, ainda
     * não descontou.
     */
    private PendingInvoices pendingInvoices(User user, YearMonth target) {
        List<Transaction> cardExpenses = transactionRepository.findByUserAndCardIsNotNull(user).stream()
                .filter(t -> t.getType() == CategoryType.EXPENSE)
                .toList();

        if (cardExpenses.isEmpty()) {
            return new PendingInvoices(BigDecimal.ZERO, BigDecimal.ZERO);
        }

        List<Card> cards = cardExpenses.stream().map(Transaction::getCard).distinct().toList();

        // fatura (cartão + mês) -> data do pagamento mais antiga
        Map<String, LocalDate> paidOn = new HashMap<>();
        for (CardInvoicePayment payment : cardInvoicePaymentRepository.findByCardIn(cards)) {
            String key = payment.getCard().getId() + "-" + YearMonth.of(payment.getYear(), payment.getMonth());
            paidOn.merge(key, payment.getPaidDate(), (a, b) -> a.isBefore(b) ? a : b);
        }

        LocalDate end = target.atEndOfMonth();
        BigDecimal month = BigDecimal.ZERO;
        BigDecimal untilMonth = BigDecimal.ZERO;

        for (Transaction t : cardExpenses) {
            YearMonth period = CardBilling.periodOf(t);
            LocalDate paid = paidOn.get(t.getCard().getId() + "-" + period);

            if (period.equals(target) && paid == null) {
                month = month.add(t.getAmount());
            }
            if (!period.isAfter(target) && (paid == null || paid.isAfter(end))) {
                untilMonth = untilMonth.add(t.getAmount());
            }
        }

        return new PendingInvoices(month, untilMonth);
    }

    // Uma parcela pode ter a mesma data real de qualquer parcela anterior mas
    // cair numa fatura vários meses à frente (invoice_year/invoice_month),
    // então não dá pra restringir a busca a uma janela de datas próxima do
    // mês pedido — precisa checar CardBilling.periodOf em todas as
    // transações do usuário. A data da transação nunca é alterada; só o
    // agrupamento por mês usa esse período.
    private List<Transaction> transactionsForPeriod(User user, YearMonth target) {
        return transactionRepository.findByUser(user).stream()
                .filter(t -> CardBilling.periodOf(t).equals(target))
                .toList();
    }

    /**
     * Regime de caixa: uma despesa em cartão só sai do saldo quando a fatura
     * correspondente é marcada como paga (usando a data do pagamento), em vez
     * de na data da compra. Despesas fora de cartão continuam descontando na hora.
     */
    private BigDecimal calculateCashBalance(User user, LocalDate end) {
        List<Transaction> transactions = transactionRepository.findByUserAndDateLessThanEqual(user, end);

        BigDecimal income = sumWhere(transactions, t -> t.getType() == CategoryType.INCOME);
        BigDecimal cashExpenses = sumWhere(transactions,
                t -> t.getType() == CategoryType.EXPENSE && t.getCard() == null);

        List<Transaction> cardExpenses = transactionRepository.findByUserAndCardIsNotNull(user).stream()
                .filter(t -> t.getType() == CategoryType.EXPENSE)
                .toList();

        Map<String, BigDecimal> totalsByCardMonth = cardExpenses.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getCard().getId() + "-" + CardBilling.periodOf(t),
                        Collectors.reducing(BigDecimal.ZERO, Transaction::getAmount, BigDecimal::add)
                ));

        List<Card> cards = cardExpenses.stream().map(Transaction::getCard).distinct().toList();

        BigDecimal paidInvoices = cardInvoicePaymentRepository.findByCardIn(cards).stream()
                .filter(p -> !p.getPaidDate().isAfter(end))
                .map(p -> totalsByCardMonth.getOrDefault(
                        p.getCard().getId() + "-" + YearMonth.of(p.getYear(), p.getMonth()), BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return income.subtract(cashExpenses).subtract(paidInvoices).add(loanBalanceImpact(user, end));
    }

    /**
     * Empréstimos novos (affectsBalance) tiram o valor do saldo na data em que
     * foi emprestado e devolvem cada recebimento na data dele. Se o dinheiro foi
     * pego emprestado (BORROWED) é o inverso: o valor entra no saldo quando foi
     * recebido e sai a cada pagamento. Os antigos ficam de fora porque já foram
     * lançados à mão como transações.
     */
    private BigDecimal loanBalanceImpact(User user, LocalDate end) {
        BigDecimal impact = BigDecimal.ZERO;

        for (Loan loan : loanRepository.findByUserOrderByDateLentDesc(user)) {
            if (!loan.isAffectsBalance()) {
                continue;
            }
            // +1 quando o dinheiro entrou na minha conta, -1 quando saiu
            int sign = loan.getType() == LoanType.BORROWED ? 1 : -1;

            if (!loan.getDateLent().isAfter(end)) {
                impact = impact.add(loan.getAmount().multiply(BigDecimal.valueOf(sign)));
            }
            for (LoanRepayment repayment : loan.getRepayments()) {
                if (!repayment.getDate().isAfter(end)) {
                    impact = impact.add(repayment.getAmount().multiply(BigDecimal.valueOf(-sign)));
                }
            }
        }

        return impact;
    }

    private BigDecimal sumWhere(List<Transaction> transactions, Predicate<Transaction> filter) {
        return transactions.stream()
                .filter(filter)
                .map(Transaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public List<ExpensesByCategoryResponse> getExpensesByCategory(int year, int month) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow();

        YearMonth target = YearMonth.of(year, month);

        Map<String, BigDecimal> totalsByCategory = transactionsForPeriod(user, target).stream()
                .filter(t -> t.getType() == CategoryType.EXPENSE)
                .collect(Collectors.groupingBy(
                        t -> t.getCategory().getName(),
                        Collectors.reducing(BigDecimal.ZERO, Transaction::getAmount, BigDecimal::add)
                ));

        return totalsByCategory.entrySet().stream()
                .map(e -> new ExpensesByCategoryResponse(e.getKey(), e.getValue()))
                .toList();
    }
}
