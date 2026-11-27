async function doReset() {
    const urlParams = new URLSearchParams(window.location.search);
    const token = urlParams.get('token');

    const newPassword = document.getElementById('newPass').value;

    if (!token) {
        showToast("Link inválido ou expirado. Solicite novamente.", "error");
        return;
    }

    const regex = /^(?=.*[A-Za-z])(?=.*\d)(?=.*[@$!%*#?&])[A-Za-z\d@$!%*#?&]{8,}$/;

    const isValid = validateFields([
        { id: "newPass", valid: regex.test(newPassword), message: "Mín. 8 caracteres, com letra, número e caractere especial (@$!%*#?&)." }
    ]);
    if (!isValid) return;

    const btn = document.querySelector('button');
    const originalText = btn.textContent;
    btn.textContent = "Salvando...";
    btn.disabled = true;

    try {
        // O token vai no corpo (não na query string) pra não parar em logs de
        // acesso e histórico de proxies.
        const response = await fetch(`${API_URL}/api/auth/reset-password`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({ token, newPassword })
        });

        if (response.ok) {
            showToast("Senha alterada com sucesso! Faça login agora.", "success");
            setTimeout(() => { window.location.href = "index.html"; }, 1500);
        } else {
            let errorMsg = "Não foi possível redefinir a senha.";
            try {
                const data = await response.json();
                if (data && data.message) errorMsg = data.message;
            } catch (e) { /* corpo não é JSON: mantém a mensagem padrão */ }
            showToast("Erro: " + errorMsg, "error");
        }
    } catch (error) {
        console.error(error);
        showToast("Erro de conexão.", "error");
    } finally {
        btn.textContent = originalText;
        btn.disabled = false;
    }
}
