import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import QRCode from 'qrcode'
import type { IScannerControls } from '@zxing/browser'
import { consultar, enviar, enviarArchivo } from '../lib/api'
import type { Sesion } from '../lib/api'
import './Asistencia.css'
import './PanelSecretaria.css'

type Registro = { id: string; codigo: string; alumno: string; turno: string; fecha: string; entradaEn: string; salidaEn: string | null; estado: string }
type Qr = { contenido: string; expiraEn: string | null }
const mensaje = (e: unknown) => e instanceof Error ? e.message : 'No se pudo completar la operación.'
const hora = (v: string | null) => v ? new Intl.DateTimeFormat('es-PE', { timeZone: 'America/Lima', hour: '2-digit', minute: '2-digit', second: '2-digit' }).format(new Date(v)) : '—'
function Tabla({ registros }: { registros: Registro[] }) {
  return <div className="as-tabla"><table><caption>Últimos registros · Hora de Lima · Máximo 500</caption><thead><tr><th>Fecha</th><th>Alumno</th><th>Turno</th><th>Entrada</th><th>Salida</th><th>Estado</th></tr></thead><tbody>
    {registros.map(r => <tr key={r.id}><td>{r.fecha.split('-').reverse().join('/')}</td><td><strong>{r.alumno}</strong><small>{r.codigo}</small></td><td>{r.turno}</td><td>{hora(r.entradaEn)}</td><td>{hora(r.salidaEn)}</td><td>{r.estado === 'TARDANZA' ? 'Tardanza' : 'Puntual'}</td></tr>)}
    {!registros.length && <tr><td colSpan={6}>Todavía no hay registros.</td></tr>}</tbody></table></div>
}
export function AsistenciaAlumno() {
  const [qr, setQr] = useState<Qr | null>(null)
  const [imagen, setImagen] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [registros, setRegistros] = useState<Registro[]>([])
  type Inasistencia = { asistenciaId: string; id: string | null; fecha: string; motivo: string | null; estado: string | null; solicitadoEn: string | null; observacionRevision: string | null; tieneArchivo: boolean }
  const [inasistencias, setInasistencias] = useState<Inasistencia[]>([])
  const [inasistenciaId, setInasistenciaId] = useState('')
  const [motivoJustificacion, setMotivoJustificacion] = useState('')
  const [archivoJustificacion, setArchivoJustificacion] = useState<File | null>(null)
  const [enviandoJustificacion, setEnviandoJustificacion] = useState(false)
  const [mensajeJustificacion, setMensajeJustificacion] = useState('')
  const [errorJustificacion, setErrorJustificacion] = useState('')
  const cargarJustificaciones = useCallback(async () => {
    try { setInasistencias(await consultar<Inasistencia[]>('/api/estudiante/justificaciones')); setErrorJustificacion('') }
    catch(e) { setErrorJustificacion(mensaje(e)) }
  }, [])
  useEffect(() => { void cargarJustificaciones() }, [cargarJustificaciones])
  async function enviarJustificacion(e: FormEvent<HTMLFormElement>) {
    e.preventDefault(); setErrorJustificacion(''); setMensajeJustificacion('')
    if (!inasistenciaId || motivoJustificacion.trim().length < 5) {
      setErrorJustificacion('Selecciona una inasistencia y explica el motivo (mínimo 5 caracteres).'); return
    }
    setEnviandoJustificacion(true)
    try {
      await enviar<void>('/api/estudiante/justificaciones', { asistenciaId: inasistenciaId, motivo: motivoJustificacion.trim() })
      if (archivoJustificacion) await enviarArchivo(`/api/estudiante/justificaciones/${inasistenciaId}/archivo`, archivoJustificacion)
      setMensajeJustificacion('Tu solicitud fue enviada a secretaría.')
      setMotivoJustificacion(''); setInasistenciaId(''); setArchivoJustificacion(null)
      await cargarJustificaciones()
    } catch(e) { setErrorJustificacion(mensaje(e)) }
    finally { setEnviandoJustificacion(false) }
  }
  useEffect(() => {
    const c = new AbortController()
    consultar<Registro[]>('/api/estudiante/mis-asistencias', c.signal).then(setRegistros).catch(e => { if (!c.signal.aborted) setError(mensaje(e)) })
    void cargarQr(c.signal)
    return () => { c.abort() }
  }, [])
  async function cargarQr(signal?: AbortSignal) {
    setOcupado(true); setError('')
    try {
      const nuevo = await enviar<Qr>('/api/estudiante/mi-qr')
      const data = await QRCode.toDataURL(nuevo.contenido, { width: 300, margin: 4, errorCorrectionLevel: 'M' })
      if (!signal?.aborted) { setImagen(data); setQr(nuevo) }
    } catch(e) { if (!signal?.aborted) setError(mensaje(e)) } finally { if (!signal?.aborted) setOcupado(false) }
  }
  return <section className="ps-tarjeta as-seccion"><h2>Mi QR y asistencia</h2><p>Este es tu QR personal permanente. Muéstralo al portero al ingresar y al salir. Se mantiene aunque cierres sesión o renueves tu matrícula; no compartas la imagen.</p>
    {error && <p className="ps-error" role="alert">{error}</p>}<div className="as-qr">
      {imagen && <img src={imagen} width="300" height="300" alt="QR personal de asistencia" />}
      {qr && <p>QR permanente activo.</p>}
      <button className="ps-boton-primario" disabled={ocupado} onClick={() => void cargarQr()}>{ocupado ? 'Cargando…' : 'Mostrar mi QR'}</button></div>
    <h3>Mis entradas y salidas</h3><button className="ps-boton-secundario" onClick={() => { setError(''); void consultar<Registro[]>('/api/estudiante/mis-asistencias').then(setRegistros).catch(e => setError(mensaje(e))) }}>Actualizar asistencia</button><Tabla registros={registros} />
    <h3>Solicitar justificación de inasistencia</h3>
    <p>Esta sección muestra las inasistencias de clases registradas en el sistema académico. Selecciona una y explica el motivo para que secretaría la revise.</p>
    {errorJustificacion && <p className="ps-error" role="alert">{errorJustificacion}</p>}
    {mensajeJustificacion && <p className="as-exito" role="status">{mensajeJustificacion}</p>}
    <form className="as-controles" onSubmit={enviarJustificacion}>
      <label>Inasistencia
        <select value={inasistenciaId} onChange={e => setInasistenciaId(e.target.value)}>
          <option value="">Selecciona una fecha</option>
          {inasistencias.filter(i => !i.estado || i.estado === 'RECHAZADA').map(i => <option key={i.asistenciaId} value={i.asistenciaId}>{i.fecha.split('-').reverse().join('/')} {i.estado === 'RECHAZADA' ? '· Solicitud rechazada' : ''}</option>)}
        </select>
      </label>
      <label>Motivo <textarea value={motivoJustificacion} onChange={e => setMotivoJustificacion(e.target.value)} maxLength={1000} rows={4} placeholder="Explica brevemente el motivo de tu inasistencia." /></label>
      <label>Documento o imagen (opcional, máximo 5 MB) <input type="file" accept="application/pdf,image/jpeg,image/png,image/webp" onChange={e => setArchivoJustificacion(e.target.files?.[0] ?? null)} /></label>
      {archivoJustificacion && <small>Archivo seleccionado: {archivoJustificacion.name}</small>}
      <button className="ps-boton-primario" type="submit" disabled={enviandoJustificacion || !inasistenciaId}>{enviandoJustificacion ? 'Enviando…' : 'Enviar solicitud'}</button>
    </form>
    <div className="as-tabla"><table><caption>Estado de mis solicitudes</caption><thead><tr><th>Fecha</th><th>Estado</th><th>Observación de secretaría</th><th>Archivo</th></tr></thead><tbody>
      {inasistencias.filter(i => i.estado).map(i => <tr key={i.asistenciaId}><td>{i.fecha.split('-').reverse().join('/')}</td><td>{i.estado}</td><td>{i.observacionRevision || '—'}</td><td>{i.tieneArchivo && i.id ? <a href={`/api/estudiante/justificaciones/${i.id}/archivo`}>Descargar</a> : '—'}</td></tr>)}
      {!inasistencias.some(i => i.estado) && <tr><td colSpan={4}>No tienes solicitudes registradas.</td></tr>}
    </tbody></table></div>
  </section>
}
type Props = { sesion: Sesion; ocupado: boolean; errorSesion: string; onSalir: () => Promise<void> }
export function PanelPortero({ sesion, ocupado, errorSesion, onSalir }: Props) {
  const video = useRef<HTMLVideoElement>(null)
  const controls = useRef<IScannerControls | null>(null)
  const enCurso = useRef(false)
  const ultimo = useRef({ texto: '', instante: 0 })
  const [camara, setCamara] = useState(false)
  const [tipo, setTipo] = useState<'ENTRADA' | 'SALIDA'>('ENTRADA')
  const [error, setError] = useState('')
  const [errorLista, setErrorLista] = useState('')
  const [aviso, setAviso] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [registros, setRegistros] = useState<Registro[]>([])
  const [celular, setCelular] = useState('')
  const [buscandoCelular, setBuscandoCelular] = useState(false)
  const actualizar = useCallback(async () => {
    try { setRegistros(await consultar<Registro[]>('/api/portero/asistencias')); setErrorLista('') }
    catch(e) { setErrorLista(mensaje(e)) }
  }, [])
  useEffect(() => { const inicial = window.setTimeout(() => void actualizar(), 0); const t = window.setInterval(() => void actualizar(), 15000); return () => { clearTimeout(inicial); clearInterval(t) } }, [actualizar])
  useEffect(() => {
    if (!camara) return
    let cancelado = false
    async function iniciar() {
      try {
        const { BrowserQRCodeReader } = await import('@zxing/browser')
        if (cancelado) return
        const reader = new BrowserQRCodeReader()
        const control = await reader.decodeFromVideoDevice(undefined, video.current!, resultado => {
          if (!resultado || cancelado || enCurso.current) return
          const texto = resultado.getText()
          if (texto === ultimo.current.texto && Date.now() - ultimo.current.instante < 4000) return
          ultimo.current = { texto, instante: Date.now() }; enCurso.current = true
          setEnviando(true); setError(''); setAviso('')
          void enviar<{ mensaje: string; registro: Registro }>('/api/portero/marcaciones', { token: texto, tipo })
            .then(async r => { if (!cancelado) { setAviso(`${r.registro.alumno}: ${r.mensaje}`); await actualizar() } })
            .catch(e => { if (!cancelado) setError(mensaje(e)) })
            .finally(() => { enCurso.current = false; if (!cancelado) setEnviando(false) })
        })
        if (cancelado) control.stop(); else controls.current = control
      } catch(e) {
        if (!cancelado) {
          setError(e instanceof DOMException && e.name === 'NotAllowedError' ? 'Permite el acceso a la cámara en el navegador y vuelve a intentarlo.' : 'No se pudo abrir la cámara. Revisa su conexión y cierra otras aplicaciones que la usen.')
          setCamara(false)
        }
      }
    }
    void iniciar()
    return () => { cancelado = true; controls.current?.stop(); controls.current = null }
  }, [camara, tipo, actualizar])
  return <div className="as-portero"><header className="as-cabecera"><div><strong>ACADEMIA CÍRCULO</strong><h1>Control de asistencia</h1><p>Portería · {sesion.nombres}</p></div><button className="ps-boton-secundario" disabled={ocupado || enviando} onClick={() => { setCamara(false); void onSalir() }}>Cerrar sesión</button></header>
    <main>{errorSesion && <p className="ps-error" role="alert">{errorSesion}</p>}
      <section className="ps-tarjeta as-seccion"><h2>Escanear QR del alumno</h2><p>Selecciona el movimiento antes de encender la cámara.</p>
        <div className="as-controles"><label>Movimiento <select disabled={camara || enviando} value={tipo} onChange={e => setTipo(e.target.value as 'ENTRADA' | 'SALIDA')}><option value="ENTRADA">Registrar entrada</option><option value="SALIDA">Registrar salida</option></select></label><button className="ps-boton-primario" disabled={enviando} onClick={() => { setError(''); setEnviando(false); if (!camara && (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia)) { setError('Para usar la cámara abre la página con HTTPS o en localhost.'); return }; setCamara(v => !v) }}>{camara ? 'Apagar cámara' : 'Encender cámara'}</button></div>
        <p className="as-modo">Modo actual: <strong>{tipo}</strong></p>{camara && <video ref={video} className="as-video" muted playsInline aria-label="Cámara para escanear QR" />}
        {enviando && <p role="status">Registrando…</p>}{error && <p className="ps-error" role="alert">{error}</p>}{aviso && <p className="as-exito" role="status">{aviso}</p>}
      </section>
      <section className="ps-tarjeta as-seccion">
        <h2>Registro manual por celular</h2>
        <p>Si el alumno no puede mostrar su QR, ingresa su celular registrado en la academia.</p>
        <form className="as-controles" onSubmit={async e => {
          e.preventDefault(); setError(''); setAviso('');
          const numero = celular.replace(/[\s-]/g, '').replace(/^\+51/, '');
          if (!/^9[0-9]{8}$/.test(numero)) { setError('Ingresa un celular peruano válido de 9 dígitos.'); return }
          setBuscandoCelular(true);
          try { const r = await enviar<{mensaje:string;registro:Registro}>('/api/portero/marcaciones-por-celular',{celular,tipo}); setAviso(r.registro.alumno + ': ' + r.mensaje); setCelular(''); await actualizar() }
          catch(e) { setError(mensaje(e)) } finally { setBuscandoCelular(false) }
        }}>
          <label>Celular del alumno <input type="tel" inputMode="numeric" autoComplete="off" placeholder="Ej. 987654321" value={celular} onChange={e=>setCelular(e.target.value)} maxLength={15}/></label>
          <button className="ps-boton-primario" type="submit" disabled={buscandoCelular || enviando}>{buscandoCelular ? 'Registrando…' : 'Registrar ' + tipo.toLowerCase()}</button>
        </form>
        {error && <p className="ps-error" role="alert">{error}</p>}{aviso && <p className="as-exito" role="status">{aviso}</p>}
      </section>
      <section className="ps-tarjeta as-seccion"><h2>Alumnos registrados hoy</h2><p>Hora de Lima · Actualización cada 15 segundos.</p><button className="ps-boton-secundario" onClick={() => void actualizar()}>Actualizar tabla</button>{errorLista && <p className="ps-error" role="alert">{errorLista}</p>}<Tabla registros={registros} /></section>
    </main></div>
}
