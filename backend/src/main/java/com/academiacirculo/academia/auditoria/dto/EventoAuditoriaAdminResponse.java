package com.academiacirculo.academia.auditoria.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EventoAuditoriaAdminResponse(
        UUID eventoId,
        String usuario,
        String modulo,
        String accion,
        String entidadTipo,
        String entidadId,
        String resultado,
        String descripcion,
        OffsetDateTime ocurridoEn) {
}
