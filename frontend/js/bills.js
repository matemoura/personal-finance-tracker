let allBills = [];
let allCategories = [];
let currentFilter = "ALL";
let activePayBillId = null;
let editingBillId = null;

const TOUR_STEPS = [
    {
        selector: ".grid.grid-cols-1.md\\:grid-cols-3",
        title: "Resumo das contas",
        text: "Veja de relance quanto está pendente, atrasado e já pago no período."
    },
    {
        selector: "#bills-filter-bar",
        title: "Filtrar por status",
        text: "Filtre a lista pra ver só as contas pendentes, atrasadas ou já pagas."
    },
    {
        selector: "button[onclick='openBillModal()']",
        title: "Nova Conta a Pagar",
        text: "Registre uma despesa futura com data de vencimento. Ela some da lista de \"pendentes\" só quando você marcar como paga — e aí sim vira uma transação de verdade."
    },
    {
        selector: "#bills-body",
        title: "Suas contas",
        text: "Numa conta ainda não paga, você pode marcá-la como paga (o que cria a transação), editar ou excluir. Depois de paga, ela fica só como registro."
    }
];

document.addEventListener("DOMContentLoaded", () => {
    loadUserData();
    setupSettingsEvents();
    document.querySelector('.filter-pill[data-filter="ALL"]').classList.add("filter-active");
    loadCategories();
    loadBills();
    setupMoneyInput_billAmount();
    initPageTour(TOUR_STEPS, "bills");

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

// ---------- Máscara de valor monetário ----------
function setupMoneyInput_billAmount() {
    const input = document.getElementById("billAmount");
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

// ---------- Categorias (para o select do modal) ----------

async function loadCategories() {
    try {
        const response = await apiFetch(`/api/categories`);
        if (response.ok) {
            allCategories = await response.json();
            populateBillCategorySelect();
        }
    } catch (error) {
        console.error("Erro ao carregar categorias:", error);
    }
}

function populateBillCategorySelect() {
    const select = document.getElementById("billCategoryId");
    if (!select) return;

    select.innerHTML = '<option value="" disabled selected>Selecione...</option>';
    allCategories.filter(c => c.type === "EXPENSE").forEach(c => {
        const option = document.createElement("option");
        option.value = c.id;
        option.text = `${c.icon || '📃'} ${c.name}`;
        select.appendChild(option);
    });
}

// ---------- Contas a Pagar ----------

// Usado pelo botão de ocultar valores (api.js) pra repintar a tela atual sem reload.
function refreshCurrentView() {
    loadBills();
}

async function loadBills() {
    const tbody = document.getElementById("bills-body");
    try {
        const response = await apiFetch("/api/bills");
        if (!response.ok) throw new Error("Falha ao buscar contas");

        allBills = await response.json();
        renderSummary();
        renderBills();
    } catch (error) {
        console.error(error);
        tbody.innerHTML = '<tr><td colspan="7" class="p-6 text-center text-red-600">Erro ao carregar contas.</td></tr>';
    }
}

function renderSummary() {
    const totals = { PENDING: 0, OVERDUE: 0, PAID: 0 };
    const counts = { PENDING: 0, OVERDUE: 0, PAID: 0 };

    allBills.forEach(b => {
        totals[b.status] = (totals[b.status] || 0) + b.amount;
        counts[b.status] = (counts[b.status] || 0) + 1;
    });

    animateCount(document.getElementById("summary-total-pending"), totals.PENDING);
    animateCount(document.getElementById("summary-total-overdue"), totals.OVERDUE);
    animateCount(document.getElementById("summary-total-paid"), totals.PAID);

    document.getElementById("summary-count-pending").textContent = counts.PENDING > 0 ? `${counts.PENDING} conta${counts.PENDING > 1 ? "s" : ""}` : "Nenhuma";
    document.getElementById("summary-count-overdue").textContent = counts.OVERDUE > 0 ? `${counts.OVERDUE} conta${counts.OVERDUE > 1 ? "s" : ""}` : "Nenhuma";
    document.getElementById("summary-count-paid").textContent = counts.PAID > 0 ? `${counts.PAID} conta${counts.PAID > 1 ? "s" : ""}` : "Nenhuma";
}

function setStatusFilter(filter) {
    currentFilter = filter;
    document.querySelectorAll(".filter-pill").forEach(btn => {
        btn.classList.toggle("filter-active", btn.dataset.filter === filter);
    });
    renderBills();
}

const STATUS_LABELS = { PENDING: "Pendente", OVERDUE: "Atrasada", PAID: "Paga" };
const STATUS_CLASSES = { PENDING: "pill-partial", OVERDUE: "pill-expense", PAID: "pill-income" };

function renderBills() {
    const tbody = document.getElementById("bills-body");
    tbody.innerHTML = "";

    const filtered = currentFilter === "ALL"
        ? allBills
        : allBills.filter(b => b.status === currentFilter);

    if (filtered.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" class="p-8 text-center" style="color:var(--app-muted)">Nenhuma conta encontrada.</td></tr>';
        return;
    }

    filtered.forEach(bill => {
        const tr = document.createElement("tr");
        tr.className = "table-row transition";

        const statusLabel = STATUS_LABELS[bill.status] || bill.status;
        const statusClass = STATUS_CLASSES[bill.status] || "category-pill";
        const isPaid = bill.status === "PAID";

        // Parte da conta que veio de empréstimos vinculados: o resto sai do saldo.
        const borrowed = Number(bill.borrowedAmount) || 0;
        const fundingNote = borrowed > 0
            ? `<div class="text-[11px] font-medium mt-0.5" style="color:var(--app-muted)">R$ ${formatCurrency(borrowed)} emprestado${bill.borrowedFrom ? ` (${escapeHtml(bill.borrowedFrom)})` : ""}${borrowed < Number(bill.amount) ? ` + R$ ${formatCurrency(Number(bill.amount) - borrowed)} do seu saldo` : ""}</div>`
            : "";

        tr.innerHTML = `
            <td class="px-[18px] py-[13px] font-semibold" style="color:var(--app-heading)">${escapeHtml(bill.description)}${fundingNote}</td>
            <td class="px-[18px] py-[13px]">
                <span class="category-pill text-[11px] font-semibold px-[9px] py-[3px] rounded-xl">${escapeHtml(bill.categoryIcon) || '📃'} ${escapeHtml(bill.categoryName)}</span>
            </td>
            <td class="px-[18px] py-[13px] whitespace-nowrap" style="color:var(--app-muted)">${formatDate(bill.dueDate)}</td>
            <td class="px-[18px] py-[13px] whitespace-nowrap" style="color:var(--app-muted)">${formatDate(bill.paidDate)}</td>
            <td class="money px-[18px] py-[13px] text-right font-bold whitespace-nowrap" style="color:var(--app-heading)">R$ ${formatCurrency(bill.amount)}</td>
            <td class="px-[18px] py-[13px]"><span class="${statusClass} text-[11px] font-bold px-[9px] py-[3px] rounded-xl">${statusLabel}</span></td>
            <td class="px-[18px] py-[13px] text-center whitespace-nowrap">
                ${isPaid ? "" : `<button data-action="pay"
                    class="icon-btn px-1.5 py-1 transition hover:!text-[var(--app-primary)]" title="Marcar como pago" aria-label="Marcar conta como paga" style="color:var(--app-muted)">${ICON_CHECK}</button>`}
                ${isPaid ? "" : `<button onclick="openBillModal(${bill.id})" title="Editar"
                    class="icon-btn px-1.5 py-1 transition hover:!text-[var(--app-primary)]" style="color:var(--app-muted)" aria-label="Editar conta">${ICON_EDIT}</button>`}
                ${isPaid ? "" : `<button onclick="deleteBill(${bill.id})" title="Excluir"
                    class="icon-btn px-1.5 py-1 transition hover:!text-red-600" style="color:var(--app-muted)" aria-label="Excluir conta">${ICON_TRASH}</button>`}
            </td>
        `;

        // A descrição é texto livre do usuário: passa por closure em vez de ser
        // embutida num onclick inline (escapeHtml não protege contexto de JS —
        // o navegador decodifica &#39; de volta pra ' antes de executar).
        const payBtn = tr.querySelector('[data-action="pay"]');
        if (payBtn) payBtn.onclick = () => openPayBillModal(bill.id, bill.description, bill.amount);

        tbody.appendChild(tr);
    });
    staggerRowEntrance(tbody, "ledger-row-table");
}

// Sem argumento, abre o modal pra uma conta nova; com o id de uma conta, abre
// pra editá-la (só contas ainda não pagas têm o botão de editar).
function openBillModal(billId = null) {
    document.getElementById("billModal").classList.remove("hidden");
    clearFieldErrors(["billDescription", "billAmount", "billDueDate", "billCategoryId"]);

    const bill = billId !== null ? allBills.find(b => b.id === billId) : null;

    if (bill) {
        editingBillId = bill.id;
        document.getElementById("billModalTitle").innerText = "Editar Conta a Pagar";
        document.getElementById("billDescription").value = bill.description;
        document.getElementById("billAmount").value = formatCurrency(bill.amount);
        document.getElementById("billDueDate").value = bill.dueDate;
        document.getElementById("billCategoryId").value = bill.categoryId;
    } else {
        editingBillId = null;
        document.getElementById("billModalTitle").innerText = "Nova Conta a Pagar";
        document.getElementById("billDescription").value = "";
        document.getElementById("billAmount").value = "";
        document.getElementById("billDueDate").valueAsDate = new Date();
        document.getElementById("billCategoryId").value = "";
    }
}

function closeBillModal() {
    document.getElementById("billModal").classList.add("hidden");
}

async function saveBill() {
    const description = document.getElementById("billDescription").value;
    const amount = parseCurrencyInput(document.getElementById("billAmount").value);
    const dueDate = document.getElementById("billDueDate").value;
    const categoryId = document.getElementById("billCategoryId").value;

    const isValid = validateFields([
        { id: "billDescription", valid: !!description, message: "Digite uma descrição." },
        { id: "billAmount", valid: amount > 0, message: "Informe um valor válido." },
        { id: "billDueDate", valid: !!dueDate, message: "Selecione a data de vencimento." },
        { id: "billCategoryId", valid: !!categoryId, message: "Selecione uma categoria." }
    ]);
    if (!isValid) return;

    const isEditing = editingBillId !== null;

    try {
        const response = await apiFetch(isEditing ? `/api/bills/${editingBillId}` : "/api/bills", {
            method: isEditing ? "PUT" : "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ description, amount, dueDate, categoryId: parseInt(categoryId, 10) })
        });

        if (response.ok) {
            showToast(isEditing ? "Conta atualizada!" : "Conta registrada!", "success");
            closeBillModal();
            loadBills();
        } else {
            const err = await response.json();
            showToast("Erro: " + (err.message || "Falha ao salvar."), "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}

function openPayBillModal(billId, description, amount) {
    activePayBillId = billId;
    document.getElementById("payBillContext").innerText =
        `${description} — R$ ${formatCurrency(amount)}`;
    document.getElementById("payBillDate").valueAsDate = new Date();
    document.getElementById("payBillModal").classList.remove("hidden");
}

function closePayBillModal() {
    document.getElementById("payBillModal").classList.add("hidden");
    activePayBillId = null;
}

async function submitPayBill() {
    const paidDate = document.getElementById("payBillDate").value;

    if (!paidDate) {
        showToast("Informe a data do pagamento!", "error");
        return;
    }

    const btn = document.getElementById("confirmPayBillBtn");
    const originalText = btn.innerText;

    try {
        btn.disabled = true;
        const response = await apiFetch(`/api/bills/${activePayBillId}/pay`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ paidDate })
        });

        if (response.ok) {
            stampConfirmation("bill-stamp-mark", () => {
                showToast("Conta marcada como paga!", "success");
                closePayBillModal();
                loadBills();
                checkDueReminders();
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

async function deleteBill(id) {
    if (!confirm("Tem certeza que deseja excluir esta conta?")) return;

    try {
        const response = await apiFetch(`/api/bills/${id}`, { method: "DELETE" });

        if (response.ok) {
            showToast("Conta excluída!", "success");
            loadBills();
        } else {
            showToast("Erro ao excluir.", "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    }
}
