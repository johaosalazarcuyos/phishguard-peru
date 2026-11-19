package pe.phishguard.auditoria;

public enum CategoriaAuditoria {
    /** Inicios de sesión, segundo factor, bloqueos y recuperación de contraseña (E05). */
    ACCESO,
    /** Consulta del detalle de una revisión (E06, HU-21). */
    HISTORIAL,
    /** Altas y retiros de dominios oficiales (E07, HU-25). */
    LISTA_BLANCA,
    /** Altas, roles, desactivaciones y restablecimientos de usuarios del panel (HU-18). */
    USUARIOS,
    /** Intentos de manipular al bot de WhatsApp o de obtener datos de otras personas por el chat. */
    BOT,
    /** Celulares del negocio (agente móvil): vinculación y desvinculación. */
    DISPOSITIVOS
}
