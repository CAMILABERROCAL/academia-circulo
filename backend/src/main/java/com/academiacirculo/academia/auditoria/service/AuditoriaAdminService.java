package com.academiacirculo.academia.auditoria.service;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.academiacirculo.academia.auditoria.dto.EventoAuditoriaAdminResponse;
import com.academiacirculo.academia.auditoria.repository.AuditoriaAdminRepository;

@Service
public class AuditoriaAdminService {

    private final AuditoriaAdminRepository repository;

    public AuditoriaAdminService(AuditoriaAdminRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public List<EventoAuditoriaAdminResponse> listar(
            int pagina, int tamanio, String modulo, String resultado) {
        if (pagina < 0) {
            throw new IllegalArgumentException("La página no puede ser negativa.");
        }
        if (tamanio < 1 || tamanio > 100) {
            throw new IllegalArgumentException("El tamaño de página debe estar entre 1 y 100.");
        }
        String filtroModulo = modulo == null ? "" : modulo.strip().toUpperCase();
        String filtroResultado = resultado == null ? "" : resultado.strip().toUpperCase();
        if (filtroModulo.length() > 50 || filtroResultado.length() > 20) {
            throw new IllegalArgumentException("El filtro supera la longitud permitida.");
        }
        if (!filtroResultado.isEmpty()
                && !List.of("EXITOSO", "FALLIDO", "DENEGADO").contains(filtroResultado)) {
            throw new IllegalArgumentException("El resultado de auditoría no es válido.");
        }
        return repository.listar(tamanio, (long) pagina * tamanio, filtroModulo, filtroResultado);
    }
}
