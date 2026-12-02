/** Fechas de períodos académicos: mostrar mes y año, sin desplazamiento horario. */
export function mesAcademico(fecha: string): string {
  const [anio, mes] = fecha.split('-').map(Number)
  return new Intl.DateTimeFormat('es-PE', { month: 'long', year: 'numeric', timeZone: 'UTC' })
    .format(new Date(Date.UTC(anio, mes - 1, 1)))
}
