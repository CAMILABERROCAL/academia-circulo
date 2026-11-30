package com.academiacirculo.academia.notas.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Comparator;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import com.academiacirculo.academia.notas.service.NotasService.AlumnoNota;
import com.academiacirculo.academia.notas.service.NotasService.PublicacionResponse;

@Service
public class NotasExcelService {

    public byte[] generar(PublicacionResponse publicacion, boolean incluirRanking) {
        try (XSSFWorkbook libro = new XSSFWorkbook();
                ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Notas");
            Row titulo = hoja.createRow(0);
            titulo.createCell(0).setCellValue("ACADEMIA CÍRCULO - NOTAS SEMANALES");
            Row ciclo = hoja.createRow(1);
            ciclo.createCell(0).setCellValue(
                    publicacion.cicloNombre() == null
                            ? publicacion.cicloId().toString()
                            : publicacion.cicloNombre());
            ciclo.createCell(1).setCellValue("Semana " + publicacion.semana());

            Row encabezado = hoja.createRow(3);
            int columna = 0;
            if (incluirRanking) {
                encabezado.createCell(columna++).setCellValue("Puesto");
            }
            encabezado.createCell(columna++).setCellValue("Código");
            encabezado.createCell(columna++).setCellValue("Apellidos");
            encabezado.createCell(columna++).setCellValue("Nombres");
            encabezado.createCell(columna++).setCellValue("Nota");
            encabezado.createCell(columna).setCellValue("Estado");

            var alumnos = publicacion.alumnos().stream();
            if (incluirRanking) {
                alumnos = alumnos.sorted(Comparator.comparingLong(
                        alumno -> alumno.puesto() == null
                                ? Long.MAX_VALUE
                                : alumno.puesto()));
            }

            int fila = 4;
            for (AlumnoNota alumno : alumnos.toList()) {
                Row registro = hoja.createRow(fila++);
                int celda = 0;
                if (incluirRanking) {
                    if (alumno.puesto() != null) {
                        registro.createCell(celda).setCellValue(alumno.puesto());
                    }
                    celda++;
                }
                registro.createCell(celda++).setCellValue(alumno.codigoEstudiante());
                registro.createCell(celda++).setCellValue(alumno.apellidos());
                registro.createCell(celda++).setCellValue(alumno.nombres());
                if (alumno.nota() != null) {
                    registro.createCell(celda++).setCellValue(alumno.nota());
                    registro.createCell(celda).setCellValue("REGISTRADA");
                } else {
                    registro.createCell(celda++).setCellValue("");
                    registro.createCell(celda).setCellValue("PENDIENTE");
                }
            }

            for (int i = 0; i < (incluirRanking ? 6 : 5); i++) {
                hoja.autoSizeColumn(i);
            }
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException error) {
            throw new IllegalStateException(
                    "No se pudo generar el archivo Excel de notas.", error);
        }
    }
}
