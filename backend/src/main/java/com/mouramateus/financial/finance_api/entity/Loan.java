package com.mouramateus.financial.finance_api.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "loans")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Loan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "person_name", nullable = false, length = 100)
    private String personName;

    @Column
    private String description;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "date_lent", nullable = false)
    private LocalDate dateLent;

    @Column(name = "expected_return_date")
    private LocalDate expectedReturnDate;

    // LENT = emprestei (a receber); BORROWED = peguei emprestado (a pagar).
    @Enumerated(EnumType.STRING)
    @Column(name = "loan_type", nullable = false, length = 10)
    @Builder.Default
    private LoanType type = LoanType.LENT;

    // Despesa que este empréstimo (BORROWED) ajudou a pagar: uma conta a pagar
    // ou uma transação, no máximo uma delas. Só informativo, não muda o saldo.
    @ManyToOne
    @JoinColumn(name = "bill_id")
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Bill bill;

    @ManyToOne
    @JoinColumn(name = "transaction_id")
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Transaction transaction;

    // Ou uma fatura de cartão (cartão + mês da fatura). Os três vínculos são
    // exclusivos entre si; ao apagar o cartão o vínculo some (ON DELETE SET NULL).
    @ManyToOne
    @JoinColumn(name = "card_id")
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Card card;

    @Column(name = "invoice_year")
    private Integer invoiceYear;

    @Column(name = "invoice_month")
    private Integer invoiceMonth;

    // true = este empréstimo mexe no saldo acumulado (saída na data emprestada,
    // entrada a cada recebimento). false = legado, já lançado à mão em transações.
    @Column(name = "affects_balance", nullable = false)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean affectsBalance = false;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private User user;

    @OneToMany(mappedBy = "loan", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<LoanRepayment> repayments = new ArrayList<>();
}
