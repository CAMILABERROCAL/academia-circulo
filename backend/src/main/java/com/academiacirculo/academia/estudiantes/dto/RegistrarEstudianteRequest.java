package com.academiacirculo.academia.estudiantes.dto;



import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrarEstudianteRequest(
        @NotBlank(message = "El código del estudiante es obligatorio.") @Size(max = 30) @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "El código admite letras, números, guion y guion bajo.") String codigoEstudiante,

        @NotNull(message = "La ficha es obligatoria.") @Valid ActualizarFichaEstudianteRequest ficha,

        @Valid VincularApoderadoRequest apoderado) {

    @Override
    public String toString() {
        return "RegistrarEstudianteRequest[datos protegidos]";
    }
}