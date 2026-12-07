let allCategories = [];
let allCards = [];
let editingTransactionId = null;
let editingCardId = null;
let editingCardMonthOverride = null;
let activeInvoiceCard = null;

const now = new Date();
let currentYear = now.getFullYear();
let currentMonth = now.getMonth() + 1;

let allTransactions = [];
let currentPage = 1;
const PAGE_SIZE = 10;

let currentType = "";
let currentCategoryFilter = "";
let currentCardFilter = "";

const MONTHS_LONG = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];

const TOUR_STEPS = [
    {
        selector: "#cards-panel",
        title: "Seus cartões",
        text: "Veja o total, a fatura pendente do mês e o total pendente de cada cartão cadastrado. Clique num cartão pra editar, ou em \"Pagar\" pra marcar a fatura como paga."
    },
    {
        selector: ".app-card.px-\\[18px\\].py-4.grid",
        title: "Filtros",
        text: "Filtre as transações por ano, mês, tipo, categoria ou um cartão específico."
    },
    {
        selector: "button[onclick='openModal()']",
        title: "Nova Transação",
        text: "Registre uma receita ou despesa aqui — inclusive compras parceladas no cartão: informe o valor total e a quantidade de parcelas, que a gente divide e encaixa cada uma na fatura certa automaticamente, sem alterar a data real da compra."
    },
    {
        selector: "#transactions-body",
        title: "Histórico completo",
        text: "Todas as transações do período aparecem aqui. Use os ícones de ação pra editar ou excluir qualquer uma."
    }
];

document.addEventListener("DOMContentLoaded", () => {
    loadUserData();
    setupSettingsEvents();
    ensureCategories();
    loadCards();
    setupMoneyInput();
    populateCardBankSelect();
    initPageTour(TOUR_STEPS, "transactions");

    const prevBtn = document.getElementById("prev-page");
    const nextBtn = document.getElementById("next-page");
    if (prevBtn) prevBtn.addEventListener("click", () => changePage(-1));
    if (nextBtn) nextBtn.addEventListener("click", () => changePage(1));

    const monthSelect = document.getElementById("filter-month");
    if (monthSelect) monthSelect.value = currentMonth;
    loadAvailableYears();

    loadTransactions(currentYear, currentMonth);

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

// Usado pelo botão de ocultar valores (api.js) pra repintar a tela atual sem reload.
function refreshCurrentView() {
    loadTransactions(currentYear, currentMonth);
    loadCards();
}

async function loadTransactions(year, month) {
    const token = getToken();
    if (!token) {
        window.location.href = "index.html";
        return;
    }

    const tbody = document.getElementById("transactions-body");

    try {
        let query = `/api/transactions?year=${year}&month=${month}`;
        if (currentType) query += `&type=${currentType}`;
        if (currentCategoryFilter) query += `&categoryId=${currentCategoryFilter}`;

        const response = await apiFetch(query);

        if (!response.ok) throw new Error("Erro ao buscar transações");

        allTransactions = await response.json();
        currentPage = 1;
        renderTransactionsPage();

    } catch (error) {
        console.error(error);
        tbody.innerHTML = '<tr><td colspan="6" class="p-6 text-center text-red-600">Erro ao carregar dados.</td></tr>';
        document.getElementById("pagination").classList.add("hidden");
    }
}

// O filtro por cartão é aplicado aqui, em cima do que já foi buscado da API
// (allTransactions) — ano/mês/tipo/categoria continuam vindo por query param,
// mas cartão não precisa de outra chamada ao servidor.
function getVisibleTransactions() {
    if (!currentCardFilter) return allTransactions;
    return allTransactions.filter(t => t.card && String(t.card.id) === currentCardFilter);
}

function renderTransactionsPage() {
    const tbody = document.getElementById("transactions-body");
    const pagination = document.getElementById("pagination");
    const countLabel = document.getElementById("count-label");
    tbody.innerHTML = "";

    const visibleTransactions = getVisibleTransactions();

    if (countLabel) {
        countLabel.textContent = `${visibleTransactions.length} ${visibleTransactions.length === 1 ? "transação" : "transações"} em ${MONTHS_LONG[currentMonth - 1]} de ${currentYear}`;
    }

    if (visibleTransactions.length === 0) {
        tbody.innerHTML = '<tr><td colspan="6" class="p-8 text-center" style="color:var(--app-muted)">Nenhuma transação encontrada neste período.</td></tr>';
        pagination.classList.add("hidden");
        return;
    }

    const totalPages = Math.ceil(visibleTransactions.length / PAGE_SIZE);
    if (currentPage > totalPages) currentPage = totalPages;

    const start = (currentPage - 1) * PAGE_SIZE;
    const pageItems = visibleTransactions.slice(start, start + PAGE_SIZE);

    pageItems.forEach(t => {
        const tr = document.createElement("tr");
        tr.className = "table-row transition";

        const isIncome = t.type === 'INCOME';
        const typeLabel = isIncome ? 'Receita' : 'Despesa';
        const formattedDate = formatDate(t.date);
        const formattedValue = formatCurrency(t.amount);
        const symbol = isIncome ? '+' : '−';

        tr.innerHTML = `
            <td class="px-[18px] py-[13px] whitespace-nowrap" style="color:var(--app-muted)">${formattedDate}</td>
            <td class="px-[18px] py-[13px] font-semibold" style="color:var(--app-heading)">${escapeHtml(t.description)}</td>
            <td class="px-[18px] py-[13px]">
                <span class="category-pill text-[11px] font-semibold px-[9px] py-[3px] rounded-xl">${t.category ? escapeHtml(t.category.name) : '-'}</span>
                ${t.card ? `<span class="category-pill text-[11px] font-semibold px-[9px] py-[3px] rounded-xl ml-1 inline-flex items-center gap-1">${renderCardIcon(t.card.icon, t.card.name, "w-3.5 h-3.5")} ${escapeHtml(t.card.name)}</span>` : ''}
            </td>
            <td class="px-[18px] py-[13px]"><span class="${isIncome ? 'pill-income' : 'pill-expense'} text-[11px] font-bold px-[9px] py-[3px] rounded-xl">${typeLabel}</span></td>
            <td class="money px-[18px] py-[13px] text-right font-bold whitespace-nowrap" style="color:${isIncome ? 'var(--app-success)' : 'var(--app-heading)'}">
                ${symbol} R$ ${formattedValue}
            </td>
            <td class="px-[18px] py-[13px] text-center whitespace-nowrap">
                <button data-action="edit" title="Editar" aria-label="Editar transação"
                    class="icon-btn px-1.5 py-1 transition hover:!text-[var(--app-primary)]" style="color:var(--app-muted)">${ICON_EDIT}</button>
                <button onclick="deleteTransaction(${t.id})" title="Excluir" aria-label="Excluir transação"
                    class="icon-btn px-1.5 py-1 transition hover:!text-red-600" style="color:var(--app-muted)">${ICON_TRASH}</button>
            </td>
        `;

        // A transação inteira (descrição livre do usuário) vai por closure, não
        // serializada num onclick inline — escapeHtml não protege contexto de JS.
        tr.querySelector('[data-action="edit"]').onclick = () => openEditModal(t);

        tbody.appendChild(tr);
    });
    staggerRowEntrance(tbody, "ledger-row-table");

    if (totalPages > 1) {
        pagination.classList.remove("hidden");
        document.getElementById("page-info").textContent =
            `Página ${currentPage} de ${totalPages} (${visibleTransactions.length} transações)`;
        document.getElementById("prev-page").disabled = currentPage === 1;
        document.getElementById("next-page").disabled = currentPage === totalPages;
    } else {
        pagination.classList.add("hidden");
    }
}

function changePage(delta) {
    currentPage += delta;
    renderTransactionsPage();
}

async function deleteTransaction(id) {
    const transaction = allTransactions.find(t => t.id === id);
    const deletesWholePurchase = !!transaction && isFirstInstallment(transaction.description);

    const message = deletesWholePurchase
        ? "Esta é a parcela 1 de uma compra parcelada. Excluir ela também exclui TODAS as parcelas seguintes dessa compra. Deseja continuar?"
        : "Tem certeza que deseja excluir esta transação?";
    if (!confirm(message)) return;

    try {
        const response = await apiFetch(`/api/transactions/${id}`, {
            method: 'DELETE'
        });

        if (response.ok) {
            showToast(deletesWholePurchase ? "Compra parcelada excluída!" : "Transação excluída!", "success");
            loadTransactions(currentYear, currentMonth);
            loadCards();
        } else {
            showToast("Erro ao excluir.", "error");
        }
    } catch (error) {
        console.error(error);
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

function openEditModal(transaction) {
    openModal(transaction);
}

// Algumas tentativas: com o backend no plano gratuito do Render, a primeira
// chamada depois que ele "dorme" pode falhar, e sem categorias o modal de
// transação fica inutilizável até recarregar a página.
async function loadCategories(attempts = 3) {
    for (let i = 0; i < attempts; i++) {
        try {
            const response = await apiFetch(`/api/categories`);
            if (response.ok) {
                allCategories = await response.json();
                populateCategoryFilter();
                return true;
            }
        } catch (error) {
            console.error("Erro ao carregar categorias:", error);
            if (error.message === "Sessão expirada") return false; // já está indo para o login
        }
        if (i < attempts - 1) await new Promise(resolve => setTimeout(resolve, 1500 * (i + 1)));
    }
    return false;
}

// Garante uma única carga em andamento e avisa o usuário se ela falhar de vez.
let categoriesLoading = null;

function ensureCategories() {
    if (!categoriesLoading) {
        categoriesLoading = loadCategories().then(ok => {
            categoriesLoading = null;
            if (!ok) showToast("Não foi possível carregar as categorias. Tente de novo em instantes.", "error");
            return ok;
        });
    }
    return categoriesLoading;
}

function populateCategoryFilter() {
    const select = document.getElementById("filter-category");
    if (!select) return;

    select.innerHTML = '<option value="">Todas</option>';
    allCategories.forEach(c => {
        const option = document.createElement("option");
        option.value = c.id;
        option.text = `${c.icon || '📃'} ${c.name}`;
        select.appendChild(option);
    });
}

async function loadCards() {
    try {
        const response = await apiFetch(`/api/cards`);
        if (response.ok) {
            allCards = await response.json();
            populateCardSelect();
            populateCardFilter();
            renderCardsPanel();
        }
    } catch (error) {
        console.error("Erro ao carregar cartões:", error);
    }
}

function populateCardFilter() {
    const select = document.getElementById("filter-card");
    if (!select) return;

    const selected = select.value;
    select.innerHTML = '<option value="">Todos</option>';
    allCards.forEach(c => {
        const option = document.createElement("option");
        option.value = c.id;
        option.text = c.name;
        option.dataset.icon = c.icon || "";
        select.appendChild(option);
    });
    select.value = selected;
    initCardPicker("filter-card");
}

function populateCardSelect() {
    const select = document.getElementById("cardId");
    if (!select) return;

    const selected = select.value;
    select.innerHTML = '<option value="">Nenhum</option>';
    allCards.forEach(c => {
        const option = document.createElement("option");
        option.value = c.id;
        option.text = c.name;
        option.dataset.icon = c.icon || "";
        select.appendChild(option);
    });
    select.value = selected;
    initCardPicker("cardId");
}

function renderCardsPanel() {
    const panel = document.getElementById("cards-panel");
    if (!panel) return;

    if (allCards.length === 0) {
        panel.innerHTML = '<span class="text-xs" style="color:var(--app-muted)">Nenhum cartão cadastrado ainda.</span>';
        return;
    }

    panel.innerHTML = "";
    allCards.forEach(c => {
        const chip = document.createElement("div");
        chip.className = "flex items-center gap-2 pl-3 pr-2 py-2 rounded-lg cursor-pointer transition hover:bg-[var(--app-soft-hover)] w-full sm:w-auto";
        chip.style.background = "var(--app-soft)";
        chip.title = "Clique para editar";
        chip.onclick = () => openCardModal(c);

        const pendingMonth = parseFloat(c.pendingCurrentMonth) || 0;
        const pendingAll = parseFloat(c.pendingTotal) || 0;
        const hasPending = pendingAll > 0;
        const hasOlderPending = pendingAll > pendingMonth + 0.005;
        const monthColor = pendingMonth > 0 ? 'var(--app-danger)' : 'var(--app-muted)';

        const today = new Date();
        const monthOverride = closingOverrideFor(c, today.getFullYear(), today.getMonth() + 1);
        let closingText = c.closingDay ? ` · fecha dia ${c.closingDay}` : '';
        if (monthOverride) {
            closingText += c.closingDay
                ? ` (este mês: dia ${monthOverride.closingDay})`
                : ` · fecha dia ${monthOverride.closingDay} (só este mês)`;
        }

        chip.innerHTML = `
            ${renderCardIcon(c.icon, c.name, "w-5 h-5 text-base")}
            <div class="leading-tight min-w-0 flex-1">
                <div class="text-[12px] font-semibold truncate" style="color:var(--app-heading)">${escapeHtml(c.name)}</div>
                <div class="text-[11px] break-words" style="color:var(--app-muted)">Total: R$ ${formatCurrency(c.totalSpent)}${closingText}${c.dueDay ? ` · vence dia ${c.dueDay}` : ''}</div>
                <div class="text-[11px] font-semibold break-words" style="color:${monthColor}">Pendente (mês): R$ ${formatCurrency(c.pendingCurrentMonth)}</div>
                ${hasOlderPending ? `<div class="text-[11px] font-semibold break-words" style="color:var(--app-danger)">Pendente (total): R$ ${formatCurrency(c.pendingTotal)}</div>` : ''}
            </div>
            ${hasPending ? `<button title="Pagar fatura" class="pay-invoice-btn ml-1 px-2 py-1 rounded-md text-[11px] font-semibold transition flex-shrink-0" style="background:var(--app-primary);color:#fff">Pagar</button>` : ''}
            <button title="Excluir cartão" aria-label="Excluir cartão" class="delete-card-btn icon-btn ml-1 transition hover:!text-red-600 flex-shrink-0" style="color:var(--app-muted)">${ICON_CLOSE}</button>
        `;

        const payBtn = chip.querySelector(".pay-invoice-btn");
        if (payBtn) {
            payBtn.onclick = (event) => {
                event.stopPropagation();
                openPayInvoiceModal(c);
            };
        }
        chip.querySelector(".delete-card-btn").onclick = (event) => {
            event.stopPropagation();
            deleteCard(c.id);
        };
        panel.appendChild(chip);
    });
}

function populateCardBankSelect() {
    const select = document.getElementById("cardBankSelect");
    if (!select) return;

    KNOWN_BANKS.forEach(bank => {
        const option = document.createElement("option");
        option.value = bank.domain;
        option.text = bank.name;
        select.appendChild(option);
    });
}

// Quando um banco é escolhido, o ícone salvo passa a ser o domínio dele (usado
// pra buscar a logo real); "Personalizado" volta a liberar o campo de emoji.
function onCardBankChange() {
    const bankSelect = document.getElementById("cardBankSelect");
    const iconInput = document.getElementById("cardIcon");

    if (bankSelect.value) {
        iconInput.value = bankSelect.value;
        iconInput.classList.add("hidden");
    } else {
        iconInput.value = "";
        iconInput.classList.remove("hidden");
    }
}

function openCardModal(card = null) {
    document.getElementById("cardModal").classList.remove("hidden");
    clearFieldErrors(["cardName", "cardMonthClosingDay"]);
    const bankSelect = document.getElementById("cardBankSelect");
    const iconInput = document.getElementById("cardIcon");
    const monthSection = document.getElementById("cardMonthClosingSection");
    const monthInput = document.getElementById("cardMonthClosingDay");

    if (card) {
        editingCardId = card.id;
        document.getElementById("cardModalTitle").innerText = "Editar Cartão";
        document.getElementById("cardName").value = card.name;
        document.getElementById("cardClosingDay").value = card.closingDay || "";
        document.getElementById("cardDueDay").value = card.dueDay || "";

        const bank = findBankByDomain(card.icon);
        bankSelect.value = bank ? bank.domain : "";
        iconInput.value = bank ? "" : (card.icon || "");
        iconInput.classList.toggle("hidden", !!bank);

        // Ajuste de fechamento só do mês atual — só faz sentido num cartão que
        // já existe (um cartão novo ainda não tem compra nenhuma pra reposicionar).
        const today = new Date();
        const override = closingOverrideFor(card, today.getFullYear(), today.getMonth() + 1);
        editingCardMonthOverride = override ? override.closingDay : null;
        document.getElementById("cardMonthClosingLabel").textContent =
            `${MONTHS_LONG[today.getMonth()]} de ${today.getFullYear()}`;
        monthInput.value = editingCardMonthOverride || "";
        monthSection.classList.remove("hidden");
    } else {
        editingCardId = null;
        editingCardMonthOverride = null;
        document.getElementById("cardModalTitle").innerText = "Novo Cartão";
        document.getElementById("cardName").value = "";
        bankSelect.value = "";
        iconInput.value = "";
        iconInput.classList.remove("hidden");
        document.getElementById("cardClosingDay").value = "";
        document.getElementById("cardDueDay").value = "";
        monthInput.value = "";
        monthSection.classList.add("hidden");
    }
}

function closeCardModal() {
    document.getElementById("cardModal").classList.add("hidden");
}

async function saveCard() {
    const name = document.getElementById("cardName").value;
    // Com um banco escolhido, o campo de emoji fica vazio (e escondido) — o
    // ícone salvo é o domínio do banco. Ler só o campo de emoji fazia qualquer
    // edição de um cartão com logo trocá-lo silenciosamente por 💳.
    const icon = document.getElementById("cardBankSelect").value
        || document.getElementById("cardIcon").value
        || "💳";
    const closingDayValue = document.getElementById("cardClosingDay").value;
    const closingDay = closingDayValue ? parseInt(closingDayValue, 10) : null;
    const dueDayValue = document.getElementById("cardDueDay").value;
    const dueDay = dueDayValue ? parseInt(dueDayValue, 10) : null;
    const monthOverrideValue = document.getElementById("cardMonthClosingDay").value;
    const monthOverride = monthOverrideValue ? parseInt(monthOverrideValue, 10) : null;

    const isValid = validateFields([
        { id: "cardName", valid: !!name, message: "Digite um nome para o cartão." },
        {
            id: "cardMonthClosingDay",
            valid: monthOverride === null || (monthOverride >= 1 && monthOverride <= 31),
            message: "Use um dia de 1 a 31."
        }
    ]);
    if (!isValid) return;

    try {
        const response = editingCardId
            ? await apiFetch(`/api/cards/${editingCardId}`, {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ name, icon, closingDay, dueDay })
            })
            : await apiFetch(`/api/cards`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ name, icon, closingDay, dueDay })
            });

        if (response.ok) {
            let overrideChanged = false;

            // Ajuste do mês atual: só chama a API se mudou em relação ao que já
            // estava salvo (vazio = voltar ao dia padrão do cartão).
            if (editingCardId && monthOverride !== editingCardMonthOverride) {
                const today = new Date();
                const year = today.getFullYear();
                const month = today.getMonth() + 1;

                const overrideResponse = monthOverride === null
                    ? await apiFetch(`/api/cards/${editingCardId}/closing-overrides?year=${year}&month=${month}`, {
                        method: "DELETE"
                    })
                    : await apiFetch(`/api/cards/${editingCardId}/closing-overrides`, {
                        method: "PUT",
                        headers: { "Content-Type": "application/json" },
                        body: JSON.stringify({ year, month, closingDay: monthOverride })
                    });

                if (overrideResponse.ok) {
                    overrideChanged = true;
                } else {
                    const err = await overrideResponse.json().catch(() => ({}));
                    showToast("Cartão salvo, mas o ajuste do mês falhou: " + (err.message || "tente de novo."), "error");
                }
            }

            showToast(editingCardId ? "Cartão atualizado com sucesso!" : "Cartão criado com sucesso!", "success");
            closeCardModal();
            await loadCards();
            // Mudar o fechamento reposiciona compras entre faturas/meses.
            if (overrideChanged) loadTransactions(currentYear, currentMonth);
        } else {
            const err = await response.json();
            showToast("Erro: " + (err.message || "Falha ao salvar cartão."), "error");
        }
    } catch (error) {
        console.error("Erro:", error);
    }
}

async function deleteCard(id) {
    if (!confirm("Tem certeza que deseja excluir este cartão? As transações vinculadas continuarão existindo, apenas sem cartão associado.")) return;

    try {
        const response = await apiFetch(`/api/cards/${id}`, { method: "DELETE" });
        if (response.ok) {
            showToast("Cartão excluído!", "success");
            await loadCards();
            loadTransactions(currentYear, currentMonth);
        } else {
            showToast("Erro ao excluir cartão.", "error");
        }
    } catch (error) {
        console.error(error);
    }
}

async function openPayInvoiceModal(card) {
    activeInvoiceCard = card;
    document.getElementById("payInvoiceModalTitle").innerText = `Faturas pendentes — ${card.name}`;
    document.getElementById("payInvoiceModal").classList.remove("hidden");
    await loadPendingInvoicesList();
}

function closePayInvoiceModal() {
    document.getElementById("payInvoiceModal").classList.add("hidden");
    activeInvoiceCard = null;
}

async function loadPendingInvoicesList() {
    const container = document.getElementById("pending-invoices-list");
    if (!activeInvoiceCard) return;

    container.innerHTML = '<p class="text-sm text-center" style="color:var(--app-muted)">Carregando...</p>';

    try {
        const response = await apiFetch(`/api/cards/${activeInvoiceCard.id}/invoices`);
        if (!response.ok) throw new Error("Falha ao buscar faturas");

        const invoices = await response.json();

        if (invoices.length === 0) {
            container.innerHTML = '<p class="text-sm text-center" style="color:var(--app-muted)">Nenhuma fatura pendente 🎉</p>';
            return;
        }

        container.innerHTML = "";
        invoices.forEach(inv => {
            const row = document.createElement("div");
            row.className = "flex items-center justify-between gap-2 px-3 py-2.5 rounded-lg";
            row.style.background = "var(--app-soft)";
            row.innerHTML = `
                <div class="min-w-0">
                    <div class="text-[13px] font-semibold truncate" style="color:var(--app-heading)">${MONTHS_LONG[inv.month - 1]} de ${inv.year}</div>
                    <div class="money text-[12px]" style="color:var(--app-muted)">R$ ${formatCurrency(inv.total)}</div>
                    ${Number(inv.borrowedAmount) > 0 ? `<div class="text-[11px] font-medium" style="color:var(--app-muted)">R$ ${formatCurrency(inv.borrowedAmount)} emprestado${inv.borrowedFrom ? ` (${escapeHtml(inv.borrowedFrom)})` : ""}</div>` : ""}
                </div>
                <button class="app-button px-3 py-1.5 rounded-lg text-[12px] font-semibold transition flex-shrink-0 whitespace-nowrap">Marcar como paga</button>
            `;
            row.querySelector("button").onclick = () => payInvoice(inv.year, inv.month);
            container.appendChild(row);
        });
    } catch (error) {
        console.error(error);
        container.innerHTML = '<p class="text-sm text-center text-red-600">Erro ao carregar faturas.</p>';
    }
}

async function payInvoice(year, month) {
    const paidDate = new Date().toISOString().split("T")[0];

    try {
        const response = await apiFetch(`/api/cards/${activeInvoiceCard.id}/invoices/pay`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ year, month, paidDate })
        });

        if (response.ok) {
            showToast("Fatura marcada como paga!", "success");
            await loadCards();
            await loadPendingInvoicesList();
            checkDueReminders();
        } else {
            const err = await response.json();
            showToast("Erro: " + (err.message || "Falha ao registrar pagamento."), "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}

async function loadAvailableYears() {
    const yearSelect = document.getElementById("filter-year");
    if (!yearSelect) return;

    const fillFallback = () => {
        yearSelect.innerHTML = "";
        const option = document.createElement("option");
        option.value = currentYear;
        option.text = currentYear;
        yearSelect.appendChild(option);
    };

    try {
        const response = await apiFetch(`/api/transactions/years`);
        if (!response.ok) {
            fillFallback();
            return;
        }

        const years = await response.json();
        yearSelect.innerHTML = "";

        if (years.length === 0) {
            fillFallback();
        } else {
            years.forEach(year => {
                const option = document.createElement("option");
                option.value = year;
                option.text = year;
                yearSelect.appendChild(option);
            });
            if (!years.includes(currentYear)) currentYear = years[0];
        }

        yearSelect.value = currentYear;
    } catch (error) {
        console.error("Erro ao carregar anos:", error);
        fillFallback();
    }
}

function applyTransactionFilters() {
    currentYear = parseInt(document.getElementById("filter-year").value);
    currentMonth = parseInt(document.getElementById("filter-month").value);
    currentType = document.getElementById("filter-type").value;
    currentCategoryFilter = document.getElementById("filter-category").value;
    currentCardFilter = document.getElementById("filter-card").value;
    loadTransactions(currentYear, currentMonth);
}

function openModal(transaction = null) {
    const modal = document.getElementById("modal");
    modal.classList.remove("hidden");
    clearFieldErrors(["description", "amount", "date", "categoryId", "installmentCount"]);

    const toggleRow = document.getElementById("installmentToggleRow");
    const installmentCheckbox = document.getElementById("isInstallment");
    installmentCheckbox.checked = false;
    document.getElementById("installmentFields").classList.add("hidden");
    document.getElementById("installmentCount").value = 2;

    const installmentBadge = document.getElementById("installmentBadge");
    if (installmentBadge) installmentBadge.classList.add("hidden");

    if (transaction) {
        editingTransactionId = transaction.id;
        document.getElementById("modal-title").innerText = "Editar Transação";
        document.getElementById("description").value = transaction.description;
        document.getElementById("amount").value = formatCurrency(transaction.amount);
        document.getElementById("date").value = transaction.date;
        document.getElementById("type").value = transaction.type;
        if (toggleRow) toggleRow.classList.add("hidden");

        if (installmentBadge && transaction.installmentIndex != null && transaction.installmentTotal != null) {
            document.getElementById("installmentBadgeText").textContent =
                `${transaction.installmentIndex + 1}/${transaction.installmentTotal}`;
            installmentBadge.classList.remove("hidden");
        }

        filterCategoriesByType();

        setTimeout(() => {
            if (transaction.category) {
                document.getElementById("categoryId").value = transaction.category.id;
            }
            document.getElementById("cardId").value = transaction.card ? transaction.card.id : "";
            renderCardPickerTrigger("cardId");
            updateInvoicePreview();
        }, 50);

    } else {
        editingTransactionId = null;
        document.getElementById("modal-title").innerText = "Nova Transação";
        document.getElementById("description").value = "";
        document.getElementById("amount").value = "";
        document.getElementById("date").valueAsDate = new Date();
        document.getElementById("type").value = "EXPENSE";
        document.getElementById("cardId").value = "";
        renderCardPickerTrigger("cardId");
        if (toggleRow) toggleRow.classList.remove("hidden");
        filterCategoriesByType();
    }
}

function closeModal() {
    document.getElementById("modal").classList.add("hidden");
}

// Abre já no tipo escolhido na transação (despesa/receita), que é o que quase
// sempre se quer ao criar uma categoria a partir daqui.
function openCategoryModal() {
    document.getElementById("categoryModal").classList.remove("hidden");
    clearFieldErrors(["catName"]);
    document.getElementById("catName").value = "";
    document.getElementById("catIcon").value = "";
    document.getElementById("catType").value = document.getElementById("type").value;
}

function closeCategoryModal() {
    document.getElementById("categoryModal").classList.add("hidden");
}

async function createCategory() {
    const name = document.getElementById("catName").value.trim();
    const type = document.getElementById("catType").value;
    const icon = document.getElementById("catIcon").value || "📃";

    const isDuplicate = !!name && allCategories.some(c =>
        c.type === type && c.name.trim().toLowerCase() === name.toLowerCase()
    );

    const isValid = validateFields([
        {
            id: "catName",
            valid: !!name && !isDuplicate,
            message: !name ? "Digite um nome para a categoria." : "Você já tem uma categoria com esse nome."
        }
    ]);
    if (!isValid) return;

    try {
        const response = await apiFetch(`/api/categories`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name, type, icon })
        });

        if (response.ok) {
            const created = await response.json();
            showToast("Categoria criada com sucesso!", "success");
            closeCategoryModal();
            await loadCategories();

            // Deixa a categoria nova já selecionada na transação em andamento.
            document.getElementById("type").value = type;
            filterCategoriesByType();
            if (created && created.id != null) {
                document.getElementById("categoryId").value = created.id;
            }
        } else {
            const err = await response.json();
            showToast(err.message || "Erro ao criar categoria.", "error");
        }
    } catch (error) {
        console.error("Erro:", error);
        showToast("Erro de conexão.", "error");
    }
}

function filterCategoriesByType() {
    const selectedType = document.getElementById("type").value;
    const select = document.getElementById("categoryId");

    updateInstallmentToggleVisibility(!!editingTransactionId);
    select.innerHTML = "";

    const filtered = allCategories.filter(c => c.type === selectedType);

    if (filtered.length === 0) {
        const option = document.createElement("option");
        option.disabled = true;
        option.selected = true;

        // Lista vazia = a carga inicial falhou (ou ainda não terminou): tenta de
        // novo agora e refaz o filtro quando chegar, em vez de ficar "sem categorias".
        if (allCategories.length === 0) {
            option.text = "Carregando categorias...";
            select.appendChild(option);
            ensureCategories().then(ok => {
                if (ok && allCategories.length > 0) filterCategoriesByType();
            });
            return;
        }

        option.text = "Nenhuma categoria deste tipo";
        select.appendChild(option);
        return;
    }

    filtered.forEach(c => {
        const option = document.createElement("option");
        option.value = c.id;
        option.text = `${c.icon || '📃'} ${c.name}`;
        select.appendChild(option);
    });

    const cardFieldRow = document.getElementById("cardFieldRow");
    if (cardFieldRow) cardFieldRow.classList.toggle("hidden", selectedType !== "EXPENSE");
    updateInvoicePreview();
}

function updateInvoicePreview() {
    const hint = document.getElementById("cardInvoiceHint");
    if (!hint) return;

    const cardId = document.getElementById("cardId").value;
    const dateStr = document.getElementById("date").value;

    if (!cardId || !dateStr) {
        hint.innerHTML = "&nbsp;";
        return;
    }

    const card = allCards.find(c => String(c.id) === String(cardId));
    if (!card) {
        hint.innerHTML = "&nbsp;";
        return;
    }

    const [y, m, d] = dateStr.split("-").map(Number);
    const closingDay = effectiveClosingDay(card, y, m);
    if (!closingDay) {
        hint.innerHTML = "&nbsp;";
        return;
    }

    let targetYear = y, targetMonth = m;
    if (d >= closingDay) {
        targetMonth += 1;
        if (targetMonth > 12) { targetMonth = 1; targetYear += 1; }
    }

    hint.textContent = `📅 Cai na fatura de ${MONTHS_LONG[targetMonth - 1]} de ${targetYear}`;
}

async function createTransaction() {
    const description = document.getElementById("description").value;
    const amount = parseCurrencyInput(document.getElementById("amount").value);
    const date = document.getElementById("date").value;
    const type = document.getElementById("type").value;
    const categoryId = document.getElementById("categoryId").value;
    const cardIdValue = document.getElementById("cardId").value;
    const cardId = cardIdValue ? parseInt(cardIdValue, 10) : null;

    const installmentCheckbox = document.getElementById("isInstallment");
    const isInstallment = !editingTransactionId && type === "EXPENSE" && installmentCheckbox && installmentCheckbox.checked;
    const installmentCount = isInstallment ? parseInt(document.getElementById("installmentCount").value, 10) : 1;

    const isValid = validateFields([
        { id: "description", valid: !!description, message: "Digite uma descrição." },
        { id: "amount", valid: amount > 0, message: "Informe um valor válido." },
        { id: "date", valid: !!date, message: "Selecione uma data." },
        { id: "categoryId", valid: !!categoryId, message: "Selecione uma categoria." },
        ...(isInstallment ? [{ id: "installmentCount", valid: installmentCount >= 2, message: "Informe pelo menos 2 parcelas." }] : [])
    ]);
    if (!isValid) return;

    const saveBtn = document.getElementById("saveTransactionBtn");
    const originalText = saveBtn.innerText;

    try {
        if (editingTransactionId) {
            const body = { description, amount, date, type, categoryId, cardId };
            const response = await apiFetch(`/api/transactions/${editingTransactionId}`, {
                method: "PUT",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(body)
            });

            if (response.ok) {
                showToast("Transação atualizada!", "success");
                closeModal();
                loadTransactions(currentYear, currentMonth);
                loadCards();
            } else {
                const err = await response.json();
                showToast("Erro: " + (err.message || "Falha ao salvar."), "error");
            }
            return;
        }

        if (isInstallment) {
            // O valor informado é o TOTAL da compra — divide em parcelas cujo
            // valor exato em centavos some de volta ao total (o centavo que
            // sobra da divisão vai pras últimas parcelas).
            const installmentAmounts = splitIntoInstallments(amount, installmentCount);

            saveBtn.disabled = true;
            let sucesso = 0;
            for (let i = 0; i < installmentCount; i++) {
                saveBtn.innerText = `Criando parcela ${i + 1}/${installmentCount}...`;
                const parcelaDescricao = `${description} (${i + 1}/${installmentCount})`;
                // A data continua sendo a data real da compra em todas as
                // parcelas — quem desloca a parcela pra fatura certa é o
                // installmentIndex, calculado no backend, sem mexer na data.
                const response = await apiFetch(`/api/transactions`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ description: parcelaDescricao, amount: installmentAmounts[i], date, type, categoryId, cardId, installmentIndex: i, installmentTotal: installmentCount })
                });
                if (response.ok) sucesso++;
            }

            if (sucesso === installmentCount) {
                showToast(`${installmentCount} parcelas criadas!`, "success");
            } else {
                showToast(`Criadas ${sucesso} de ${installmentCount} parcelas — confira a lista de transações.`, "error");
            }
            closeModal();
            loadTransactions(currentYear, currentMonth);
            loadCards();
            return;
        }

        const response = await apiFetch(`/api/transactions`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ description, amount, date, type, categoryId, cardId })
        });

        if (response.ok) {
            showToast("Transação criada!", "success");
            closeModal();
            loadTransactions(currentYear, currentMonth);
            loadCards();
        } else {
            const err = await response.json();
            showToast("Erro: " + (err.message || "Falha ao salvar."), "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    } finally {
        saveBtn.disabled = false;
        saveBtn.innerText = originalText;
    }
}

function logout() {
    localStorage.removeItem("token");
    window.location.href = "index.html";
}
