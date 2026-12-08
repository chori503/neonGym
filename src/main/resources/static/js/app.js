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
