let allLoans = [];
let currentFilter = "ALL";
let currentTypeFilter = "ALL";
let currentLoanType = "LENT";
let activeRepaymentLoanId = null;
let activeRepaymentLoanType = "LENT";
let editingLoanId = null;

const TOUR_STEPS = [
    {
        selector: "#loans-summary",
        title: "Resumo dos empréstimos",
        text: "Veja quanto você tem a receber de quem pegou dinheiro com você e quanto ainda deve a quem te emprestou."
    },
    {
        selector: "#loans-filter-bar",
        title: "Filtrar a lista",
        text: "Filtre por tipo (a receber ou a pagar) e por status: pendentes, parciais ou já quitados."
    },
    {
        selector: "button[onclick='openLoanModal()']",
        title: "Novo Empréstimo",
        text: "Registre dinheiro que você emprestou ou que pegou emprestado, com a data e uma previsão de devolução opcional."
    },
    {
        selector: "#loans-body",
        title: "Seus empréstimos",
        text: "Registre um recebimento ou pagamento (mesmo que parcial), edite os dados e o vínculo com a despesa, ou exclua um empréstimo por aqui."
    }
];

document.addEventListener("DOMContentLoaded", () => {
    loadUserData();
    setupSettingsEvents();
    document.querySelector('.filter-pill[data-filter="ALL"]').classList.add("filter-active");
    document.querySelector('.filter-pill[data-type-filter="ALL"]').classList.add("filter-active");
    loadLoans();
    setupMoneyInput_loanAmount();
    setupMoneyInput_repaymentAmount();
    initPageTour(TOUR_STEPS, "loans");

    document.addEventListener('click', function (event) {
        const menu = document.getElementById("user-menu");
        if (menu && !menu.classList.contains("hidden") &&
            !menu.contains(event.target) && !event.target.closest("[data-user-trigger]")) {
            menu.classList.add("hidden");
        }
    });
});

function toggleUserMenu() {
    const menu = document.getElementById("user-menu");
    if (menu) menu.classList.toggle("hidden");
}

function openSettingsModal() {
    document.getElementById("settings-modal").classList.remove("hidden");
    document.getElementById("user-menu").classList.add("hidden");

    const currentSrc = document.getElementById("user-avatar").src;
    const preview = document.getElementById("settings-avatar-preview");
    if (preview) preview.src = currentSrc;
}

function closeSettingsModal() {
    document.getElementById("settings-modal").classList.add("hidden");
    const ids = ["current-password", "new-password", "confirm-password"];
    ids.forEach(id => {
        const el = document.getElementById(id);
        if (el) el.value = "";
    });
}

function switchTab(tab) {
    const photoContent = document.getElementById("content-photo");
    const passContent = document.getElementById("content-password");
    const tabPhoto = document.getElementById("tab-photo");
    const tabPass = document.getElementById("tab-password");

    const isPhoto = tab === 'photo';
    photoContent.classList.toggle("hidden", !isPhoto);
    passContent.classList.toggle("hidden", isPhoto);
    tabPhoto.classList.toggle("tab-active", isPhoto);
    tabPass.classList.toggle("tab-active", !isPhoto);
}

function setAvatarEverywhere(src) {
    ["user-avatar", "user-avatar-mobile"].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.src = src;
    });
}

function setupSettingsEvents() {
    const photoInput = document.getElementById('modal-photo-input');
    if (photoInput) {
        photoInput.addEventListener('change', async function (e) {
            const file = e.target.files[0];
            if (!file) return;

            const formData = new FormData();
            formData.append("file", file);

            try {
                const preview = document.getElementById("settings-avatar-preview");
                if (preview) preview.style.opacity = "0.5";

                const response = await apiFetch(`/api/users/upload-photo`, {
                    method: "POST",
                    body: formData
                });

                if (response.ok) {
                    const newPhotoUrl = await response.text();
                    localStorage.setItem("userPhoto", newPhotoUrl);

                    setAvatarEverywhere(newPhotoUrl);
                    if (preview) preview.src = newPhotoUrl;

                    showToast("Foto atualizada!", "success");
                } else {
                    showToast("Erro ao enviar foto.", "error");
                }
            } catch (error) {
                console.error(error);
                showToast("Erro de conexão.", "error");
            } finally {
                const preview = document.getElementById("settings-avatar-preview");
                if (preview) preview.style.opacity = "1";
            }
        });
    }
}

async function saveNewPassword() {
    const currentPassword = document.getElementById("current-password").value;
    const newPassword = document.getElementById("new-password").value;
    const confirmPassword = document.getElementById("confirm-password").value;

    const passwordRegex = /^(?=.*[A-Za-z])(?=.*\d)(?=.*[@$!%*#?&])[A-Za-z\d@$!%*#?&]{8,}$/;
    const isPasswordFormValid = validateFields([
        { id: "current-password", valid: !!currentPassword, message: "Digite sua senha atual." },
        { id: "new-password", valid: passwordRegex.test(newPassword), message: "Mín. 8 caracteres, com letra, número e caractere especial (@$!%*#?&)." },
        { id: "confirm-password", valid: !!confirmPassword && newPassword === confirmPassword, message: "As senhas não coincidem." }
    ]);
    if (!isPasswordFormValid) return;

    try {
        const response = await apiFetch(`/api/users/change-password`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ currentPassword, newPassword })
        });

        if (response.ok) {
            showToast("Senha alterada com sucesso!", "success");
            closeSettingsModal();
        } else {
            showToast("Erro ao alterar senha. Verifique a senha atual.", "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}

function loadUserData() {
    const name = localStorage.getItem("userName");
    const photo = localStorage.getItem("userPhoto");

    const nameElement = document.getElementById("user-name-display");
    if (name && nameElement) {
        const parts = name.trim().split(/\s+/);
        let displayName = name;
        if (parts.length > 1) {
            displayName = `${parts[0]} ${parts[parts.length - 1]}`;
        }
        nameElement.textContent = displayName;
    }

    if (photo) {
        setAvatarEverywhere(photo);
    } else if (name) {
        setAvatarEverywhere(`https://ui-avatars.com/api/?name=${encodeURIComponent(name)}&background=1f4d3d&color=fff`);
    }
}

async function deletePhoto() {
    if (!confirm("Tem certeza que deseja remover sua foto de perfil?")) return;

    try {
        const response = await apiFetch(`/api/users/photo`, {
            method: "DELETE"
        });

        if (response.ok) {
            localStorage.removeItem("userPhoto");

            const name = localStorage.getItem("userName");
            const defaultAvatar = `https://ui-avatars.com/api/?name=${encodeURIComponent(name || "U")}&background=1f4d3d&color=fff`;

            setAvatarEverywhere(defaultAvatar);
            document.getElementById("settings-avatar-preview").src = defaultAvatar;

            showToast("Foto removida com sucesso!", "success");
        } else {
            showToast("Erro ao remover foto.", "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}

function logout() {
    localStorage.removeItem("token");
    window.location.href = "index.html";
}

// ---------- Máscara de valor monetário (reaproveita a lógica de setupMoneyInput, só aponta pra outro input) ----------
function setupMoneyInput_loanAmount() {
    maskCurrencyInput(document.getElementById("loanAmount"));
}
function setupMoneyInput_repaymentAmount() {
    maskCurrencyInput(document.getElementById("repaymentAmount"));
}
function maskCurrencyInput(input) {
    if (!input) return;
    input.addEventListener("input", function (e) {
        let value = e.target.value.replace(/\D/g, "");
        let numericValue = parseInt(value || "0") / 100;
        e.target.value = new Intl.NumberFormat("pt-BR", {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        }).format(numericValue);
    });
}

// ---------- Empréstimos ----------

// Usado pelo botão de ocultar valores (api.js) pra repintar a tela atual sem reload.
function refreshCurrentView() {
    loadLoans();
}

async function loadLoans() {
    const tbody = document.getElementById("loans-body");
    try {
        const [loansResponse, summaryResponse] = await Promise.all([
            apiFetch("/api/loans"),
            apiFetch("/api/loans/summary")
        ]);

        if (!loansResponse.ok) throw new Error("Falha ao buscar empréstimos");

        allLoans = await loansResponse.json();
        renderLoans();

        if (summaryResponse.ok) {
            const summary = await summaryResponse.json();
            animateCount(document.getElementById("summary-total-pending"), summary.totalPending);
            animateCount(document.getElementById("summary-total-returned"), summary.totalReturned);
            animateCount(document.getElementById("summary-total-owed"), summary.totalOwed);
            animateCount(document.getElementById("summary-total-paid"), summary.totalPaid);
            setCountNote("summary-pending-note", summary.pendingCount, "pessoa deve", "pessoas devem", "Ninguém te deve");
            setCountNote("summary-owed-note", summary.owedCount, "empréstimo em aberto", "empréstimos em aberto", "Você não deve nada");
        }
    } catch (error) {
        console.error(error);
        tbody.innerHTML = '<tr><td colspan="7" class="p-6 text-center text-red-600">Erro ao carregar empréstimos.</td></tr>';
    }
}

function setCountNote(id, count, singular, plural, emptyText) {
    const el = document.getElementById(id);
    if (!el) return;
    el.textContent = count > 0 ? `${count} ${count > 1 ? plural : singular}` : emptyText;
}

function setStatusFilter(filter) {
    currentFilter = filter;
    document.querySelectorAll(".filter-pill[data-filter]").forEach(btn => {
        btn.classList.toggle("filter-active", btn.dataset.filter === filter);
    });
    renderLoans();
}

function setTypeFilter(filter) {
    currentTypeFilter = filter;
    document.querySelectorAll(".filter-pill[data-type-filter]").forEach(btn => {
        btn.classList.toggle("filter-active", btn.dataset.typeFilter === filter);
    });
    renderLoans();
}

const STATUS_LABELS = { PENDING: "Pendente", PARTIAL: "Parcial", PAID: "Quitado" };
const STATUS_CLASSES = { PENDING: "pill-expense", PARTIAL: "pill-partial", PAID: "pill-income" };

// Textos que mudam conforme o sentido do dinheiro: LENT = emprestei (vou
// receber), BORROWED = peguei emprestado (preciso pagar).
const LOAN_TEXTS = {
    LENT: {
        badge: "A receber",
        person: "Para quem você emprestou?",
        date: "Data do empréstimo",
        returnDate: "Previsão de volta",
        saved: "Empréstimo registrado!",
        repayTitle: "Registrar Recebimento",
        repayAction: "Registrar recebimento",
        repayAmount: "Valor recebido",
        repayConfirm: "Confirmar Recebimento",
        repayStamp: "RECEBIDO",
        repaySaved: "Recebimento registrado!",
        owes: (name, value) => `${name} ainda deve R$ ${value}.`
    },
    BORROWED: {
        badge: "A pagar",
        person: "De quem você pegou emprestado?",
        date: "Data em que recebeu",
        returnDate: "Previsão de pagamento",
        saved: "Dívida registrada!",
        repayTitle: "Registrar Pagamento",
        repayAction: "Registrar pagamento",
        repayAmount: "Valor pago",
        repayConfirm: "Confirmar Pagamento",
        repayStamp: "PAGO",
        repaySaved: "Pagamento registrado!",
        owes: (name, value) => `Você ainda deve R$ ${value} a ${name}.`
    }
};

function loanTexts(type) {
    return LOAN_TEXTS[type] || LOAN_TEXTS.LENT;
}

function renderLoans() {
    const tbody = document.getElementById("loans-body");
    tbody.innerHTML = "";

    const filtered = allLoans.filter(l =>
        (currentFilter === "ALL" || l.status === currentFilter) &&
        (currentTypeFilter === "ALL" || (l.type || "LENT") === currentTypeFilter));

    if (filtered.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" class="p-8 text-center" style="color:var(--app-muted)">Nenhum empréstimo encontrado.</td></tr>';
        return;
    }

    filtered.forEach(loan => {
        const tr = document.createElement("tr");
        tr.className = "table-row transition";

        const statusLabel = STATUS_LABELS[loan.status] || loan.status;
        const statusClass = STATUS_CLASSES[loan.status] || "category-pill";
        const isPaid = loan.status === "PAID";
        const loanType = loan.type || "LENT";
        const texts = loanTexts(loanType);

        // despesa que este empréstimo ajudou a pagar (só nos que peguei)
        const linked = loan.linkedExpense;
        const linkedNote = linked
            ? `<div class="text-[11px] font-medium mt-0.5">Pagou: ${escapeHtml(linked.description)} (${linkedKindLabel(linked)})</div>`
            : "";

        tr.innerHTML = `
            <td class="px-[18px] py-[13px] font-semibold" style="color:var(--app-heading)">
                ${escapeHtml(loan.personName)}
                <span class="category-pill ml-1.5 align-middle text-[10.5px] font-bold px-[7px] py-[2px] rounded-xl whitespace-nowrap">${texts.badge}</span>
            </td>
            <td class="px-[18px] py-[13px]" style="color:var(--app-muted)">${escapeHtml(loan.description) || '-'}${linkedNote}</td>
            <td class="px-[18px] py-[13px] whitespace-nowrap" style="color:var(--app-muted)">${formatDate(loan.dateLent)}</td>
            <td class="money px-[18px] py-[13px] text-right font-bold whitespace-nowrap" style="color:var(--app-heading)">R$ ${formatCurrency(loan.amount)}</td>
            <td class="money px-[18px] py-[13px] text-right font-bold whitespace-nowrap" style="color:${isPaid ? 'var(--app-success)' : 'var(--app-danger)'}">R$ ${formatCurrency(loan.remaining)}</td>
            <td class="px-[18px] py-[13px]"><span class="${statusClass} text-[11px] font-bold px-[9px] py-[3px] rounded-xl">${statusLabel}</span></td>
            <td class="px-[18px] py-[13px] text-center whitespace-nowrap">
                ${isPaid ? "" : `<button data-action="repay"
                    class="icon-btn px-1.5 py-1 transition hover:!text-[var(--app-primary)]" title="${texts.repayAction}" aria-label="${texts.repayAction}" style="color:var(--app-muted)">${ICON_COIN}</button>`}
                <button data-action="edit" title="Editar" aria-label="Editar empréstimo"
                    class="icon-btn px-1.5 py-1 transition hover:!text-[var(--app-primary)]" style="color:var(--app-muted)">${ICON_EDIT}</button>
                <button onclick="deleteLoan(${loan.id})" title="Excluir" aria-label="Excluir empréstimo"
                    class="icon-btn px-1.5 py-1 transition hover:!text-red-600" style="color:var(--app-muted)">${ICON_TRASH}</button>
            </td>
        `;

        // personName é texto livre do usuário: vai por closure, não por onclick
        // inline (escapeHtml não protege contexto de JS dentro de atributo).
        const repayBtn = tr.querySelector('[data-action="repay"]');
        if (repayBtn) repayBtn.onclick = () => openRepaymentModal(loan.id, loan.personName, loan.remaining, loanType);
        tr.querySelector('[data-action="edit"]').onclick = () => openLoanModal(loan);

        tbody.appendChild(tr);
    });
    staggerRowEntrance(tbody, "ledger-row-table");
}

function setLoanType(type) {
    currentLoanType = type;
    const texts = loanTexts(type);
    document.querySelectorAll(".filter-pill[data-loan-type]").forEach(btn => {
        btn.classList.toggle("filter-active", btn.dataset.loanType === type);
    });
    document.getElementById("loanPersonLabel").textContent = texts.person;
    document.getElementById("loanDateLabel").textContent = texts.date;
    document.getElementById("loanReturnLabel").textContent = texts.returnDate;
    document.getElementById("loanPersonName").placeholder = type === "BORROWED" ? "Ex: Maria" : "Ex: João";

    // Só dinheiro que peguei emprestado pode ser ligado a uma despesa.
    const block = document.getElementById("loanExpenseLinkBlock");
    block.classList.toggle("hidden", type !== "BORROWED");
    return type === "BORROWED" ? loadExpenseOptions() : Promise.resolve();
}

// Opções do campo "Pagou qual despesa?": contas ainda não pagas e despesas
// lançadas neste mês e no anterior. Contas já pagas ficam de fora porque
// viram uma transação (que já aparece na lista).
let expenseOptionsPromise = null;
let expenseOptionsGeneration = 0;

function loadExpenseOptions() {
    if (!expenseOptionsPromise) expenseOptionsPromise = fetchExpenseOptions();
    return expenseOptionsPromise;
}

async function fetchExpenseOptions() {
    // se o modal for reaberto no meio da busca, esta resposta fica velha e é descartada
    const generation = expenseOptionsGeneration;
    const select = document.getElementById("loanLinkedExpense");
    const now = new Date();
    const prev = new Date(now.getFullYear(), now.getMonth() - 1, 1);

    try {
        const [billsRes, thisMonthRes, prevMonthRes, invoiceOptions] = await Promise.all([
            apiFetch("/api/bills"),
            apiFetch(`/api/transactions?year=${now.getFullYear()}&month=${now.getMonth() + 1}&type=EXPENSE`),
            apiFetch(`/api/transactions?year=${prev.getFullYear()}&month=${prev.getMonth() + 1}&type=EXPENSE`),
            fetchInvoiceOptions()
        ]);

        const bills = billsRes.ok ? (await billsRes.json()).filter(b => !b.paid) : [];
        const transactions = [].concat(
            thisMonthRes.ok ? await thisMonthRes.json() : [],
            prevMonthRes.ok ? await prevMonthRes.json() : []);
        transactions.sort((a, b) => String(b.date).localeCompare(String(a.date)));

        if (generation !== expenseOptionsGeneration) return;

        if (bills.length > 0) {
            const group = document.createElement("optgroup");
            group.label = "Contas a pagar";
            bills.forEach(b => {
                const option = document.createElement("option");
                option.value = `BILL:${b.id}`;
                option.text = `${b.description} · vence ${formatDate(b.dueDate)} · R$ ${formatCurrency(b.amount)}`;
                group.appendChild(option);
            });
            select.appendChild(group);
        }

        if (invoiceOptions.length > 0) {
            const group = document.createElement("optgroup");
            group.label = "Faturas de cartão";
            invoiceOptions.forEach(({ card, invoice }) => {
                const option = document.createElement("option");
                option.value = `INV:${card.id}:${invoice.year}:${invoice.month}`;
                option.text = `${card.name} · fatura ${String(invoice.month).padStart(2, "0")}/${invoice.year} · R$ ${formatCurrency(invoice.total)}`;
                group.appendChild(option);
            });
            select.appendChild(group);
        }

        if (transactions.length > 0) {
            const group = document.createElement("optgroup");
            group.label = "Despesas lançadas";
            transactions.forEach(t => {
                const option = document.createElement("option");
                option.value = `TX:${t.id}`;
                option.text = `${t.description} · ${formatDate(t.date)} · R$ ${formatCurrency(t.amount)}`;
                group.appendChild(option);
            });
            select.appendChild(group);
        }
    } catch (error) {
        console.error("Erro ao carregar despesas para vincular:", error);
        if (generation === expenseOptionsGeneration) expenseOptionsPromise = null;
    }
}

// Seleciona no campo o vínculo atual do empréstimo em edição. Se ele não está
// na lista (conta já paga, despesa de mais de um mês atrás), entra como opção
// extra "(atual)" para não ser perdido ao salvar.
function selectLinkedExpense(linked) {
    const select = document.getElementById("loanLinkedExpense");
    if (!linked) {
        select.value = "";
        return;
    }
    let value;
    if (linked.kind === "INVOICE") value = `INV:${linked.id}:${linked.year}:${linked.month}`;
    else value = `${linked.kind === "BILL" ? "BILL" : "TX"}:${linked.id}`;
    if (![...select.options].some(o => o.value === value)) {
        const option = document.createElement("option");
        option.value = value;
        option.text = linked.amount == null
            ? `${linked.description} (atual)`
            : `${linked.description} · R$ ${formatCurrency(linked.amount)} (atual)`;
        select.options[0].after(option);
    }
    select.value = value;
}

// "BILL:12" -> { billId: 12 }, "TX:34" -> { transactionId: 34 },
// "INV:3:2026:12" -> { cardId: 3, invoiceYear: 2026, invoiceMonth: 12 }, "" -> {}
function readLinkedExpense() {
    if (currentLoanType !== "BORROWED") return {};
    const value = document.getElementById("loanLinkedExpense").value;
    const [kind, id, year, month] = value.split(":");
    if (kind === "BILL") return { billId: Number(id) };
    if (kind === "TX") return { transactionId: Number(id) };
    if (kind === "INV") return { cardId: Number(id), invoiceYear: Number(year), invoiceMonth: Number(month) };
    return {};
}

function linkedKindLabel(linked) {
    if (linked.kind === "INVOICE") return "fatura do cartão";
    const kind = linked.kind === "BILL" ? "conta" : "despesa";
    return `${kind} de R$ ${formatCurrency(linked.amount)}`;
}

// Faturas ainda não pagas de cada cartão, para o grupo "Faturas de cartão".
async function fetchInvoiceOptions() {
    try {
        const cardsRes = await apiFetch("/api/cards");
        if (!cardsRes.ok) return [];
        const cards = await cardsRes.json();
        const lists = await Promise.all(cards.map(async card => {
            const res = await apiFetch(`/api/cards/${card.id}/invoices`);
            const invoices = res.ok ? await res.json() : [];
            return invoices.map(inv => ({ card, invoice: inv }));
        }));
        return lists.flat();
    } catch (error) {
        console.error("Erro ao carregar faturas para vincular:", error);
        return [];
    }
}

// Sem argumento abre o modal para um novo empréstimo; com um empréstimo
// (objeto da lista) abre para editá-lo.
async function openLoanModal(loan) {
    editingLoanId = loan ? loan.id : null;
    document.getElementById("loanModal").classList.remove("hidden");
    document.getElementById("loanModalTitle").textContent = loan ? "Editar Empréstimo" : "Novo Empréstimo";
    document.getElementById("loanSaveBtn").textContent = loan ? "Salvar alterações" : "Salvar Empréstimo";

    // as despesas disponíveis mudam com o tempo: recarrega a cada abertura
    expenseOptionsGeneration++;
    expenseOptionsPromise = null;
    document.getElementById("loanLinkedExpense").innerHTML = '<option value="">Nenhuma</option>';

    // O tipo só pode mudar enquanto não há recebimento/pagamento registrado.
    const hasRepayments = !!(loan && loan.repayments && loan.repayments.length > 0);
    document.querySelectorAll(".filter-pill[data-loan-type]").forEach(btn => {
        btn.disabled = hasRepayments;
        btn.title = hasRepayments ? "Não dá para mudar o tipo de um empréstimo que já tem recebimentos ou pagamentos." : "";
        btn.classList.toggle("opacity-60", hasRepayments);
    });

    clearFieldErrors(["loanPersonName", "loanAmount", "loanDateLent"]);

    if (!loan) {
        // abre já no tipo que o usuário está filtrando, senão em "Emprestei"
        setLoanType(currentTypeFilter === "BORROWED" ? "BORROWED" : "LENT");
        document.getElementById("loanPersonName").value = "";
        document.getElementById("loanAmount").value = "";
        document.getElementById("loanDescription").value = "";
        document.getElementById("loanDateLent").valueAsDate = new Date();
        document.getElementById("loanExpectedReturn").value = "";
        return;
    }

    document.getElementById("loanPersonName").value = loan.personName;
    // sem formatCurrency: com os valores ocultos ele devolve "••••"
    document.getElementById("loanAmount").value = new Intl.NumberFormat("pt-BR", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    }).format(loan.amount);
    document.getElementById("loanDescription").value = loan.description || "";
    document.getElementById("loanDateLent").value = loan.dateLent;
    document.getElementById("loanExpectedReturn").value = loan.expectedReturnDate || "";

    // espera as opções carregarem para poder marcar o vínculo atual
    await setLoanType(loan.type || "LENT");
    if (editingLoanId === loan.id) selectLinkedExpense(loan.linkedExpense);
}

function closeLoanModal() {
    document.getElementById("loanModal").classList.add("hidden");
    editingLoanId = null;
}

async function saveLoan() {
    const personName = document.getElementById("loanPersonName").value;
    const amount = parseCurrencyInput(document.getElementById("loanAmount").value);
    const dateLent = document.getElementById("loanDateLent").value;
    const expectedReturnDate = document.getElementById("loanExpectedReturn").value || null;
    const description = document.getElementById("loanDescription").value || null;

    const isValid = validateFields([
        { id: "loanPersonName", valid: !!personName, message: "Digite o nome da pessoa." },
        { id: "loanAmount", valid: amount > 0, message: "Informe um valor válido." },
        { id: "loanDateLent", valid: !!dateLent, message: "Selecione a data do empréstimo." }
    ]);
    if (!isValid) return;

    try {
        const editing = editingLoanId !== null;
        const response = await apiFetch(editing ? `/api/loans/${editingLoanId}` : "/api/loans", {
            method: editing ? "PUT" : "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ personName, description, amount, dateLent, expectedReturnDate, type: currentLoanType, ...readLinkedExpense() })
        });

        if (response.ok) {
            showToast(editing ? "Empréstimo atualizado!" : loanTexts(currentLoanType).saved, "success");
            closeLoanModal();
            loadLoans();
        } else {
            const err = await response.json();
            showToast("Erro: " + (err.message || "Falha ao salvar."), "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}

function openRepaymentModal(loanId, personName, remaining, type) {
    activeRepaymentLoanId = loanId;
    activeRepaymentLoanType = type || "LENT";
    const texts = loanTexts(activeRepaymentLoanType);
    clearFieldErrors(["repaymentAmount", "repaymentDate"]);
    document.getElementById("repaymentTitle").textContent = texts.repayTitle;
    document.getElementById("repaymentAmountLabel").textContent = texts.repayAmount;
    document.getElementById("saveRepaymentBtn").textContent = texts.repayConfirm;
    document.getElementById("loan-stamp-mark").textContent = texts.repayStamp;
    document.getElementById("repaymentContext").innerText =
        texts.owes(personName, formatCurrency(remaining));
    document.getElementById("repaymentAmount").value = "";
    document.getElementById("repaymentDate").valueAsDate = new Date();
    document.getElementById("repaymentModal").classList.remove("hidden");
}

function closeRepaymentModal() {
    document.getElementById("repaymentModal").classList.add("hidden");
    activeRepaymentLoanId = null;
}

async function submitRepayment() {
    const amount = parseCurrencyInput(document.getElementById("repaymentAmount").value);
    const date = document.getElementById("repaymentDate").value;

    const isValid = validateFields([
        { id: "repaymentAmount", valid: amount > 0, message: "Informe um valor válido." },
        { id: "repaymentDate", valid: !!date, message: "Selecione a data." }
    ]);
    if (!isValid) return;

    const btn = document.getElementById("saveRepaymentBtn");
    const originalText = btn.innerText;

    try {
        btn.disabled = true;
        const response = await apiFetch(`/api/loans/${activeRepaymentLoanId}/repayments`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ amount, date })
        });

        if (response.ok) {
            stampConfirmation("loan-stamp-mark", () => {
                showToast(loanTexts(activeRepaymentLoanType).repaySaved, "success");
                closeRepaymentModal();
                loadLoans();
            });
        } else {
            const err = await response.json();
            showToast("Erro: " + (err.message || "Falha ao registrar."), "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    } finally {
        btn.disabled = false;
        btn.innerText = originalText;
    }
}

async function deleteLoan(id) {
    if (!confirm("Tem certeza que deseja excluir este empréstimo? Isso também remove o histórico de recebimentos ou pagamentos dele.")) return;

    try {
        const response = await apiFetch(`/api/loans/${id}`, { method: "DELETE" });

        if (response.ok) {
            showToast("Empréstimo excluído!", "success");
            loadLoans();
        } else {
            showToast("Erro ao excluir.", "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}
