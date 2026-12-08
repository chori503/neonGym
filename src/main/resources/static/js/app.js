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
