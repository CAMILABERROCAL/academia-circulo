import { useEffect, useRef, useState } from 'react'
import { consultar, enviar } from '../lib/api'
import RegistrarMatricula from './RegistrarMatricula'

type Alumno = { estudianteId: string; codigoEstudiante: string; nombres: string; apellidos: string }
type Actual = { matriculaId: string; nombreCiclo: string; nombreTurno: string }
type Movimiento = { accion: string; motivo: string; creadoEn: string; responsable: string; cicloAnterior: string; cicloNuevo: string | null }
export default function GestionMatricula({ alumno, onCerrar }: { alumno: Alumno; onCerrar: () => void }) {
  const dialogo = useRef<HTMLDialogElement>(null)
  const [actual, setActual] = useState<Actual | null>(null)
  const [historial, setHistorial] = useState<Movimiento[]>([])
  const [cargando, setCargando] = useState(true)
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [motivo, setMotivo] = useState('')
  const [accion, setAccion] = useState<'CAMBIO' | 'CONTINUIDAD' | null>(null)
  useEffect(() => {
    const control = new AbortController()
    const base = `/api/secretaria/estudiantes/${alumno.estudianteId}`
    Promise.all([consultar<{ matricula: Actual | null }>(`${base}/matricula-activa`, control.signal), consultar<Movimiento[]>(`${base}/movimientos-matricula`, control.signal)])
      .then(([a, h]) => { if (!control.signal.aborted) { setActual(a.matricula); setHistorial(h) } })
      .catch(e => { if (!control.signal.aborted) setError(e instanceof Error ? e.message : 'No se pudo cargar la matrícula.') })
      .finally(() => { if (!control.signal.aborted) setCargando(false) })
    return () => control.abort()
  }, [alumno.estudianteId])
  useEffect(() => {
    const d = dialogo.current
    if (!accion && d && !d.open) d.showModal()
    return () => d?.close()
  }, [accion])
  async function retirar() {
    if (!actual || ocupado || !motivo.trim()) return
    if (!window.confirm('¿Registrar el retiro? Se conservará el historial del alumno.')) return
    setOcupado(true); setError('')
    try {
      await enviar(`/api/secretaria/estudiantes/${alumno.estudianteId}/movimientos-matricula`, { matriculaAnteriorId: actual.matriculaId, accion: 'RETIRO', motivo })
      onCerrar()
    } catch (e) { setError(e instanceof Error ? e.message : 'No se pudo registrar el retiro.') }
    finally { setOcupado(false) }
  }
  if (accion && actual) return <RegistrarMatricula alumno={alumno} onCerrar={onCerrar} movimiento={{ matriculaAnteriorId: actual.matriculaId, accion, motivo }} />
  return <dialog ref={dialogo} className="fe-dialogo" aria-labelledby="gestion-matricula-titulo" onCancel={e => { e.preventDefault(); if (!ocupado) onCerrar() }} style={{ maxWidth: 720, width: '90%', padding: 24 }}>
    <h2 id="gestion-matricula-titulo">Matrícula de {alumno.nombres} {alumno.apellidos}</h2>
    {error && <p role="alert" className="ps-error">{error}</p>}
    {cargando ? <p>Cargando…</p> : actual ? <>
      <p>{actual.nombreCiclo} · {actual.nombreTurno}</p>
      <label htmlFor="motivo-matricula">Motivo del movimiento</label>
      <textarea id="motivo-matricula" maxLength={500} value={motivo} onChange={e => setMotivo(e.target.value)} style={{ width: '100%', minHeight: 80, padding: 12, font: 'inherit', border: '1px solid #cbd9eb', borderRadius: 10 }} />
      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12, margin: '16px 0' }}>
        <button className="ps-boton-primario" disabled={ocupado || !motivo.trim()} onClick={() => setAccion('CAMBIO')}>Cambiar de ciclo</button>
        <button className="ps-boton-primario" disabled={ocupado || !motivo.trim()} onClick={() => setAccion('CONTINUIDAD')}>Continúa en nuevo ciclo</button>
        <button className="ps-boton-secundario" disabled={ocupado || !motivo.trim()} onClick={() => void retirar()}>Se retira</button>
      </div>
    </> : <p>Sin matrícula activa. Puedes matricularlo desde el listado de alumnos.</p>}
    <h3>Historial de movimientos</h3>
    {!cargando && historial.length === 0 && <p>Sin movimientos registrados.</p>}
    {historial.map((m, i) => <p key={i}><strong>{m.accion}</strong> · {m.cicloAnterior}{m.cicloNuevo ? ` → ${m.cicloNuevo}` : ''}<br />{m.motivo}<br /><small>{m.responsable} · {new Date(m.creadoEn).toLocaleString('es-PE', { timeZone: 'America/Lima' })}</small></p>)}
    <button className="ps-boton-secundario" disabled={ocupado} onClick={onCerrar}>Cerrar</button>
  </dialog>
}
