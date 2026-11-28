package com.academiacirculo.academia.pagos;

import java.time.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name="academia.finanzas.emision-automatica",havingValue="true",matchIfMissing=true)
public class EmisionMensual {
    private final FinanzasService service; private final JdbcTemplate jdbc;
    public EmisionMensual(FinanzasService service,JdbcTemplate jdbc) {this.service=service;this.jdbc=jdbc;}
    // Recupera meses omitidos por apagado del servidor; nunca crea cuotas previas a la activación financiera.
    @Scheduled(initialDelay=60000,fixedDelay=3600000)
    public void emitir() {
        LocalDate mes=jdbc.queryForObject("SELECT mes FROM inicio_finanzas",LocalDate.class);
        LocalDate actual=LocalDate.now(FinanzasService.LIMA).withDayOfMonth(1);
        for(;!mes.isAfter(actual);mes=mes.plusMonths(1))service.generar(mes,null);
    }
}
