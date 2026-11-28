package com.academiacirculo.academia.pagos;

import java.io.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import com.academiacirculo.academia.shared.exception.RecursoNoEncontradoException;

@Service
public class ReportesFinancieros {
    private final JdbcTemplate jdbc;private final FinanzasService finanzas;
    public ReportesFinancieros(JdbcTemplate jdbc,FinanzasService finanzas) {this.jdbc=jdbc;this.finanzas=finanzas;}
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public byte[] excel(LocalDate mes) throws IOException {
        try(var wb=new XSSFWorkbook();var out=new ByteArrayOutputStream()) {
            var encabezado=wb.createCellStyle();var font=wb.createFont();font.setBold(true);font.setColor(IndexedColors.WHITE.getIndex());encabezado.setFont(font);encabezado.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());encabezado.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var moneda=wb.createCellStyle();moneda.setDataFormat(wb.createDataFormat().getFormat("\"S/ \"#,##0.00"));
            var filas=finanzas.listar(mes);var sh=wb.createSheet("Mensualidades");
            String[] titulos={"Alumno","Celular","Ciclo","Mes","Base","Beca %","Monto","Estado","Medio","Código de pago"};
            encabezado(sh,titulos,encabezado);
            int i=1;for(var f:filas) {var row=sh.createRow(i++);Object[] vals={f.get("alumno"),f.get("telefono"),f.get("ciclo"),f.get("mes"),f.get("tarifaBase"),f.get("becaPorcentaje"),f.get("monto"),f.get("estado"),f.get("metodo"),f.get("codigoPago")};fila(row,vals);row.getCell(4).setCellStyle(moneda);row.getCell(6).setCellStyle(moneda);}
            finalizar(sh,titulos.length,i);
            var pagos=jdbc.queryForList("""
                SELECT p.codigo,p.datos_constancia->>'alumno' AS alumno,p.datos_constancia->>'mes' AS mes,
                p.pagado_en,p.monto,p.metodo,p.estado,p.datos_constancia->>'responsable' AS responsable,p.motivo_revision
                FROM pagos p JOIN cuotas_pago q ON q.id=p.cuota_pago_id WHERE q.mes IS NOT NULL
                AND p.pagado_en>=? AND p.pagado_en<? ORDER BY p.pagado_en,p.id
                """,mes.atStartOfDay(FinanzasService.LIMA).toOffsetDateTime(),mes.plusMonths(1).atStartOfDay(FinanzasService.LIMA).toOffsetDateTime());
            var cobros=wb.createSheet("Cobros del mes");String[] columnas={"Código","Alumno","Mensualidad","Fecha Lima","Monto","Medio","Estado","Registró","Motivo de anulación"};encabezado(cobros,columnas,encabezado);i=1;
            for(var p:pagos) {var row=cobros.createRow(i++);fila(row,new Object[]{p.get("codigo"),p.get("alumno"),p.get("mes"),((java.sql.Timestamp)p.get("pagado_en")).toInstant().atZone(FinanzasService.LIMA).toLocalDateTime(),p.get("monto"),p.get("metodo"),p.get("estado"),p.get("responsable"),p.get("motivo_revision")});row.getCell(4).setCellStyle(moneda);}
            finalizar(cobros,columnas.length,i);wb.write(out);return out.toByteArray();
        }
    }
    private static void encabezado(Sheet sh,String[] vals,CellStyle style) {var row=sh.createRow(0);for(int i=0;i<vals.length;i++){var c=row.createCell(i);c.setCellValue(vals[i]);c.setCellStyle(style);}sh.createFreezePane(0,1);}
    private static void fila(Row row,Object[] vals) {for(int i=0;i<vals.length;i++){var cell=row.createCell(i);if(vals[i] instanceof Number n)cell.setCellValue(n.doubleValue());else cell.setCellValue(vals[i]==null?"":vals[i].toString());}}
    private static void finalizar(Sheet sh,int columnas,int filas) {sh.setAutoFilter(new CellRangeAddress(0,Math.max(0,filas-1),0,columnas-1));for(int i=0;i<columnas;i++)sh.setColumnWidth(i,(i==0||i==1||i==columnas-1?38:24)*256);}
    @Transactional(readOnly=true)
    public byte[] constancia(UUID pago) throws IOException {
        var lista=jdbc.queryForList("""
            SELECT p.*,p.datos_constancia->>'alumno' AS alumno,p.datos_constancia->>'codigoAlumno' AS alumno_codigo,
            p.datos_constancia->>'mes' AS mensualidad,p.datos_constancia->>'responsable' AS responsable
            FROM pagos p JOIN cuotas_pago q ON q.id=p.cuota_pago_id WHERE p.id=? AND q.mes IS NOT NULL AND p.origen='SECRETARIA'
            """,pago);
        if(lista.isEmpty())throw new RecursoNoEncontradoException("Constancia no encontrada.");
        var p=lista.getFirst();
        try(var doc=new PDDocument();var out=new ByteArrayOutputStream()) {
            var page=new PDPage();doc.addPage(page);var font=new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            try(var c=new PDPageContentStream(doc,page)) {
                c.beginText();c.setFont(font,21);c.newLineAtOffset(48,740);c.showText("ACADEMIA CÍRCULO");c.setFont(font,12);c.setLeading(24);c.newLine();c.showText("CONSTANCIA INTERNA DE PAGO");c.newLine();c.newLine();
                var lineas=List.of("Número: "+p.get("codigo"),"Estado: "+p.get("estado"),"Alumno: "+p.get("alumno"),"Código de alumno: "+p.get("alumno_codigo"),"Mensualidad: "+p.get("mensualidad"),"Importe: S/ "+((BigDecimal)p.get("monto")).toPlainString(),"Medio: "+p.get("metodo"),"Fecha y hora Lima: "+((java.sql.Timestamp)p.get("pagado_en")).toInstant().atZone(FinanzasService.LIMA).toLocalDateTime(),"Registró: "+p.get("responsable"));
                c.setFont(font,10);
                for(String linea:lineas) {String texto=seguro(linea,font);for(int inicio=0;inicio<texto.length();inicio+=85){c.showText(texto.substring(inicio,Math.min(inicio+85,texto.length())));c.newLine();}}
                c.newLine();c.showText("Documento de control interno. No es un comprobante tributario.");c.newLine();c.showText("No se aceptan devoluciones de dinero.");c.endText();
            }
            doc.save(out);return out.toByteArray();
        }
    }
    private static String seguro(String s,PDFont f) {
        var b=new StringBuilder();s.codePoints().forEach(cp->{String ch=new String(Character.toChars(cp));try {f.encode(ch);b.append(ch);}catch(Exception e){b.append('?');}});return b.toString();
    }
}
