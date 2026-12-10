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
    <form id="recoveryCodeForm" hidden>
      <label>Código de seis dígitos<input id="recoveryCode" inputmode="numeric" pattern="[0-9]{6}" minlength="6" maxlength="6" autocomplete="one-time-code" required></label>
      <button class="password-recovery-submit" type="submit">Validar código</button>
      <button class="password-recovery-secondary" id="recoveryChangeEmail" type="button">Usar otro correo</button>
    </form>
    <p class="password-recovery-message" id="recoveryMessage" role="status" aria-live="polite"></p>
  `;

  const resetDialog = document.createElement('dialog');
  resetDialog.className = 'password-recovery-dialog';
  resetDialog.setAttribute('aria-labelledby', 'resetPasswordTitle');
  resetDialog.innerHTML = `
    <button class="password-recovery-close" type="button" aria-label="Cerrar">&times;</button>
    <span class="password-recovery-eyebrow">Código validado</span>
    <h2 id="resetPasswordTitle">Crear contraseña nueva</h2>
    <form id="recoveryResetForm">
      <label>Nueva contraseña<input id="recoveryNewPassword" type="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
      <label>Confirmar nueva contraseña<input id="recoveryConfirmPassword" type="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
      <button class="password-recovery-submit" type="submit">Cambiar contraseña</button>
      <button class="password-recovery-secondary" id="recoveryBackToCode" type="button">Volver al código</button>
    </form>
    <p class="password-recovery-message" id="resetPasswordMessage" role="status" aria-live="polite"></p>
  `;
  document.body.append(dialog, resetDialog);

  const requestForm = dialog.querySelector('#recoveryRequestForm');
  const codeForm = dialog.querySelector('#recoveryCodeForm');
  const emailInput = dialog.querySelector('#recoveryEmail');
  const codeInput = dialog.querySelector('#recoveryCode');
  const message = dialog.querySelector('#recoveryMessage');
  const resetForm = resetDialog.querySelector('#recoveryResetForm');
  const resetMessage = resetDialog.querySelector('#resetPasswordMessage');
  const apiBase = String(window.MYF_API || '').replace(/\/$/, '');
  let verifiedEmail = '';
  let verifiedCode = '';

  const clearMessage = element => {
    element.textContent = '';
    element.classList.remove('success');
  };
  const closeDialog = () => dialog.close();
  const closeResetDialog = () => resetDialog.close();

  dialog.querySelector('.password-recovery-close').addEventListener('click', closeDialog);
  resetDialog.querySelector('.password-recovery-close').addEventListener('click', closeResetDialog);
  dialog.querySelector('#recoveryChangeEmail').addEventListener('click', () => {
    codeForm.reset();
    codeForm.hidden = true;
    requestForm.hidden = false;
    clearMessage(message);
    emailInput.focus();
  });
  resetDialog.querySelector('#recoveryBackToCode').addEventListener('click', () => {
    resetDialog.close();
    dialog.showModal();
    codeInput.focus();
  });
  [dialog, resetDialog].forEach(element => element.addEventListener('click', event => {
    if (event.target === element) element.close();
  }));
  triggers.forEach(trigger => trigger.addEventListener('click', () => {
    requestForm.reset();
    codeForm.reset();
    resetForm.reset();
    requestForm.hidden = false;
    codeForm.hidden = true;
    resetForm.hidden = false;
    verifiedEmail = '';
    verifiedCode = '';
    clearMessage(message);
    clearMessage(resetMessage);
    dialog.showModal();
  }));

  requestForm.addEventListener('submit', async event => {
    event.preventDefault();
    const submit = requestForm.querySelector('button[type="submit"]');
    submit.disabled = true;
    clearMessage(message);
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
      codeForm.hidden = false;
      codeInput.focus();
    } catch (error) {
      message.textContent = error.message || 'No se pudo conectar con el servicio. Intenta nuevamente.';
    } finally {
      submit.disabled = false;
    }
  });

  codeForm.addEventListener('submit', async event => {
    event.preventDefault();
    const submit = codeForm.querySelector('button[type="submit"]');
    submit.disabled = true;
    clearMessage(message);
    message.textContent = 'Validando código...';
    try {
      const response = await fetch(`${apiBase}/api/auth/validar-codigo`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ correo: emailInput.value.trim(), codigo: codeInput.value })
      });
      const result = await response.json();
      if (!response.ok) throw new Error(result.error || 'El código es inválido o ha expirado.');
      verifiedEmail = emailInput.value.trim();
      verifiedCode = codeInput.value;
      clearMessage(resetMessage);
      resetForm.reset();
      dialog.close();
      resetDialog.showModal();
      resetDialog.querySelector('#recoveryNewPassword').focus();
    } catch (error) {
      message.textContent = error.message || 'No se pudo conectar con el servicio. Intenta nuevamente.';
    } finally {
      submit.disabled = false;
    }
  });

  resetForm.addEventListener('submit', async event => {
    event.preventDefault();
    const newPassword = resetDialog.querySelector('#recoveryNewPassword').value;
    const confirmation = resetDialog.querySelector('#recoveryConfirmPassword').value;
    if (newPassword !== confirmation) {
      clearMessage(resetMessage);
      resetMessage.textContent = 'Las contraseñas no coinciden.';
      return;
    }

    const submit = resetForm.querySelector('button[type="submit"]');
    submit.disabled = true;
    clearMessage(resetMessage);
    resetMessage.textContent = 'Actualizando contraseña...';
    try {
      const response = await fetch(`${apiBase}/api/auth/restablecer-contrasena`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          correo: verifiedEmail,
          codigo: verifiedCode,
          passwordNueva: newPassword
        })
      });
      const result = await response.json();
      if (!response.ok) throw new Error(result.error || 'No se pudo cambiar la contraseña.');
      resetForm.hidden = true;
      resetDialog.querySelector('#recoveryBackToCode').hidden = true;
      resetMessage.textContent = 'Contraseña actualizada. Ya puedes iniciar sesión.';
      resetMessage.classList.add('success');
    } catch (error) {
      resetMessage.textContent = error.message || 'No se pudo conectar con el servicio. Intenta nuevamente.';
    } finally {
      submit.disabled = false;
    }
  });
})();
