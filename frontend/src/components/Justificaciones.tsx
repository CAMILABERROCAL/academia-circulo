import { useCallback, useEffect, useState } from 'react'
import { consultar, enviar } from '../lib/api'

type Justificacion = {
  id: string
  asistenciaId: string
  alumno: string
  codigo: string
  fecha: string
  motivo: string
  estado: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA' | 'ANULADA'
  solicitadoEn: string
  observacionRevision: string | null
  version: number
  tieneArchivo: boolean
}

function fecha(valor: string) {
  return new Date(valor).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' })
}

export default function Justificaciones() {
  const [items, setItems] = useState<Justificacion[]>([])
  const [observaciones, setObservaciones] = useState<Record<string, string>>({})
  const [cargando, setCargando] = useState(true)
  const [ocupado, setOcupado] = useState<string | null>(null)
  const [error, setError] = useState('')
  const [aviso, setAviso] = useState('')

  const cargar = useCallback(async () => {
    setCargando(true)
    setError('')
    try { setItems(await consultar<Justificacion[]>('/api/secretaria/justificaciones')) }
    catch (e) { setError(e instanceof Error ? e.message : 'No se pudieron cargar las justificaciones.') }
    finally { setCargando(false) }
  }, [])

  useEffect(() => { void cargar() }, [cargar])

  async function revisar(item: Justificacion, estado: 'APROBADA' | 'RECHAZADA') {
    setOcupado(item.id); setError(''); setAviso('')
    try {
      await enviar<void>(`/api/secretaria/justificaciones/${item.id}/revision`, {
        estado, observacion: observaciones[item.id] ?? '', version: item.version,
      })
      setAviso(`La justificación de ${item.alumno} fue ${estado === 'APROBADA' ? 'aprobada' : 'rechazada'}.`)
      await cargar()
    } catch (e) { setError(e instanceof Error ? e.message : 'No se pudo guardar la revisión.') }
    finally { setOcupado(null) }
  }

  const pendientes = items.filter(x => x.estado === 'PENDIENTE').length
  return <section className="ps-tarjeta as-seccion">
    <div className="ps-tarjeta-cabecera">
      <div><h1>Justificaciones de asistencia</h1><p>{pendientes} solicitudes pendientes de revisión.</p></div>
      <button className="ps-boton-secundario" type="button" onClick={() => void cargar()} disabled={cargando}>Actualizar</button>
    </div>
    {error && <p className="ps-error" role="alert">{error}</p>}
    {aviso && <p className="as-exito" role="status">{aviso}</p>}
    {cargando ? <p role="status">Cargando solicitudes…</p> : items.length === 0 ? <p>No hay justificaciones registradas.</p> :
      <div className="ps-tabla-contenedor"><table className="ps-tabla">
        <thead><tr><th>Fecha de clase</th><th>Alumno</th><th>Motivo</th><th>Estado</th><th>Adjunto</th><th>Revisión</th></tr></thead>
        <tbody>{items.map(item => <tr key={item.id}>
          <td>{item.fecha.split('-').reverse().join('/')}</td>
          <td><strong>{item.alumno}</strong><small>{item.codigo}</small></td>
          <td>{item.motivo}<small>Solicitada: {fecha(item.solicitadoEn)}</small></td>
          <td>{item.estado}</td>
          <td>{item.tieneArchivo ? <a href={`/api/secretaria/justificaciones/${item.id}/archivo`}>Descargar archivo</a> : '—'}</td>
          <td>{item.estado === 'PENDIENTE' ? <div style={{display:'grid',gap:8,minWidth:190}}>
            <textarea aria-label={`Observación para ${item.alumno}`} maxLength={500} placeholder="Observación (opcional)" value={observaciones[item.id] ?? ''} onChange={e=>setObservaciones(v=>({...v,[item.id]:e.target.value}))}/>
            <div style={{display:'flex',gap:6,flexWrap:'wrap'}}>
              <button type="button" className="ps-boton-primario" disabled={ocupado!==null} onClick={()=>void revisar(item,'APROBADA')}>{ocupado===item.id?'Guardando…':'Aprobar'}</button>
              <button type="button" className="ps-boton-secundario" disabled={ocupado!==null} onClick={()=>void revisar(item,'RECHAZADA')}>Rechazar</button>
            </div>
          </div> : <span>{item.observacionRevision || 'Sin observación'}</span>}</td>
        </tr>)}</tbody>
      </table></div>}
  </section>
}
