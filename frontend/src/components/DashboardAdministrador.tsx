import ResumenAcademico from './ResumenAcademico'
import { useEffect, useState } from 'react'
import { consultar } from '../lib/api'
import './Pagos.css'
type Resumen = { anio: number; meses: { mes: number; ingresos: number; matriculados: number }[]; medios: { metodo: string; importe: number }[]; actual: { alumnos: number; matriculados: number; pendiente: number; vencido: number } }
const dinero = (n: number) => new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(n)
const nombres = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic']
export default function DashboardAdministrador() {
  const actual = Number(new Intl.DateTimeFormat('en', { timeZone: 'America/Lima', year: 'numeric' }).format(new Date()))
  const [anio, setAnio] = useState(actual)
  const [datos, setDatos] = useState<Resumen | null>(null)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)
  useEffect(() => {
    const abort = new AbortController()
    consultar<Resumen>(`/api/admin/dashboard?anio=${anio}`, abort.signal).then(d => { if (!abort.signal.aborted) setDatos(d) }).catch(e => { if (!abort.signal.aborted) setError(e instanceof Error ? e.message : 'No se pudo cargar el resumen.') })
    return () => abort.abort()
  }, [anio, intento])
  const listo = datos?.anio === anio
  const maximo = Math.max(1, ...(datos?.meses ?? []).map(m => m.ingresos))
  const total = (datos?.meses ?? []).reduce((s, m) => s + m.ingresos, 0)
  return <section className="pagos"><div className="pagos-cabecera"><div><p className="ps-antetitulo">ADMINISTRACIÓN</p><h1>Resumen de la academia</h1><p>Ingresos reales por fecha de cobro y evolución de matrículas.</p></div><label>Año del reporte<select value={anio} onChange={e => { setAnio(Number(e.target.value)); setError('') }}>{Array.from({ length: actual - 1999 }, (_, i) => actual - i).map(a => <option key={a}>{a}</option>)}</select></label><button onClick={() => {setError(''); setIntento(v => v + 1)}}>Actualizar resumen</button></div>
    {error && <p role="alert" className="ps-error">{error}</p>}
    {!listo ? <p>Consultando información…</p> : <>
      <div className="pagos-resumen"><article><small>Alumnos activos · actual</small><strong>{datos.actual.alumnos}</strong><small>{datos.actual.matriculados} con matrícula activa</small></article><article><small>Ingresos cobrados · {anio}</small><strong>{dinero(total)}</strong><small>Excluye registros anulados</small></article><article><small>Deuda pendiente · todos los meses</small><strong>{dinero(datos.actual.pendiente)}</strong><small>{dinero(datos.actual.vencido)} fuera de tolerancia</small></article></div>
      <section className="pagos-form"><h2>Ingresos mensuales · {anio}</h2><p>Los pagos se cuentan en el mes en que se recibieron, aunque correspondan a otra mensualidad.</p><div className="ingresos-grafico" role="img" aria-label={`Ingresos mensuales del año ${anio}. Detalle disponible en la tabla inferior.`}>{datos.meses.map(m => <div key={m.mes} className="ingresos-columna"><small>{dinero(m.ingresos)}</small><div className="ingresos-riel"><div className="ingresos-barra" style={{ height: `${100 * m.ingresos / maximo}%` }} /></div><span>{nombres[m.mes - 1]}</span></div>)}</div></section>
      <section className="pagos-form"><h2>Ingresos por medio de pago · {anio}</h2>{datos.medios.length === 0 ? <p>Aún no hay cobros registrados para este año.</p> : <div className="pagos-resumen">{datos.medios.map(m => <article key={m.metodo}><small>{m.metodo}</small><strong>{dinero(m.importe)}</strong></article>)}</div>}</section>
      <section className="pagos-tabla"><table><caption>Detalle mensual de ingresos y matrículas</caption><thead><tr><th>Mes</th><th>Ingresos</th><th>Alumnos matriculados durante el mes</th></tr></thead><tbody>{datos.meses.map(m => <tr key={m.mes}><td>{nombres[m.mes - 1]}</td><td>{dinero(m.ingresos)}</td><td>{m.matriculados}</td></tr>)}</tbody></table></section><p className="pagos-ayuda">Una persona cuenta una vez por mes, aunque cambie de ciclo. El historial permanece disponible al cambiar de año.</p>
      <ResumenAcademico />
    </>}
  </section>
}
