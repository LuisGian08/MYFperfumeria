(() => {
  const numericInputs = 'input[data-digits-only], input[type="number"]';

  function decimalPlaces(input) {
    const step = input.getAttribute('step') || '1';
    if (step === 'any') return 2;
    const fraction = step.split('.')[1];
    return fraction ? fraction.length : 0;
  }

  document.addEventListener('input', event => {
    const input = event.target;
    if (!(input instanceof HTMLInputElement) || !input.matches(numericInputs)) return;

    const allowsDecimals = input.type === 'number' && decimalPlaces(input) > 0;
    const maxDecimalPlaces = allowsDecimals ? decimalPlaces(input) : 0;
    let value = '';
    let hasDecimal = false;
    let fractionalDigits = 0;

    for (const character of input.value) {
      if (character >= '0' && character <= '9') {
        if (!hasDecimal || fractionalDigits < maxDecimalPlaces) {
          value += character;
          if (hasDecimal) fractionalDigits++;
        }
      } else if (character === '.' && allowsDecimals && !hasDecimal) {
        value += value ? '.' : '0.';
        hasDecimal = true;
      }
    }

    if (input.value !== value) input.value = value;
  });
})();
