(() => {
  const triggers = document.querySelectorAll('[data-open-password-recovery]');
  if (!triggers.length) return;

  const dialog = document.createElement('dialog');
  dialog.className = 'password-recovery-dialog';
  dialog.setAttribute('aria-labelledby', 'recoveryTitle');
  dialog.innerHTML = `
    <button class="password-recovery-close" type="button" aria-label="Cerrar">&times;</button>
    <span class="password-recovery-eyebrow">Seguridad de cuenta</span>
    <h2 id="recoveryTitle">Recuperar contraseña</h2>
    <p class="password-recovery-intro">Te enviaremos un código de seis dígitos válido durante 10 minutos.</p>
    <form id="recoveryRequestForm">
      <label>Correo de tu cuenta<input id="recoveryEmail" type="email" required maxlength="150" autocomplete="email"></label>
      <button class="password-recovery-submit" type="submit">Enviar código</button>
    </form>
    <form id="recoveryResetForm" hidden>
      <label>Código de seis dígitos<input id="recoveryCode" inputmode="numeric" pattern="[0-9]{6}" minlength="6" maxlength="6" autocomplete="one-time-code" required></label>
      <label>Nueva contraseña<input id="recoveryNewPassword" type="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
      <label>Confirmar nueva contraseña<input id="recoveryConfirmPassword" type="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
      <button class="password-recovery-submit" type="submit">Cambiar contraseña</button>
      <button class="password-recovery-secondary" id="recoveryChangeEmail" type="button">Usar otro correo</button>
    </form>
    <p class="password-recovery-message" id="recoveryMessage" role="status" aria-live="polite"></p>
  `;
  document.body.append(dialog);

  const requestForm = dialog.querySelector('#recoveryRequestForm');
  const resetForm = dialog.querySelector('#recoveryResetForm');
  const emailInput = dialog.querySelector('#recoveryEmail');
  const message = dialog.querySelector('#recoveryMessage');
  const closeDialog = () => dialog.close();
  const apiBase = String(window.MYF_API || '').replace(/\/$/, '');

  dialog.querySelector('.password-recovery-close').addEventListener('click', closeDialog);
  dialog.querySelector('#recoveryChangeEmail').addEventListener('click', () => {
    resetForm.hidden = true;
    requestForm.hidden = false;
    message.textContent = '';
  });
  dialog.addEventListener('click', event => {
    if (event.target === dialog) closeDialog();
  });
  triggers.forEach(trigger => trigger.addEventListener('click', () => {
    requestForm.reset();
    resetForm.reset();
    requestForm.hidden = false;
    resetForm.hidden = true;
    message.textContent = '';
    message.classList.remove('success');
    dialog.showModal();
  }));

  requestForm.addEventListener('submit', async event => {
    event.preventDefault();
    const submit = requestForm.querySelector('button[type="submit"]');
    submit.disabled = true;
    message.classList.remove('success');
    message.textContent = 'Enviando solicitud...';
    try {
      const response = await fetch(`${apiBase}/api/auth/recuperar-contrasena`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ correo: emailInput.value.trim() })
      });
      if (!response.ok) throw new Error('No se pudo procesar la solicitud. Intenta nuevamente.');
      message.textContent = 'Si la cuenta existe, recibirás un código en tu correo. Revisa también la carpeta de spam.';
      message.classList.add('success');
      requestForm.hidden = true;
      resetForm.hidden = false;
      dialog.querySelector('#recoveryCode').focus();
    } catch (error) {
      message.textContent = error.message || 'No se pudo conectar con el servicio. Intenta nuevamente.';
    } finally {
      submit.disabled = false;
    }
  });

  resetForm.addEventListener('submit', async event => {
    event.preventDefault();
    const newPassword = dialog.querySelector('#recoveryNewPassword').value;
    const confirmation = dialog.querySelector('#recoveryConfirmPassword').value;
    if (newPassword !== confirmation) {
      message.classList.remove('success');
      message.textContent = 'Las contraseñas no coinciden.';
      return;
    }

    const submit = resetForm.querySelector('button[type="submit"]');
    submit.disabled = true;
    message.classList.remove('success');
    message.textContent = 'Verificando el código...';
    try {
      const response = await fetch(`${apiBase}/api/auth/restablecer-contrasena`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          correo: emailInput.value.trim(),
          codigo: dialog.querySelector('#recoveryCode').value,
          passwordNueva: newPassword
        })
      });
      const result = await response.json();
      if (!response.ok) throw new Error(result.error || 'No se pudo cambiar la contraseña.');
      resetForm.hidden = true;
      message.textContent = 'Contraseña actualizada. Ya puedes iniciar sesión.';
      message.classList.add('success');
    } catch (error) {
      message.textContent = error.message || 'No se pudo conectar con el servicio. Intenta nuevamente.';
    } finally {
      submit.disabled = false;
    }
  });
})();
