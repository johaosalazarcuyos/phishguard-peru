package pe.phishguard.comprobante;

public sealed interface ResultadoRecepcion {

    /** El mensaje ya se había procesado (Meta reintentó la notificación). */
    record Duplicado() implements ResultadoRecepcion {
    }

    record Registrado(Comprobante comprobante) implements ResultadoRecepcion {
    }

    /** El archivo llegó pero no es una imagen aceptable (tipo o tamaño). */
    record ArchivoInvalido(Comprobante comprobante) implements ResultadoRecepcion {
    }

    /** Falló la descarga o el guardado; el trabajador debe reenviar. */
    record Fallido(Comprobante comprobante) implements ResultadoRecepcion {
    }
}
