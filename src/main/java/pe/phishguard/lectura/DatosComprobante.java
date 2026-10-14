package pe.phishguard.lectura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Datos visibles extraídos del comprobante. Cualquier campo puede ser null si no se pudo leer.
 * Son lo que muestra la imagen, no una confirmación de que el pago existe.
 */
public record DatosComprobante(
        Billetera billetera,
        BigDecimal monto,
        LocalDate fecha,
        LocalTime hora,
        String destinatario,
        String codigoSeguridad,
        String numeroOperacion,
        String celularParcial) {

    /** Mínimo para considerar la lectura útil: monto, fecha y algún identificador de la operación. */
    public boolean esSuficiente() {
        return monto != null && fecha != null && (numeroOperacion != null || codigoSeguridad != null);
    }
}
