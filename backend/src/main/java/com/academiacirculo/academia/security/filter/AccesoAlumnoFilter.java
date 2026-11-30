package com.academiacirculo.academia.security.filter;
import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;
import com.academiacirculo.academia.security.service.UsuarioPrincipal;
import com.academiacirculo.academia.pagos.ControlAccesoAlumno;
public class AccesoAlumnoFilter extends OncePerRequestFilter {
    private final ControlAccesoAlumno control;
    public AccesoAlumnoFilter(ControlAccesoAlumno control) {this.control=control;}
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
        String ruta=req.getServletPath();var auth=SecurityContextHolder.getContext().getAuthentication();
        if(ruta.startsWith("/api/estudiante/") && !ruta.equals("/api/estudiante/estado-acceso") && auth!=null
           && auth.getPrincipal() instanceof UsuarioPrincipal p && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ESTUDIANTE"))) {
            if(!control.estado(p.getUsuarioId()).habilitado()) {
                res.setStatus(403);res.setContentType("application/json");res.setCharacterEncoding("UTF-8");res.setHeader("Cache-Control","no-store");
                res.getWriter().write("{\"codigo\":\"ACCESO_ALUMNO_RESTRINGIDO\",\"mensaje\":\"Acércate a secretaría para regularizar tu matrícula o pago.\"}");return;
            }
        }
        chain.doFilter(req,res);
    }
}
