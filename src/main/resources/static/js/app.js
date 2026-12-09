// Confirmación para operaciones importantes:
// <form data-confirm="¿Seguro?"> o <button data-confirm="¿Seguro?">
document.addEventListener('submit', function (event) {
    const form = event.target;
    const submitter = event.submitter;
    const message = (submitter && submitter.dataset.confirm) || form.dataset.confirm;
    if (message && !window.confirm(message)) {
        event.preventDefault();
    }
});

// Validación de formularios en el navegador con estilos de Bootstrap (class="needs-validation")
document.querySelectorAll('form.needs-validation').forEach(function (form) {
    form.addEventListener('submit', function (event) {
        if (!form.checkValidity()) {
            event.preventDefault();
            event.stopImmediatePropagation();
        }
        form.classList.add('was-validated');
    }, true);
});

// Al corregir un campo marcado como inválido por el servidor, se quita la marca roja
document.addEventListener('input', function (event) {
    if (event.target.classList && event.target.classList.contains('is-invalid')) {
        event.target.classList.remove('is-invalid');
    }
});

// Vista previa de la fecha de vencimiento en el formulario de membresías:
// fin = inicio + duración del plan − 1 día (el servidor realiza el cálculo definitivo)
(function () {
    const plan = document.getElementById('planId');
    const start = document.getElementById('startDate');
    const preview = document.getElementById('endDatePreview');
    if (!plan || !start || !preview) {
        return;
    }
    function update() {
        const option = plan.options[plan.selectedIndex];
        const days = option ? parseInt(option.dataset.duration, 10) : NaN;
        if (!start.value || isNaN(days)) {
            preview.value = '—';
            return;
        }
        const [y, m, d] = start.value.split('-').map(Number);
        const end = new Date(Date.UTC(y, m - 1, d + days - 1));
        const pad = n => String(n).padStart(2, '0');
        preview.value = pad(end.getUTCDate()) + '/' + pad(end.getUTCMonth() + 1) + '/' + end.getUTCFullYear();
    }
    plan.addEventListener('change', update);
    start.addEventListener('input', update);
    update();
})();

// Formulario de pagos: la referencia es obligatoria para tarjeta y transferencia
(function () {
    const method = document.getElementById('method');
    const reference = document.getElementById('reference');
    const mark = document.getElementById('referenceRequiredMark');
    if (!method || !reference || !mark) {
        return;
    }
    function update() {
        const option = method.options[method.selectedIndex];
        const required = option && option.dataset.referenceRequired === 'true';
        reference.required = required;
        mark.hidden = !required;
    }
    method.addEventListener('change', update);
    update();
})();

// ===================================================================================
// Filtros de entrada: impiden ESCRIBIR o PEGAR caracteres no permitidos en cada campo.
// Son una ayuda para el usuario; el servidor vuelve a validar todo (la regla definitiva).
// Uso: <input data-input="person-name|username|plan-name|reference|email|free-text|integer|money">
//      <input data-mask="phone">   <input data-document-for="idDelSelectDeTipo">
// ===================================================================================
(function () {
    const CONTROL_CHARS = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

    const FILTERS = {
        // Letras (con tildes y ñ), espacio simple, apóstrofo, punto y guion; sin números
        'person-name': v => v.replace(/[^\p{L} '.\-]/gu, '').replace(/ {2,}/g, ' ').replace(/^[ '.\-]+/, ''),
        'username': v => v.replace(/[^A-Za-z0-9._\-]/g, ''),
        'plan-name': v => v.replace(/[^\p{L}\p{N} .,'()/+\-]/gu, '').replace(/ {2,}/g, ' ').replace(/^[^\p{L}\p{N}]+/u, ''),
        'reference': v => v.toUpperCase().replace(/[^A-Z0-9 ./\-]/g, '').replace(/ {2,}/g, ' ').replace(/^[^A-Z0-9]+/, ''),
        'email': v => v.replace(/\s/g, ''),
        'free-text': v => v.replace(/[<>]/g, '').replace(CONTROL_CHARS, '')
    };

    /** Aplica un filtro conservando la posición del cursor. */
    function applyFilter(input, filter) {
        const before = input.value;
        const after = filter(before);
        if (after !== before) {
            const caret = (input.selectionStart ?? after.length) - (before.length - after.length);
            input.value = after;
            try { input.setSelectionRange(Math.max(caret, 0), Math.max(caret, 0)); } catch (e) { /* tipos sin cursor */ }
        }
    }

    document.querySelectorAll('[data-input]').forEach(function (input) {
        const kind = input.dataset.input;
        if (FILTERS[kind]) {
            input.addEventListener('input', () => applyFilter(input, FILTERS[kind]));
            applyFilter(input, FILTERS[kind]);
        }
        if (kind === 'integer' || kind === 'money') {
            const allowed = kind === 'integer' ? /^\d+$/ : /^\d+(\.\d{0,2})?$/;
            // Bloquea e, E, +, - (y el punto en enteros), que los campos numéricos permiten por defecto
            input.addEventListener('keydown', function (event) {
                const blocked = ['e', 'E', '+', '-'].concat(kind === 'integer' ? ['.', ','] : [',']);
                if (blocked.includes(event.key)) {
                    event.preventDefault();
                }
            });
            input.addEventListener('paste', function (event) {
                const text = (event.clipboardData || window.clipboardData).getData('text').trim();
                if (!allowed.test(text)) {
                    event.preventDefault();
                }
            });
            if (kind === 'money') {
                // Máximo 2 decimales
                input.addEventListener('input', function () {
                    const m = /^(\d*\.\d{2})\d+$/.exec(input.value);
                    if (m) {
                        input.value = m[1];
                    }
                });
            }
        }
    });

    // ---------- Teléfono de El Salvador: ####-####, inicia con 2, 6 o 7 ----------
    function formatPhone(value) {
        let digits = value.replace(/\D/g, '').replace(/^[^267]+/, '').slice(0, 8);
        return digits.length > 4 ? digits.slice(0, 4) + '-' + digits.slice(4) : digits;
    }
    document.querySelectorAll('[data-mask="phone"]').forEach(function (input) {
        input.addEventListener('input', () => { input.value = formatPhone(input.value); });
        input.value = formatPhone(input.value);
    });

    // ---------- Documento según su tipo ----------
    function duiIsValid(dui) {
        const d = dui.replace('-', '');
        if (!/^\d{9}$/.test(d)) {
            return false;
        }
        let sum = 0;
        for (let i = 0; i < 8; i++) {
            sum += Number(d[i]) * (9 - i);
        }
        return (10 - (sum % 10)) % 10 === Number(d[8]);
    }
    function formatDui(value) {
        const digits = value.replace(/\D/g, '').slice(0, 9);
        return digits.length > 8 ? digits.slice(0, 8) + '-' + digits.slice(8) : digits;
    }
    document.querySelectorAll('[data-document-for]').forEach(function (input) {
        const typeSelect = document.getElementById(input.dataset.documentFor);
        const hint = document.getElementById('documentFormatHint');
        if (!typeSelect) {
            return;
        }
        function isDui() {
            return typeSelect.value === 'DUI';
        }
        function sanitize() {
            input.value = isDui()
                ? formatDui(input.value)
                : input.value.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 20);
            if (isDui() && input.value.length === 10 && !duiIsValid(input.value)) {
                input.setCustomValidity('El dígito verificador del DUI no es correcto');
            } else {
                input.setCustomValidity('');
            }
        }
        function configure() {
            const option = typeSelect.options[typeSelect.selectedIndex];
            input.placeholder = option ? option.dataset.example : '';
            if (isDui()) {
                input.pattern = '[0-9]{8}-[0-9]';
                input.maxLength = 10;
                input.inputMode = 'numeric';
                if (hint) hint.textContent = 'DUI: solo números; el guion se agrega solo y se valida el dígito verificador.';
            } else {
                input.pattern = '[A-Z0-9]{6,20}';
                input.maxLength = 20;
                input.inputMode = 'text';
                if (hint) hint.textContent = '6 a 20 letras o números, sin guiones ni símbolos (se guardan en mayúsculas).';
            }
            sanitize();
        }
        input.addEventListener('input', sanitize);
        typeSelect.addEventListener('change', configure);
        configure();
    });
})();
