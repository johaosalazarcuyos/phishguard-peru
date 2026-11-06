// HU-16: dibuja el código QR para registrar el panel en la aplicación autenticadora.
// El enlace otpauth:// viene en data-uri; nunca sale del navegador.
document.addEventListener('DOMContentLoaded', function () {
    var contenedor = document.getElementById('qr');
    if (!contenedor || typeof QRCode === 'undefined') {
        return;
    }
    new QRCode(contenedor, {
        text: contenedor.getAttribute('data-uri'),
        width: 200,
        height: 200,
        correctLevel: QRCode.CorrectLevel.M
    });
});
