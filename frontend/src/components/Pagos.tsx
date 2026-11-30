import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { consultar, enviar } from '../lib/api'
import './Pagos.css'

type Cuota = { id: string; alumno: string; telefono: string; ciclo: string; mes: string; monto: number; tarifaBase: number; becaTipo: string; becaPorcentaje: number; version: number; vencimiento: string; estado: string; pagoId: string | null; metodo: string | null; codigoPago: string | null; ajusteMotivo: string | null }
type Datos = { mensualidades: Cuota[]; tarifas: { desde: string; monto: number; motivo: string }[] }
type PagoAnterior = {id: string; codigo: string; monto: number; metodo: string; estado: string; fecha: string; motivo: string | null; responsable: string}
type Evento = { accion: string; motivo: string; montoAnterior: number | null; montoNuevo: number | null; fecha: string; responsable: string }
const soles = (v: number) => new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(v)
const mesActual = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima', year: 'numeric', month: '2-digit' }).format(new Date()).slice(0, 7)

export default function Pagos({ administrador = false }: { administrador?: boolean }) {
  const [mes, setMes] = useState(mesActual)
  const [busqueda, setBusqueda] = useState('')
  const [datos, setDatos] = useState<Datos | null>(null)
  const [revision, setRevision] = useState(0)
  const [cargando, setCargando] = useState(true)
  const [ocupado, setOcupado] = useState(false)
  const cerrojo = useRef(false)
  const [error, setError] = useState('')
  const [aviso, setAviso] = useState('')
  const [accion, setAccion] = useState<{ tipo: 'cobrar' | 'ajustar' | 'anular'; cuota: Cuota } | null>(null)
  const [historial, setHistorial] = useState<{ alumno: string; eventos: Evento[]; pagos: PagoAnterior[] } | null>(null)
  const ruta = `/api/${administrador ? 'admin' : 'secretaria'}/finanzas`
  useEffect(() => {
    const abort = new AbortController()
    consultar<Datos>(`${ruta}?mes=${mes}`, abort.signal).then(d => { if (!abort.signal.aborted) setDatos(d) })
      .catch(e => { if (!abort.signal.aborted) { setDatos(null); setError(e instanceof Error ? e.message : 'No se pudo cargar.') } })
      .finally(() => { if (!abort.signal.aborted) setCargando(false) })
    return () => abort.abort()
  }, [ruta, mes, revision])
  async function operar(url: string, cuerpo: unknown, exito: string) {
    if (cerrojo.current) return
    cerrojo.current = true; setOcupado(true); setError(''); setAviso('')
    try {
      await enviar(url, cuerpo)
      setAccion(null); setHistorial(null); setCargando(true); setRevision(v => v + 1); setAviso(exito)
    } catch (e) { setError(e instanceof Error ? e.message : 'No se completó la operación.') }
    finally { cerrojo.current = false; setOcupado(false) }
  }
  function guardar(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    if (!accion) return
    const f = new FormData(e.currentTarget), q = accion.cuota
    if (accion.tipo === 'cobrar') void operar(`${ruta}/${q.id}/cobrar`, { metodo: f.get('metodo'), montoConfirmado: q.monto, version: q.version }, 'Pago completo registrado.')
    if (accion.tipo === 'anular') void operar(`${ruta}/pagos/${q.pagoId}/anular`, { motivo: f.get('motivo') }, 'Registro anulado. La mensualidad vuelve a estar pendiente.')
    if (accion.tipo === 'ajustar') {
      const porcentaje = Number(f.get('porcentaje'))
      void operar(`${ruta}/${q.id}/ajustar`, { tipo: porcentaje === 0 ? 'NINGUNA' : f.get('tipo'), porcentaje, montoManual: f.get('monto') ? Number(f.get('monto')) : null, motivo: f.get('motivo'), version: q.version }, 'Mensualidad ajustada con historial.')
    }
  }
  async function verHistorial(q: Cuota) {
    setError('')
    try { const [eventos, pagos] = await Promise.all([consultar<Evento[]>(`${ruta}/${q.id}/historial`), consultar<PagoAnterior[]>(`${ruta}/${q.id}/pagos`)]); setHistorial({ alumno: q.alumno, eventos, pagos }) }
    catch (e) { setError(e instanceof Error ? e.message : 'No se pudo consultar el historial.') }
  }
  const cuotas = datos?.mensualidades ?? []
  const visibles = cuotas.filter(q => `${q.alumno} ${q.telefono ?? ''} ${q.ciclo}`.toLocaleLowerCase().includes(busqueda.toLocaleLowerCase()))
  const pagado = cuotas.filter(q => q.estado === 'PAGADO').reduce((s, q) => s + q.monto, 0)
  const pendiente = cuotas.filter(q => q.estado !== 'PAGADO').reduce((s, q) => s + q.monto, 0)
  return <section className="pagos" id="pagos">
    <header className="pagos-cabecera"><div><p className="ps-antetitulo">CONTROL MENSUAL</p><h1>Mensualidades y pagos</h1><p>{administrador ? 'Consulta de ingresos y deudas. Los registros los realiza secretaría.' : 'Registra el pago completo y revisa becas y pendientes.'}</p></div>
      <label>Mes de mensualidad<input type="month" value={mes} max={mesActual()} required disabled={ocupado} onChange={e => { if(e.target.value) { setCargando(true); setError(''); setMes(e.target.value); setAccion(null); setHistorial(null); setAviso('') } }} /></label></header>
    <div className="pagos-resumen"><article><small>Mensualidades</small><strong>{cargando ? '…' : cuotas.length}</strong></article><article><small>Cobrado para este mes</small><strong>{cargando ? '…' : soles(pagado)}</strong></article><article><small>Pendiente de este mes</small><strong>{cargando ? '…' : soles(pendiente)}</strong></article></div>
    {error && <p className="ps-error" role="alert">{error}</p>}{aviso && <p className="pagos-aviso" role="status">{aviso}</p>}
    <div className="pagos-herramientas"><label>Buscar alumno o ciclo<input value={busqueda} onChange={e => setBusqueda(e.target.value)} placeholder="Nombre, celular o ciclo" /></label>
      <button type="button" disabled={ocupado || cargando} onClick={() => { setCargando(true); setError(''); setRevision(v => v + 1) }}>Actualizar</button>
      {!administrador && <button type="button" disabled={ocupado || cargando} onClick={() => void operar(`${ruta}/generar?mes=${mes}`, {}, 'Mensualidades verificadas. Los registros existentes se conservaron.')}>Generar mensualidades del mes</button>}</div>
    {administrador && <p><a href={`${ruta}/excel?mes=${mes}`}>Descargar Excel de mensualidades y cobros del mes</a></p>}
    <p className="pagos-ayuda">Vencimiento: fin de mes. Tolerancia: cinco días calendario. Cambiar de ciclo no duplica la mensualidad. No se aceptan devoluciones.</p>
    {accion && <form key={`${accion.tipo}-${accion.cuota.id}`} className="pagos-form" onSubmit={guardar}>
      <h2>{accion.tipo === 'cobrar' ? 'Registrar pago' : accion.tipo === 'ajustar' ? 'Beca o ajuste del primer mes' : 'Anular registro incorrecto'} · {accion.cuota.alumno}</h2>
      <p>Mensualidad: {soles(accion.cuota.monto)} · {mes}</p>
      {accion.tipo === 'cobrar' && <label>Medio de pago<select name="metodo" required><option value="EFECTIVO">Efectivo</option><option value="TRANSFERENCIA">Transferencia bancaria</option><option value="YAPE">Yape</option><option value="PLIN">Plin</option></select></label>}
      {accion.tipo === 'ajustar' && <><label>Descuento<select name="porcentaje" defaultValue={accion.cuota.becaPorcentaje}><option value="0">Sin beca</option><option value="25">Cuarto de beca · 25 %</option><option value="50">Media beca · 50 %</option></select></label>
        <label>Motivo de la beca<select name="tipo" defaultValue={accion.cuota.becaTipo === 'ECONOMICA' ? 'ECONOMICA' : 'RENDIMIENTO'}><option value="RENDIMIENTO">Rendimiento · solo esta mensualidad</option><option value="ECONOMICA">Situación económica · se mantiene en el ciclo</option></select></label>
        <label>Monto proporcional del primer mes (opcional)<input type="number" name="monto" min="0.01" step="0.01" placeholder="Dejar vacío para calcular la beca" /></label></>}
      {accion.tipo !== 'cobrar' && <label>Motivo obligatorio<textarea name="motivo" minLength={3} maxLength={500} required /></label>}
      {accion.tipo === 'anular' && <p>Se conservará el pago original en el historial y volverá a aparecer la deuda. Esta acción no representa una devolución de dinero.</p>}
      <div><button disabled={ocupado} type="submit">{ocupado ? 'Guardando…' : 'Confirmar'}</button> <button type="button" disabled={ocupado} onClick={() => setAccion(null)}>Cancelar</button></div>
    </form>}
    <div className="pagos-tabla"><table><thead><tr><th>Alumno</th><th>Ciclo</th><th>Beca</th><th>Mensualidad</th><th>Estado</th><th>Pago</th><th>Acciones</th></tr></thead><tbody>
      {cargando ? <tr><td colSpan={7}>Cargando mensualidades…</td></tr> : visibles.length === 0 ? <tr><td colSpan={7}>No hay mensualidades para esta búsqueda. {administrador ? '' : 'Puedes generar las del mes seleccionado.'}</td></tr> : visibles.map(q => <tr key={q.id}>
        <td><strong>{q.alumno}</strong><small>{q.telefono}</small></td><td>{q.ciclo}</td><td>{q.becaPorcentaje ? `${q.becaPorcentaje} % · ${q.becaTipo === 'ECONOMICA' ? 'Económica' : 'Rendimiento'}` : 'Sin beca'}</td><td>{soles(q.monto)}<small>Base: {soles(q.tarifaBase)}</small></td><td><span className={`pagos-estado ${q.estado.toLowerCase()}`}>{q.estado}</span></td><td>{q.metodo ?? '—'}</td>
        <td><div className="pagos-acciones">{q.pagoId && <a href={`${ruta}/pagos/${q.pagoId}/constancia`}>Constancia PDF</a>}{!administrador && (q.estado === 'PAGADO' ? <button disabled={ocupado} onClick={() => setAccion({ tipo: 'anular', cuota: q })}>Anular registro</button> : <><button disabled={ocupado} onClick={() => setAccion({ tipo: 'cobrar', cuota: q })}>Registrar pago</button><button disabled={ocupado} onClick={() => setAccion({ tipo: 'ajustar', cuota: q })}>Beca / ajuste</button></>)}<button disabled={ocupado} onClick={() => void verHistorial(q)}>Historial</button></div></td>
      </tr>)}</tbody></table></div>
    {historial && <section className="pagos-form"><h2>Historial · {historial.alumno}</h2><button onClick={() => setHistorial(null)}>Cerrar historial</button><ul>{historial.eventos.map((h, i) => <li key={i}><strong>{h.accion}</strong> · {new Date(h.fecha).toLocaleString('es-PE', { timeZone: 'America/Lima' })} · {h.responsable}<p>{h.motivo}{h.montoNuevo !== null && ` · ${soles(h.montoNuevo)}`}</p></li>)}</ul><h3>Registros de pago conservados</h3>{historial.pagos.length === 0 ? <p>No hay pagos registrados.</p> : <ul>{historial.pagos.map(p => <li key={p.id}><strong>{p.estado}</strong> · {soles(p.monto)} · {p.metodo}<p>{p.codigo} · {new Date(p.fecha).toLocaleString('es-PE', {timeZone:'America/Lima'})} · {p.responsable}</p>{p.motivo && <p>{p.motivo}</p>}<a href={`${ruta}/pagos/${p.id}/constancia`}>Constancia PDF · {p.estado}</a></li>)}</ul>}</section>}
    <details className="pagos-form"><summary>Tarifas mensuales</summary><ul>{datos?.tarifas.map(t => <li key={t.desde}>Desde {t.desde}: <strong>{soles(t.monto)}</strong> · {t.motivo}</li>)}</ul>
      {!administrador && <form onSubmit={e => {e.preventDefault(); const f = new FormData(e.currentTarget); void operar(`${ruta}/tarifas`, { desde: `${f.get('desde')}-01`, monto: Number(f.get('monto')), motivo: f.get('motivo') }, 'Tarifa programada para meses futuros.') }}><p>La nueva tarifa no modifica mensualidades ya emitidas.</p><label>Desde el mes<input type="month" name="desde" required /></label><label>Monto base<input type="number" name="monto" required min="0.01" max="9999999" step="0.01" /></label><label>Motivo<input name="motivo" required minLength={3} maxLength={500} /></label><button disabled={ocupado} type="submit">Programar tarifa</button></form>}
    </details>
  </section>
}
