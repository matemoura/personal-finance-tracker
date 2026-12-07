package com.mouramateus.financial.finance_api.service;

import com.mouramateus.financial.finance_api.dto.LinkedExpenseResponse;
import com.mouramateus.financial.finance_api.dto.LoanCreateRequest;
import com.mouramateus.financial.finance_api.dto.LoanResponse;
import com.mouramateus.financial.finance_api.dto.LoanSummaryResponse;
import com.mouramateus.financial.finance_api.dto.RepaymentCreateRequest;
import com.mouramateus.financial.finance_api.dto.RepaymentResponse;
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
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LoanService {

    private final LoanRepository loanRepository;
    private final LoanRepaymentRepository loanRepaymentRepository;
    private final UserRepository userRepository;
    private final BillRepository billRepository;
    private final TransactionRepository transactionRepository;
    private final CardRepository cardRepository;

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Usuário não encontrado"));
    }

    public LoanResponse create(LoanCreateRequest request) {
        User user = currentUser();
        LoanType type = request.type() != null ? request.type() : LoanType.LENT;

        Loan loan = Loan.builder()
                .personName(request.personName())
                .description(request.description())
                .amount(request.amount())
                .dateLent(request.dateLent())
                .expectedReturnDate(request.expectedReturnDate())
                .type(type)
                .affectsBalance(true)
                .user(user)
                .build();

        linkExpense(loan, request, user);

        return toResponse(loanRepository.save(loan));
    }

    // Edição completa (PUT): os campos enviados substituem os atuais, e sem
    // billId/transactionId o vínculo é removido. O valor não pode ficar abaixo
    // do que já foi recebido/pago, e o tipo só muda enquanto não houver
    // nenhum recebimento/pagamento (senão o histórico mudaria de sentido).
    public LoanResponse update(Long loanId, LoanCreateRequest request) {
        User user = currentUser();
        Loan loan = findOwned(loanId);

        BigDecimal alreadyReturned = sumRepayments(loan);
        if (request.amount().compareTo(alreadyReturned) < 0) {
            String what = loan.getType() == LoanType.BORROWED ? "pago" : "recebido";
            throw new RuntimeException(
                    "O valor (" + request.amount() + ") não pode ser menor que o já " + what + " (" + alreadyReturned + ")"
            );
        }

        LoanType newType = request.type() != null ? request.type() : loan.getType();
        if (newType != loan.getType() && !loan.getRepayments().isEmpty()) {
            throw new RuntimeException("Não é possível mudar o tipo de um empréstimo que já tem recebimentos ou pagamentos.");
        }

        loan.setPersonName(request.personName());
        loan.setDescription(request.description());
        loan.setAmount(request.amount());
        loan.setDateLent(request.dateLent());
        loan.setExpectedReturnDate(request.expectedReturnDate());
        loan.setType(newType);

        loan.setBill(null);
        loan.setTransaction(null);
        loan.setCard(null);
        loan.setInvoiceYear(null);
        loan.setInvoiceMonth(null);
        linkExpense(loan, request, user);

        return toResponse(loanRepository.save(loan));
    }

    // O vínculo só diz "este dinheiro ajudou a pagar aquela despesa": não mexe
    // no saldo nem no valor da conta/transação/fatura. Pode ser uma conta, uma
    // transação ou uma fatura de cartão (cartão + mês), só uma delas.
    private void linkExpense(Loan loan, LoanCreateRequest request, User user) {
        Long billId = request.billId();
        Long transactionId = request.transactionId();
        Long cardId = request.cardId();

        int links = (billId != null ? 1 : 0) + (transactionId != null ? 1 : 0) + (cardId != null ? 1 : 0);
        if (links == 0) {
            return;
        }
        if (loan.getType() != LoanType.BORROWED) {
            throw new RuntimeException("Só é possível vincular uma despesa a um empréstimo que você pegou.");
        }
        if (links > 1) {
            throw new RuntimeException("Vincule o empréstimo a uma conta, a uma transação ou a uma fatura de cartão, só a uma delas.");
        }

        if (billId != null) {
            Bill bill = billRepository.findById(billId)
                    .orElseThrow(() -> new RuntimeException("Conta não encontrada"));
            if (!bill.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Acesso negado: esta conta não é sua.");
            }
            loan.setBill(bill);
        } else if (transactionId != null) {
            Transaction transaction = transactionRepository.findById(transactionId)
                    .orElseThrow(() -> new RuntimeException("Transação não encontrada"));
            if (!transaction.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Acesso negado: esta transação não é sua.");
            }
            if (transaction.getType() != CategoryType.EXPENSE) {
                throw new RuntimeException("O empréstimo só pode ser vinculado a uma despesa.");
            }
            loan.setTransaction(transaction);
        } else {
            Integer year = request.invoiceYear();
            Integer month = request.invoiceMonth();
            if (year == null || month == null || month < 1 || month > 12) {
                throw new RuntimeException("Informe o mês e o ano da fatura.");
            }
            Card card = cardRepository.findById(cardId)
                    .orElseThrow(() -> new RuntimeException("Cartão não encontrado"));
            if (!card.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Acesso negado: este cartão não é seu.");
            }
            loan.setCard(card);
            loan.setInvoiceYear(year);
            loan.setInvoiceMonth(month);
        }
    }

    public List<LoanResponse> listMine() {
        return loanRepository.findByUserOrderByDateLentDesc(currentUser())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public LoanResponse registerRepayment(Long loanId, RepaymentCreateRequest request) {
        Loan loan = findOwned(loanId);

        BigDecimal alreadyReturned = sumRepayments(loan);
        BigDecimal remaining = loan.getAmount().subtract(alreadyReturned);

        if (request.amount().compareTo(remaining) > 0) {
            String what = loan.getType() == LoanType.BORROWED ? "pagamento" : "recebimento";
            throw new RuntimeException(
                    "Valor do " + what + " (" + request.amount() + ") é maior que o saldo pendente (" + remaining + ")"
            );
        }

        LoanRepayment repayment = LoanRepayment.builder()
                .amount(request.amount())
                .date(request.date())
                .loan(loan)
                .build();

        loanRepaymentRepository.save(repayment);
        loan.getRepayments().add(repayment);

        return toResponse(loan);
    }

    public void delete(Long loanId) {
        Loan loan = findOwned(loanId);
        loanRepository.delete(loan);
    }

    public LoanSummaryResponse getSummary() {
        List<Loan> loans = loanRepository.findByUserOrderByDateLentDesc(currentUser());

        BigDecimal totalLent = BigDecimal.ZERO;
        BigDecimal totalReturned = BigDecimal.ZERO;
        long pendingCount = 0;

        BigDecimal totalBorrowed = BigDecimal.ZERO;
        BigDecimal totalPaid = BigDecimal.ZERO;
        long owedCount = 0;

        for (Loan loan : loans) {
            BigDecimal returned = sumRepayments(loan);
            boolean pending = loan.getAmount().subtract(returned).compareTo(BigDecimal.ZERO) > 0;

            if (loan.getType() == LoanType.BORROWED) {
                totalBorrowed = totalBorrowed.add(loan.getAmount());
                totalPaid = totalPaid.add(returned);
                if (pending) {
                    owedCount++;
                }
            } else {
                totalLent = totalLent.add(loan.getAmount());
                totalReturned = totalReturned.add(returned);
                if (pending) {
                    pendingCount++;
                }
            }
        }

        return new LoanSummaryResponse(
                totalLent, totalReturned, totalLent.subtract(totalReturned), pendingCount,
                totalBorrowed, totalPaid, totalBorrowed.subtract(totalPaid), owedCount
        );
    }

    private Loan findOwned(Long loanId) {
        User user = currentUser();
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new RuntimeException("Empréstimo não encontrado"));

        if (!loan.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Acesso negado: este empréstimo não é seu.");
        }

        return loan;
    }

    private BigDecimal sumRepayments(Loan loan) {
        return loan.getRepayments().stream()
                .map(LoanRepayment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private LinkedExpenseResponse toLinkedExpense(Loan loan) {
        if (loan.getBill() != null) {
            Bill bill = loan.getBill();
            return new LinkedExpenseResponse("BILL", bill.getId(), bill.getDescription(), bill.getAmount());
        }
        if (loan.getTransaction() != null) {
            Transaction tx = loan.getTransaction();
            return new LinkedExpenseResponse("TRANSACTION", tx.getId(), tx.getDescription(), tx.getAmount());
        }
        if (loan.getCard() != null && loan.getInvoiceYear() != null && loan.getInvoiceMonth() != null) {
            Card card = loan.getCard();
            String description = "Fatura " + card.getName() + " · "
                    + String.format("%02d/%d", loan.getInvoiceMonth(), loan.getInvoiceYear());
            return new LinkedExpenseResponse("INVOICE", card.getId(), description, null,
                    loan.getInvoiceYear(), loan.getInvoiceMonth());
        }
        return null;
    }

    private LoanResponse toResponse(Loan loan) {
        BigDecimal returned = sumRepayments(loan);
        BigDecimal remaining = loan.getAmount().subtract(returned);

        String status;
        if (returned.compareTo(BigDecimal.ZERO) <= 0) {
            status = "PENDING";
        } else if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            status = "PAID";
        } else {
            status = "PARTIAL";
        }

        List<RepaymentResponse> repayments = loan.getRepayments().stream()
                .map(r -> new RepaymentResponse(r.getId(), r.getAmount(), r.getDate()))
                .toList();

        return new LoanResponse(
                loan.getId(),
                loan.getPersonName(),
                loan.getDescription(),
                loan.getAmount(),
                returned,
                remaining,
                status,
                loan.getDateLent(),
                loan.getExpectedReturnDate(),
                loan.getType(),
                toLinkedExpense(loan),
                repayments
        );
    }
}
