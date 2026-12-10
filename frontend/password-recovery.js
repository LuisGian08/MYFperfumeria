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
    <form id="recoveryResetForm" hidden>
      <label>Nueva contraseña<input id="recoveryNewPassword" type="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
      <label>Confirmar nueva contraseña<input id="recoveryConfirmPassword" type="password" minlength="8" maxlength="72" autocomplete="new-password" required></label>
      <button class="password-recovery-submit" type="submit">Cambiar contraseña</button>
      <button class="password-recovery-secondary" id="recoveryBackToCode" type="button">Volver al código</button>
    </form>
    <p class="password-recovery-message" id="recoveryMessage" role="status" aria-live="polite"></p>
    <p class="password-recovery-message" id="resetPasswordMessage" role="status" aria-live="polite" hidden></p>
  `;
  document.body.append(dialog);

  const requestForm = dialog.querySelector('#recoveryRequestForm');
  const codeForm = dialog.querySelector('#recoveryCodeForm');
  const title = dialog.querySelector('#recoveryTitle');
  const intro = dialog.querySelector('.password-recovery-intro');
  const emailInput = dialog.querySelector('#recoveryEmail');
  const codeInput = dialog.querySelector('#recoveryCode');
  const message = dialog.querySelector('#recoveryMessage');
  const resetForm = dialog.querySelector('#recoveryResetForm');
  const resetMessage = dialog.querySelector('#resetPasswordMessage');
  const backToCodeButton = dialog.querySelector('#recoveryBackToCode');
  const apiBase = String(window.MYF_API || '').replace(/\/$/, '');
  let verifiedEmail = '';
  let verifiedCode = '';

  const clearMessage = element => {
    element.textContent = '';
    element.classList.remove('success');
  };
  const closeDialog = () => dialog.close();

  dialog.querySelector('.password-recovery-close').addEventListener('click', closeDialog);
  dialog.querySelector('#recoveryChangeEmail').addEventListener('click', () => {
    codeForm.reset();
    resetForm.reset();
    codeForm.hidden = true;
    resetForm.hidden = true;
    requestForm.hidden = false;
    backToCodeButton.hidden = false;
    resetMessage.hidden = true;
    message.hidden = false;
    title.textContent = 'Recuperar contraseña';
    intro.textContent = 'Te enviaremos un código de seis dígitos válido durante 10 minutos.';
    verifiedEmail = '';
    verifiedCode = '';
    clearMessage(message);
    emailInput.focus();
  });
  dialog.querySelector('#recoveryBackToCode').addEventListener('click', () => {
    resetForm.reset();
    resetForm.hidden = true;
    codeForm.hidden = false;
    resetMessage.hidden = true;
    message.hidden = false;
    title.textContent = 'Verificar código';
    intro.textContent = 'Ingresa el código de seis dígitos enviado a tu correo.';
    verifiedEmail = '';
    verifiedCode = '';
    clearMessage(message);
    codeInput.focus();
  });
  dialog.addEventListener('click', event => {
    if (event.target === dialog) dialog.close();
  });
  triggers.forEach(trigger => trigger.addEventListener('click', () => {
    requestForm.reset();
    codeForm.reset();
    resetForm.reset();
    requestForm.hidden = false;
    codeForm.hidden = true;
    resetForm.hidden = true;
    message.hidden = false;
    resetMessage.hidden = true;
    backToCodeButton.hidden = false;
    title.textContent = 'Recuperar contraseña';
    intro.textContent = 'Te enviaremos un código de seis dígitos válido durante 10 minutos.';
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
      title.textContent = 'Verificar código';
      intro.textContent = 'Ingresa el código de seis dígitos enviado a tu correo.';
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
      codeForm.hidden = true;
      resetForm.hidden = false;
      message.hidden = true;
      resetMessage.hidden = false;
      title.textContent = 'Crear contraseña nueva';
      intro.textContent = 'Código validado. Ingresa y confirma tu nueva contraseña.';
      resetForm.querySelector('#recoveryNewPassword').focus();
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
      backToCodeButton.hidden = true;
      resetMessage.textContent = 'Contraseña actualizada. Ya puedes iniciar sesión.';
      resetMessage.classList.add('success');
    } catch (error) {
      resetMessage.textContent = error.message || 'No se pudo conectar con el servicio. Intenta nuevamente.';
    } finally {
      submit.disabled = false;
    }
  });
})();
