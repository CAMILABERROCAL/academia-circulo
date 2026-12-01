import SolicitudesAsistencia from './SolicitudesAsistencia'
import { Fragment, useCallback, useEffect, useState } from 'react'
import { consultar, enviar } from '../lib/api'

type RegistroAsistencia = {
  id: string
  codigo: string
  alumno: string
  ciclo: string
  turno: string
  fecha: string
  entradaEn: string | null
  salidaEn: string | null
  estado: string
  metodoEntrada: string | null
  metodoSalida: string | null
  justificada: boolean
  motivoRevision: string | null
}

type ModoRevision = 'justificar' | 'corregir'
type CambioHistorial = {
  id: string
  accion: string
  estadoAnterior: string
  estadoNuevo: string
  motivo: string
  responsable: string
  creadoEn: string
}

function mesLima() {
  const partes = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Lima', year: 'numeric', month: '2-digit',
  }).formatToParts(new Date())
  const valores = Object.fromEntries(partes.map(p => [p.type, p.value]))
  return `${valores.year}-${valores.month}`
}

function horaLima(valor: string | null) {
  if (!valor) return '—'
  return new Intl.DateTimeFormat('es-PE', {
    timeZone: 'America/Lima', hour: '2-digit', minute: '2-digit',
  }).format(new Date(valor))
}

const errorTexto = (error: unknown) => error instanceof Error
  ? error.message : 'No se pudo completar la operación.'

export default function AsistenciaSecretaria({ administrador = false }: { administrador?: boolean }) {
  const [mes, setMes] = useState(mesLima)
  const [registros, setRegistros] = useState<RegistroAsistencia[]>([])
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')
  const [seleccionado, setSeleccionado] = useState<RegistroAsistencia | null>(null)
  const [modo, setModo] = useState<ModoRevision>('justificar')
  const [motivo, setMotivo] = useState('')
  const [estado, setEstado] = useState<'PUNTUAL' | 'TARDANZA'>('PUNTUAL')
  const [guardando, setGuardando] = useState(false)
  const [aviso, setAviso] = useState('')
  const [historialId, setHistorialId] = useState<string | null>(null)
  const [historial, setHistorial] = useState<CambioHistorial[]>([])
  const [cargandoHistorial, setCargandoHistorial] = useState(false)

  const cargar = useCallback(async (signal?: AbortSignal) => {
    setCargando(true)
    setError('')
    try {
      const datos = await consultar<RegistroAsistencia[]>(
        `/api/${administrador?'admin':'secretaria'}/asistencias?mes=${encodeURIComponent(mes)}`, signal)
      setRegistros(datos)
    } catch (e) {
      if (!signal?.aborted) setError(errorTexto(e))
    } finally {
      if (!signal?.aborted) setCargando(false)
    }
  }, [mes, administrador])

  useEffect(() => {
    const abort = new AbortController()
    void cargar(abort.signal)
    return () => abort.abort()
  }, [cargar])

  async function verHistorial(id: string) {
    if (historialId === id) {
      setHistorialId(null)
      return
    }
    setHistorialId(id)
    setHistorial([])
    setCargandoHistorial(true)
    try {
      const datos = await consultar<CambioHistorial[]>(`/api/asistencias/${id}/historial`)
      setHistorial(datos)
    } catch (e) {
      setError(errorTexto(e))
    } finally {
      setCargandoHistorial(false)
    }
  }

  function abrirRevision(registro: RegistroAsistencia, accion: ModoRevision) {
    setSeleccionado(registro)
    setModo(accion)
    setMotivo('')
    setEstado(registro.estado === 'TARDANZA' ? 'PUNTUAL' : 'TARDANZA')
    setAviso('')
  }

  async function guardarRevision() {
    if (!seleccionado || motivo.trim().length < 5) return
    setGuardando(true)
    setError('')
    setAviso('')
    try {
      const ruta = modo === 'justificar'
        ? `/api/secretaria/asistencias/${seleccionado.id}/justificacion`
        : `/api/secretaria/asistencias/${seleccionado.id}/correccion`
      const datos = modo === 'justificar'
        ? { motivo: motivo.trim() }
        : { estado, motivo: motivo.trim() }
      await enviar<RegistroAsistencia>(ruta, datos, modo === 'justificar' ? 'POST' : 'PUT')
      setAviso(modo === 'justificar'
        ? 'La asistencia quedó justificada y se conservó su registro original.'
        : 'El estado fue corregido y el cambio quedó registrado en el historial.')
      setSeleccionado(null)
      setMotivo('')
      await cargar()
    } catch (e) {
      setError(errorTexto(e))
    } finally {
      setGuardando(false)
    }
  }

  return <div className="as-secretaria">
    <div className="ps-titulo">
      <p className="ps-antetitulo">CONTROL DE ASISTENCIA</p>
      <h1>Asistencia</h1>
      <p>{administrador ? 'Consulta histórica de asistencia y exportación mensual.' : 'Consulta las marcaciones y registra justificaciones o correcciones con motivo y trazabilidad.'}</p>
    </div>

    <section className="ps-tarjeta as-seccion">
      <div className="as-secretaria-filtros">
        <label htmlFor="asistencia-mes">Mes de consulta</label>
        <input id="asistencia-mes" type="month" value={mes} onChange={e => setMes(e.target.value)} />
        <button className="ps-boton-secundario" type="button" onClick={() => void cargar()} disabled={cargando}>Actualizar</button>
      </div>
      {administrador && <p><a href={`/api/admin/reportes/asistencia/excel?mes=${mes}`}>Descargar asistencia Excel</a> · <a href={`/api/admin/reportes/matriculas/excel?mes=${mes}`}>Descargar matrículas del mes Excel</a></p>}
      {error && <p className="ps-error" role="alert">{error}</p>}
      {aviso && <p className="as-secretaria-aviso" role="status">{aviso}</p>}
      {cargando ? <div className="ps-estado" role="status"><span className="ps-cargando" />Cargando asistencia…</div>
        : registros.length === 0 ? <div className="ps-estado"><strong>No hay marcaciones para este mes</strong><p>Los registros aparecerán aquí cuando existan datos de asistencia.</p></div>
        : <div className="ps-tabla-contenedor" role="region" aria-label="Asistencia mensual" tabIndex={0}>
          <table className="ps-tabla">
            <thead><tr><th>Fecha</th><th>Alumno</th><th>Ciclo y turno</th><th>Entrada</th><th>Salida</th><th>Estado</th><th>Revisión</th><th>Historial</th>{!administrador && <th>Acciones</th>}</tr></thead>
            <tbody>{registros.map(r => <Fragment key={r.id}><tr>
              <td>{r.fecha.split('-').reverse().join('/')}</td>
              <td><strong>{r.alumno}</strong><small>{r.codigo}</small></td>
              <td>{r.ciclo}<small>{r.turno}</small></td>
              <td>{horaLima(r.entradaEn)}{r.metodoEntrada === 'MANUAL' && <small>Manual</small>}</td>
              <td>{horaLima(r.salidaEn)}{r.metodoSalida === 'MANUAL' && <small>Manual</small>}</td>
              <td>{r.estado === 'TARDANZA' ? 'Tardanza' : r.estado === 'FALTA' ? 'Falta' : 'Puntual'}</td>
              <td>{r.justificada ? <span className="as-revision-ok">Justificada</span> : r.motivoRevision ? 'Corregida' : '—'}{r.motivoRevision && <small title={r.motivoRevision}>{r.motivoRevision}</small>}</td>
              <td><button className="ps-boton-secundario" type="button" onClick={() => void verHistorial(r.id)}>{historialId === r.id ? 'Ocultar' : 'Ver cambios'}</button></td>
              {!administrador && <td><div className="as-acciones-revision">
                {(r.estado === 'TARDANZA' || r.estado === 'FALTA') && !r.justificada && <button className="ps-boton-secundario" type="button" onClick={() => abrirRevision(r, 'justificar')}>{r.estado === 'FALTA' ? 'Justificar falta' : 'Justificar tardanza'}</button>}
                {r.entradaEn && <button className="ps-boton-secundario" type="button" onClick={() => abrirRevision(r, 'corregir')}>Corregir estado</button>}
              </div></td>}
            </tr>
            {historialId === r.id && <tr key={`${r.id}-historial`}><td colSpan={administrador ? 8 : 9}>
              {cargandoHistorial ? <p role="status">Consultando historial…</p>
                : historial.length === 0 ? <p>No hay cambios registrados para esta asistencia.</p>
                : <div className="ps-tabla-contenedor"><table className="ps-tabla"><thead><tr><th>Fecha del cambio</th><th>Acción</th><th>Estado anterior</th><th>Estado nuevo</th><th>Responsable</th><th>Motivo</th></tr></thead><tbody>
                  {historial.map(c => <tr key={c.id}><td>{new Intl.DateTimeFormat('es-PE', { timeZone: 'America/Lima', dateStyle: 'short', timeStyle: 'short' }).format(new Date(c.creadoEn))}</td><td>{c.accion === 'JUSTIFICACION' ? 'Justificación' : 'Corrección'}</td><td>{c.estadoAnterior}</td><td>{c.estadoNuevo}</td><td>{c.responsable}</td><td>{c.motivo}</td></tr>)}
                </tbody></table></div>}
            </td></tr>}
            </Fragment>)}</tbody>
          </table>
        </div>}
    </section>

    {!administrador && <SolicitudesAsistencia secretaria />}
    {seleccionado && <section className="ps-tarjeta as-seccion as-revision-form" aria-labelledby="titulo-revision">
      <h2 id="titulo-revision">{modo === 'justificar' ? 'Justificar asistencia' : 'Corregir estado de asistencia'}</h2>
      <p><strong>{seleccionado.alumno}</strong> · {seleccionado.fecha.split('-').reverse().join('/')} · Estado actual: {seleccionado.estado}</p>
      {modo === 'corregir' && <label htmlFor="asistencia-estado">Estado correcto
        <select id="asistencia-estado" value={estado} onChange={e => setEstado(e.target.value as 'PUNTUAL' | 'TARDANZA')}>
          <option value="PUNTUAL">Puntual</option><option value="TARDANZA">Tardanza</option>
        </select>
      </label>}
      <label htmlFor="asistencia-motivo">Motivo (obligatorio, de 5 a 500 caracteres)
        <textarea id="asistencia-motivo" rows={3} maxLength={500} value={motivo} onChange={e => setMotivo(e.target.value)} placeholder="Explica el motivo de la justificación o corrección." />
      </label>
      <div className="as-acciones-revision">
        <button className="ps-boton-primario" type="button" disabled={guardando || motivo.trim().length < 5} onClick={() => void guardarRevision()}>{guardando ? 'Guardando…' : 'Confirmar'}</button>
        <button className="ps-boton-secundario" type="button" disabled={guardando} onClick={() => setSeleccionado(null)}>Cancelar</button>
      </div>
    </section>}
  </div>
}
