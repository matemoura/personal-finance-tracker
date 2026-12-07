package com.mouramateus.financial.finance_api.service;

import com.mouramateus.financial.finance_api.dto.LoanCreateRequest;
import com.mouramateus.financial.finance_api.dto.LoanResponse;
import com.mouramateus.financial.finance_api.dto.LoanSummaryResponse;
import com.mouramateus.financial.finance_api.dto.RepaymentCreateRequest;
import com.mouramateus.financial.finance_api.entity.Bill;
import com.mouramateus.financial.finance_api.entity.Card;
import com.mouramateus.financial.finance_api.entity.CategoryType;
import com.mouramateus.financial.finance_api.entity.Loan;
import com.mouramateus.financial.finance_api.entity.LoanRepayment;
import com.mouramateus.financial.finance_api.entity.LoanType;
import com.mouramateus.financial.finance_api.entity.Transaction;
import com.mouramateus.financial.finance_api.entity.User;
import com.mouramateus.financial.finance_api.repository.BillRepository;
import com.mouramateus.financial.finance_api.repository.CardRepository;
import com.mouramateus.financial.finance_api.repository.LoanRepaymentRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock
    private LoanRepository loanRepository;

    @Mock
    private LoanRepaymentRepository loanRepaymentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BillRepository billRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private CardRepository cardRepository;

    private LoanService loanService;

    private static final String EMAIL = "owner@test.com";

    @BeforeEach
    void setUp() {
        loanService = new LoanService(loanRepository, loanRepaymentRepository, userRepository,
                billRepository, transactionRepository, cardRepository);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(EMAIL, null)
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void create_savesLoanWithStatusPending() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LoanCreateRequest request = new LoanCreateRequest("João", "Almoço", new BigDecimal("100.00"), LocalDate.now(), null, null, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> {
            Loan l = inv.getArgument(0);
            l.setId(10L);
            return l;
        });

        LoanResponse result = loanService.create(request);

        assertThat(result.personName()).isEqualTo("João");
        assertThat(result.amount()).isEqualByComparingTo("100.00");
        assertThat(result.amountReturned()).isEqualByComparingTo("0");
        assertThat(result.remaining()).isEqualByComparingTo("100.00");
        assertThat(result.status()).isEqualTo("PENDING");
        // sem tipo informado, assume que o dinheiro foi emprestado a outra pessoa
        assertThat(result.type()).isEqualTo(LoanType.LENT);
    }

    @Test
    void create_borrowedKeepsTypeBorrowed() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "Maria", null, new BigDecimal("300.00"), LocalDate.now(), null, LoanType.BORROWED, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.create(request);

        assertThat(result.type()).isEqualTo(LoanType.BORROWED);
        assertThat(result.status()).isEqualTo("PENDING");
    }

    @Test
    void create_borrowedLinkedToOwnBill_returnsTheLinkedExpense() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Bill bill = Bill.builder().id(7L).user(owner).description("Aluguel").amount(new BigDecimal("1500.00")).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "Maria", null, new BigDecimal("400.00"), LocalDate.now(), null, LoanType.BORROWED, 7L, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(billRepository.findById(7L)).thenReturn(Optional.of(bill));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.create(request);

        assertThat(result.linkedExpense().kind()).isEqualTo("BILL");
        assertThat(result.linkedExpense().id()).isEqualTo(7L);
        assertThat(result.linkedExpense().description()).isEqualTo("Aluguel");
        // o vínculo é só informativo: o valor do empréstimo continua o que foi informado
        assertThat(result.amount()).isEqualByComparingTo("400.00");
    }

    @Test
    void create_borrowedLinkedToOwnExpenseTransaction_returnsTheLinkedExpense() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Transaction tx = Transaction.builder().id(9L).user(owner).type(CategoryType.EXPENSE)
                .description("Mercado").amount(new BigDecimal("300.00")).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "Maria", null, new BigDecimal("100.00"), LocalDate.now(), null, LoanType.BORROWED, null, 9L);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findById(9L)).thenReturn(Optional.of(tx));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.create(request);

        assertThat(result.linkedExpense().kind()).isEqualTo("TRANSACTION");
        assertThat(result.linkedExpense().id()).isEqualTo(9L);
    }

    @Test
    void update_changesFieldsAndMovesTheLinkToAnotherBill() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Bill oldBill = Bill.builder().id(7L).user(owner).description("Luz").amount(new BigDecimal("200.00")).build();
        Bill newBill = Bill.builder().id(8L).user(owner).description("Aluguel").amount(new BigDecimal("1500.00")).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.BORROWED)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1)).bill(oldBill).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria S.", "Aluguel", new BigDecimal("450.00"),
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 20), LoanType.BORROWED, 8L, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(billRepository.findById(8L)).thenReturn(Optional.of(newBill));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.update(5L, request);

        assertThat(result.personName()).isEqualTo("Maria S.");
        assertThat(result.amount()).isEqualByComparingTo("450.00");
        assertThat(result.dateLent()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(result.expectedReturnDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(result.linkedExpense().id()).isEqualTo(8L);
        assertThat(result.linkedExpense().kind()).isEqualTo("BILL");
    }

    @Test
    void update_withoutLinkRemovesTheExistingLink() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Bill bill = Bill.builder().id(7L).user(owner).description("Luz").amount(new BigDecimal("200.00")).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.BORROWED)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1)).bill(bill).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("400.00"),
                LocalDate.of(2026, 12, 1), null, LoanType.BORROWED, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.update(5L, request);

        assertThat(result.linkedExpense()).isNull();
    }

    @Test
    void update_amountBelowAlreadyPaid_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.BORROWED)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1)).build();
        loan.getRepayments().add(LoanRepayment.builder()
                .loan(loan).amount(new BigDecimal("250.00")).date(LocalDate.of(2026, 12, 5)).build());
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("200.00"),
                LocalDate.of(2026, 12, 1), null, LoanType.BORROWED, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.update(5L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("menor que o já pago");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void update_typeChangeWithRepayments_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.BORROWED)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1)).build();
        loan.getRepayments().add(LoanRepayment.builder()
                .loan(loan).amount(new BigDecimal("100.00")).date(LocalDate.of(2026, 12, 5)).build());
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("400.00"),
                LocalDate.of(2026, 12, 1), null, LoanType.LENT, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.update(5L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("mudar o tipo");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void update_typeChangeWithoutRepayments_isAllowedAndDropsTheLinkRules() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.LENT)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1)).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("400.00"),
                LocalDate.of(2026, 12, 1), null, LoanType.BORROWED, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(loanService.update(5L, request).type()).isEqualTo(LoanType.BORROWED);
    }

    @Test
    void update_ownedByAnotherUser_throwsAccessDenied() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        User other = User.builder().id(2L).build();
        Loan loan = Loan.builder().id(5L).user(other).amount(new BigDecimal("400.00")).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("400.00"),
                LocalDate.now(), null, LoanType.BORROWED, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.update(5L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Acesso negado");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void create_linkOnLentLoan_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "João", null, new BigDecimal("100.00"), LocalDate.now(), null, LoanType.LENT, 7L, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("que você pegou");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void create_linkToBothBillAndTransaction_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "Maria", null, new BigDecimal("100.00"), LocalDate.now(), null, LoanType.BORROWED, 7L, 9L);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("só a uma delas");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void create_borrowedLinkedToOwnCardInvoice_returnsTheLinkedInvoice() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Card card = Card.builder().id(3L).name("Nubank").user(owner).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("500.00"),
                LocalDate.now(), null, LoanType.BORROWED, null, null, 3L, 2026, 12);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(cardRepository.findById(3L)).thenReturn(Optional.of(card));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.create(request);

        assertThat(result.linkedExpense().kind()).isEqualTo("INVOICE");
        assertThat(result.linkedExpense().id()).isEqualTo(3L);
        assertThat(result.linkedExpense().year()).isEqualTo(2026);
        assertThat(result.linkedExpense().month()).isEqualTo(12);
        assertThat(result.linkedExpense().description()).isEqualTo("Fatura Nubank · 12/2026");
        assertThat(result.linkedExpense().amount()).isNull();
    }

    @Test
    void create_linkToCardOfAnotherUser_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        User other = User.builder().id(2L).build();
        Card card = Card.builder().id(3L).name("Nubank").user(other).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("500.00"),
                LocalDate.now(), null, LoanType.BORROWED, null, null, 3L, 2026, 12);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(cardRepository.findById(3L)).thenReturn(Optional.of(card));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Acesso negado");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void create_linkToCardWithoutValidMonth_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("500.00"),
                LocalDate.now(), null, LoanType.BORROWED, null, null, 3L, 2026, 13);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("mês e o ano da fatura");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void create_linkToBillAndCardInvoice_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("500.00"),
                LocalDate.now(), null, LoanType.BORROWED, 7L, null, 3L, 2026, 12);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("só a uma delas");
    }

    @Test
    void update_movesTheLinkFromABillToACardInvoiceAndClearsTheBill() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Bill oldBill = Bill.builder().id(7L).user(owner).description("Luz").amount(new BigDecimal("200.00")).build();
        Card card = Card.builder().id(3L).name("Nubank").user(owner).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.BORROWED)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1)).bill(oldBill).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("400.00"),
                LocalDate.of(2026, 12, 1), null, LoanType.BORROWED, null, null, 3L, 2026, 12);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(cardRepository.findById(3L)).thenReturn(Optional.of(card));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.update(5L, request);

        assertThat(result.linkedExpense().kind()).isEqualTo("INVOICE");
        assertThat(loan.getBill()).isNull();
    }

    @Test
    void update_withoutLinkClearsACardInvoiceLink() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Card card = Card.builder().id(3L).name("Nubank").user(owner).build();
        Loan loan = Loan.builder().id(5L).user(owner).personName("Maria").type(LoanType.BORROWED)
                .amount(new BigDecimal("400.00")).dateLent(LocalDate.of(2026, 12, 1))
                .card(card).invoiceYear(2026).invoiceMonth(12).build();
        LoanCreateRequest request = new LoanCreateRequest("Maria", null, new BigDecimal("400.00"),
                LocalDate.of(2026, 12, 1), null, LoanType.BORROWED, null, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.update(5L, request);

        assertThat(result.linkedExpense()).isNull();
        assertThat(loan.getCard()).isNull();
        assertThat(loan.getInvoiceYear()).isNull();
        assertThat(loan.getInvoiceMonth()).isNull();
    }

    @Test
    void create_linkToBillOfAnotherUser_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        User other = User.builder().id(2L).build();
        Bill bill = Bill.builder().id(7L).user(other).description("Aluguel").amount(new BigDecimal("1500.00")).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "Maria", null, new BigDecimal("100.00"), LocalDate.now(), null, LoanType.BORROWED, 7L, null);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(billRepository.findById(7L)).thenReturn(Optional.of(bill));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Acesso negado");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void create_linkToIncomeTransaction_isRejected() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Transaction income = Transaction.builder().id(9L).user(owner).type(CategoryType.INCOME)
                .description("Salário").amount(new BigDecimal("3000.00")).build();
        LoanCreateRequest request = new LoanCreateRequest(
                "Maria", null, new BigDecimal("100.00"), LocalDate.now(), null, LoanType.BORROWED, null, 9L);

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(transactionRepository.findById(9L)).thenReturn(Optional.of(income));

        assertThatThrownBy(() -> loanService.create(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("despesa");
        verify(loanRepository, never()).save(any());
    }

    @Test
    void registerRepayment_borrowedAmountExceedsRemaining_mentionsPayment() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).type(LoanType.BORROWED)
                .amount(new BigDecimal("100.00")).build();
        RepaymentCreateRequest request = new RepaymentCreateRequest(new BigDecimal("150.00"), LocalDate.now());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.registerRepayment(5L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Valor do pagamento");
    }

    @Test
    void registerRepayment_ownedByAnotherUser_throwsAccessDenied() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        User otherUser = User.builder().id(2L).build();
        Loan loan = Loan.builder().id(5L).user(otherUser).amount(new BigDecimal("100.00")).build();
        RepaymentCreateRequest request = new RepaymentCreateRequest(new BigDecimal("50.00"), LocalDate.now());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.registerRepayment(5L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Acesso negado");

        verify(loanRepaymentRepository, never()).save(any());
    }

    @Test
    void registerRepayment_amountExceedsRemaining_throws() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).amount(new BigDecimal("100.00")).build();
        RepaymentCreateRequest request = new RepaymentCreateRequest(new BigDecimal("150.00"), LocalDate.now());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.registerRepayment(5L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("maior que o saldo pendente");

        verify(loanRepaymentRepository, never()).save(any());
    }

    @Test
    void registerRepayment_partial_updatesStatusToPartial() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).amount(new BigDecimal("100.00")).build();
        RepaymentCreateRequest request = new RepaymentCreateRequest(new BigDecimal("40.00"), LocalDate.now());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(loanRepaymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.registerRepayment(5L, request);

        assertThat(result.status()).isEqualTo("PARTIAL");
        assertThat(result.amountReturned()).isEqualByComparingTo("40.00");
        assertThat(result.remaining()).isEqualByComparingTo("60.00");
    }

    @Test
    void registerRepayment_fullAmount_updatesStatusToPaid() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan loan = Loan.builder().id(5L).user(owner).amount(new BigDecimal("100.00")).build();
        RepaymentCreateRequest request = new RepaymentCreateRequest(new BigDecimal("100.00"), LocalDate.now());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));
        when(loanRepaymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse result = loanService.registerRepayment(5L, request);

        assertThat(result.status()).isEqualTo("PAID");
        assertThat(result.remaining()).isEqualByComparingTo("0");
    }

    @Test
    void delete_ownedByAnotherUser_throws() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        User otherUser = User.builder().id(2L).build();
        Loan loan = Loan.builder().id(5L).user(otherUser).amount(new BigDecimal("100.00")).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findById(5L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> loanService.delete(5L)).isInstanceOf(RuntimeException.class);
        verify(loanRepository, never()).delete(any());
    }

    @Test
    void getSummary_aggregatesAcrossLoans() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan paidLoan = Loan.builder().id(1L).user(owner).amount(new BigDecimal("100.00")).build();
        Loan pendingLoan = Loan.builder().id(2L).user(owner).amount(new BigDecimal("50.00")).build();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findByUserOrderByDateLentDesc(owner)).thenReturn(List.of(paidLoan, pendingLoan));

        LoanSummaryResponse summary = loanService.getSummary();

        assertThat(summary.totalLent()).isEqualByComparingTo("150.00");
        assertThat(summary.totalReturned()).isEqualByComparingTo("0");
        assertThat(summary.totalPending()).isEqualByComparingTo("150.00");
        assertThat(summary.pendingCount()).isEqualTo(2);
        assertThat(summary.totalBorrowed()).isEqualByComparingTo("0");
        assertThat(summary.owedCount()).isEqualTo(0);
    }

    @Test
    void getSummary_separatesBorrowedFromLent() {
        User owner = User.builder().id(1L).email(EMAIL).build();
        Loan lent = Loan.builder().id(1L).user(owner).amount(new BigDecimal("100.00")).build();
        Loan borrowed = Loan.builder().id(2L).user(owner).type(LoanType.BORROWED)
                .amount(new BigDecimal("500.00")).build();
        borrowed.getRepayments().add(LoanRepayment.builder()
                .loan(borrowed).amount(new BigDecimal("200.00")).date(LocalDate.now()).build());

        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        when(loanRepository.findByUserOrderByDateLentDesc(owner)).thenReturn(List.of(lent, borrowed));

        LoanSummaryResponse summary = loanService.getSummary();

        // o que emprestei não se mistura com o que devo
        assertThat(summary.totalLent()).isEqualByComparingTo("100.00");
        assertThat(summary.totalPending()).isEqualByComparingTo("100.00");
        assertThat(summary.pendingCount()).isEqualTo(1);

        assertThat(summary.totalBorrowed()).isEqualByComparingTo("500.00");
        assertThat(summary.totalPaid()).isEqualByComparingTo("200.00");
        assertThat(summary.totalOwed()).isEqualByComparingTo("300.00");
        assertThat(summary.owedCount()).isEqualTo(1);
    }
}
