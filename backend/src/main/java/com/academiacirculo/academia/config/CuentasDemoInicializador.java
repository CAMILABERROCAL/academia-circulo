package com.academiacirculo.academia.config;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name="app.demo.enabled",havingValue="true")
public class CuentasDemoInicializador implements ApplicationRunner {
    private final CuentasDemoService service;
    @Value("${spring.datasource.url}") private String url;
    @Value("${DEMO_ADMIN_PASSWORD:}") private String admin;
    @Value("${DEMO_SECRETARIA_PASSWORD:}") private String secretaria;
    @Value("${DEMO_ALUMNO_PASSWORD:}") private String alumno;
    public CuentasDemoInicializador(CuentasDemoService service) {this.service=service;}
    @Override public void run(ApplicationArguments args) {
        boolean nuevas=service.crear(url,admin,secretaria,alumno);
        LoggerFactory.getLogger(getClass()).info(nuevas?"Cuentas demo locales creadas. Desactiva APP_DEMO_ENABLED. Las contraseñas deben cambiarse al ingresar.":"Las cuentas demo ya existen. No se modificaron sus contraseñas.");
    }
}
