package com.mouramateus.financial.finance_api.service;

import com.mouramateus.financial.finance_api.dto.DashboardSummaryResponse;
import com.mouramateus.financial.finance_api.dto.ExpensesByCategoryResponse;
import com.mouramateus.financial.finance_api.entity.Card;
import com.mouramateus.financial.finance_api.entity.CardInvoicePayment;
import com.mouramateus.financial.finance_api.entity.Category;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CardInvoicePaymentRepository cardInvoicePaymentRepository;

    @Mock
    private LoanRepository loanRepository;

    private DashboardService dashboardService;

    private static final String EMAIL = "owner@test.com";

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(transactionRepository, userRepository, cardInvoicePaymentRepository, loanRepository);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(EMAIL, null)
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getSummary_cashExpenseDiscountsBalanceImmediately() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 7, 31);

        Transaction income = Transaction.builder()
                .type(CategoryType.INCOME).amount(new BigDecimal("1000.00")).date(LocalDate.of(2026, 7, 5)).build();
        Transaction cashExpense = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("400.00")).date(LocalDate.of(2026, 7, 10)).card(null).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner))
                .thenReturn(List.of(income, cashExpense));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end))
                .thenReturn(List.of(income, cashExpense));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of());
        when(cardInvoicePaymentRepository.findByCardIn(List.of())).thenReturn(List.of());

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 7);

        assertThat(summary.getTotalIncome()).isEqualByComparingTo("1000.00");
        assertThat(summary.getTotalExpenses()).isEqualByComparingTo("400.00");
        assertThat(summary.getBalance()).isEqualByComparingTo("600.00");
    }

    @Test
    void getSummary_unpaidCardExpenseDoesNotDiscountBalance() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 7, 31);
        Card nubank = Card.builder().id(5L).user(owner).build();

        Transaction income = Transaction.builder()
                .type(CategoryType.INCOME).amount(new BigDecimal("1000.00")).date(LocalDate.of(2026, 7, 5)).build();
        Transaction cardExpense = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("300.00")).date(LocalDate.of(2026, 7, 10)).card(nubank).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner))
                .thenReturn(List.of(income, cardExpense));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end))
                .thenReturn(List.of(income, cardExpense));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of(cardExpense));
        when(cardInvoicePaymentRepository.findByCardIn(List.of(nubank))).thenReturn(List.of());

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 7);

        assertThat(summary.getTotalExpenses()).isEqualByComparingTo("300.00");
        assertThat(summary.getBalance()).isEqualByComparingTo("1000.00");
        // a compra está nas despesas do mês, mas a fatura em aberto ainda não saiu do dinheiro
        assertThat(summary.getPendingInvoicesMonth()).isEqualByComparingTo("300.00");
        assertThat(summary.getPendingInvoicesTotal()).isEqualByComparingTo("300.00");
    }

    @Test
    void getSummary_pendingInvoicesSeparateThisMonthFromOlderOpenInvoices() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 12, 31);
        Card nubank = Card.builder().id(5L).user(owner).build();
        Card c6 = Card.builder().id(6L).user(owner).build();

        Transaction novemberUnpaid = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("200.00")).date(LocalDate.of(2026, 11, 10)).card(nubank).build();
        Transaction decemberNubank = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("300.00")).date(LocalDate.of(2026, 12, 10)).card(nubank).build();
        Transaction decemberC6Paid = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("500.00")).date(LocalDate.of(2026, 12, 12)).card(c6).build();
        Transaction januaryNubank = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("999.00")).date(LocalDate.of(2027, 1, 5)).card(nubank).build();
        CardInvoicePayment c6Paid = CardInvoicePayment.builder()
                .card(c6).year(2026).month(12).paidDate(LocalDate.of(2026, 12, 20)).build();

        List<Transaction> all = List.of(novemberUnpaid, decemberNubank, decemberC6Paid, januaryNubank);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner)).thenReturn(all);
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end))
                .thenReturn(List.of(novemberUnpaid, decemberNubank, decemberC6Paid));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(all);
        when(cardInvoicePaymentRepository.findByCardIn(List.of(nubank, c6))).thenReturn(List.of(c6Paid));

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 12);

        // só a fatura de dezembro da Nubank está em aberto neste mês (a do C6 foi paga)
        assertThat(summary.getPendingInvoicesMonth()).isEqualByComparingTo("300.00");
        // até dezembro: a de novembro (200) + a de dezembro da Nubank (300); janeiro fica de fora
        assertThat(summary.getPendingInvoicesTotal()).isEqualByComparingTo("500.00");
        // o saldo acumulado já descontou o C6 (pago em 20/12) e nenhuma das em aberto
        assertThat(summary.getBalance()).isEqualByComparingTo("-500.00");
    }

    @Test
    void getSummary_invoicePaidAfterTheViewedMonthStillCountsAsPendingThen() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 7, 31);
        Card nubank = Card.builder().id(5L).user(owner).build();

        Transaction cardExpense = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("300.00")).date(LocalDate.of(2026, 7, 10)).card(nubank).build();
        // paga em agosto: em julho o dinheiro ainda não tinha saído
        CardInvoicePayment payment = CardInvoicePayment.builder()
                .card(nubank).year(2026).month(7).paidDate(LocalDate.of(2026, 8, 10)).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner)).thenReturn(List.of(cardExpense));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end)).thenReturn(List.of(cardExpense));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of(cardExpense));
        when(cardInvoicePaymentRepository.findByCardIn(List.of(nubank))).thenReturn(List.of(payment));

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 7);

        // hoje a fatura de julho já está paga...
        assertThat(summary.getPendingInvoicesMonth()).isEqualByComparingTo("0");
        // ...mas o saldo acumulado de julho ainda não a tinha descontado
        assertThat(summary.getPendingInvoicesTotal()).isEqualByComparingTo("300.00");
    }

    @Test
    void getSummary_paidCardInvoiceDiscountsBalanceFromPaidDate() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 8, 31);
        Card nubank = Card.builder().id(5L).user(owner).build();

        Transaction income = Transaction.builder()
                .type(CategoryType.INCOME).amount(new BigDecimal("1000.00")).date(LocalDate.of(2026, 7, 5)).build();
        Transaction cardExpense = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("300.00")).date(LocalDate.of(2026, 7, 10)).card(nubank).build();
        CardInvoicePayment payment = CardInvoicePayment.builder()
                .card(nubank).year(2026).month(7).paidDate(LocalDate.of(2026, 8, 10)).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner))
                .thenReturn(List.of());
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end))
                .thenReturn(List.of(income, cardExpense));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of(cardExpense));
        when(cardInvoicePaymentRepository.findByCardIn(List.of(nubank))).thenReturn(List.of(payment));

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 8);

        assertThat(summary.getBalance()).isEqualByComparingTo("700.00");
        assertThat(summary.getPendingInvoicesMonth()).isEqualByComparingTo("0");
        assertThat(summary.getPendingInvoicesTotal()).isEqualByComparingTo("0");
    }

    @Test
    void getSummary_cardPurchaseOnOrAfterClosingDayCountsInNextMonthsTotals() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 8, 31);
        Card c6 = Card.builder().id(5L).user(owner).closingDay(4).build();

        // Comprado em 15/07 (antes do fechamento de agosto, dia 4): cai na
        // fatura de agosto, então deve contar nos totais de agosto mesmo com
        // a data real sendo de julho.
        Transaction julyPurchase = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("150.00")).date(LocalDate.of(2026, 7, 15)).card(c6).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner))
                .thenReturn(List.of(julyPurchase));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end))
                .thenReturn(List.of(julyPurchase));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of(julyPurchase));
        when(cardInvoicePaymentRepository.findByCardIn(List.of(c6))).thenReturn(List.of());

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 8);

        assertThat(summary.getTotalExpenses()).isEqualByComparingTo("150.00");
        // A data real da transação continua intacta.
        assertThat(julyPurchase.getDate()).isEqualTo(LocalDate.of(2026, 7, 15));
    }

    @Test
    void getSummary_newLoanDiscountsBalanceAndRepaymentsGiveItBack() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 11, 30);

        Transaction income = Transaction.builder()
                .type(CategoryType.INCOME).amount(new BigDecimal("1000.00")).date(LocalDate.of(2026, 11, 1)).build();
        Loan loan = Loan.builder().id(1L).user(owner).amount(new BigDecimal("600.00"))
                .dateLent(LocalDate.of(2026, 11, 5)).affectsBalance(true).build();
        loan.getRepayments().add(LoanRepayment.builder()
                .loan(loan).amount(new BigDecimal("200.00")).date(LocalDate.of(2026, 11, 20)).build());
        loan.getRepayments().add(LoanRepayment.builder()
                .loan(loan).amount(new BigDecimal("100.00")).date(LocalDate.of(2026, 12, 3)).build());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner)).thenReturn(List.of(income));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end)).thenReturn(List.of(income));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of());
        when(cardInvoicePaymentRepository.findByCardIn(List.of())).thenReturn(List.of());
        when(loanRepository.findByUserOrderByDateLentDesc(owner)).thenReturn(List.of(loan));

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 11);

        // 1000 - 600 + 200 (o recebimento de dezembro ainda não conta)
        assertThat(summary.getBalance()).isEqualByComparingTo("600.00");
        // empréstimo não é despesa: os totais do mês não mudam
        assertThat(summary.getTotalExpenses()).isEqualByComparingTo("0");
    }

    @Test
    void getSummary_borrowedLoanAddsToBalanceAndPaymentsTakeItOut() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 11, 30);

        Transaction income = Transaction.builder()
                .type(CategoryType.INCOME).amount(new BigDecimal("1000.00")).date(LocalDate.of(2026, 11, 1)).build();
        Loan loan = Loan.builder().id(1L).user(owner).type(LoanType.BORROWED).amount(new BigDecimal("600.00"))
                .dateLent(LocalDate.of(2026, 11, 5)).affectsBalance(true).build();
        loan.getRepayments().add(LoanRepayment.builder()
                .loan(loan).amount(new BigDecimal("200.00")).date(LocalDate.of(2026, 11, 20)).build());
        loan.getRepayments().add(LoanRepayment.builder()
                .loan(loan).amount(new BigDecimal("100.00")).date(LocalDate.of(2026, 12, 3)).build());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner)).thenReturn(List.of(income));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end)).thenReturn(List.of(income));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of());
        when(cardInvoicePaymentRepository.findByCardIn(List.of())).thenReturn(List.of());
        when(loanRepository.findByUserOrderByDateLentDesc(owner)).thenReturn(List.of(loan));

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 11);

        // 1000 + 600 - 200 (o pagamento de dezembro ainda não conta)
        assertThat(summary.getBalance()).isEqualByComparingTo("1400.00");
        // empréstimo não é receita: os totais do mês não mudam
        assertThat(summary.getTotalIncome()).isEqualByComparingTo("1000.00");
    }

    @Test
    void getSummary_legacyLoanDoesNotAffectBalance() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LocalDate end = LocalDate.of(2026, 11, 30);

        Transaction income = Transaction.builder()
                .type(CategoryType.INCOME).amount(new BigDecimal("1000.00")).date(LocalDate.of(2026, 11, 1)).build();
        Loan legacy = Loan.builder().id(1L).user(owner).amount(new BigDecimal("600.00"))
                .dateLent(LocalDate.of(2026, 10, 5)).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner)).thenReturn(List.of(income));
        when(transactionRepository.findByUserAndDateLessThanEqual(owner, end)).thenReturn(List.of(income));
        when(transactionRepository.findByUserAndCardIsNotNull(owner)).thenReturn(List.of());
        when(cardInvoicePaymentRepository.findByCardIn(List.of())).thenReturn(List.of());
        when(loanRepository.findByUserOrderByDateLentDesc(owner)).thenReturn(List.of(legacy));

        DashboardSummaryResponse summary = dashboardService.getSummary(2026, 11);

        assertThat(summary.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void getExpensesByCategory_groupsByCategoryNameForThePeriod() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Category mercado = Category.builder().id(1L).name("Mercado").type(CategoryType.EXPENSE).build();

        Transaction expense = Transaction.builder()
                .type(CategoryType.EXPENSE).amount(new BigDecimal("250.00")).date(LocalDate.of(2026, 7, 5)).category(mercado).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findByUser(owner))
                .thenReturn(List.of(expense));

        List<ExpensesByCategoryResponse> result = dashboardService.getExpensesByCategory(2026, 7);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getCategory()).isEqualTo("Mercado");
        assertThat(result.get(0).getTotal()).isEqualByComparingTo("250.00");
    }
}
