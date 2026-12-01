import SolicitudesAsistencia from './SolicitudesAsistencia'
import { useCallback, useEffect, useRef, useState } from 'react'
import QRCode from 'qrcode'
import type { IScannerControls } from '@zxing/browser'
import { consultar, enviar } from '../lib/api'
import type { Sesion } from '../lib/api'
import './Asistencia.css'
import './PanelSecretaria.css'

type Registro = { id: string; codigo: string; alumno: string; ciclo: string; turno: string; fecha: string; entradaEn: string | null; salidaEn: string | null; estado: string; metodoEntrada?: string; metodoSalida?: string; justificada?: boolean; motivoRevision?: string | null }
type AlumnoManual = { estudianteId: string; codigo: string; alumno: string; ciclo: string; turno: string }
type Qr = { contenido: string; expiraEn: string | null }
const mensaje = (e: unknown) => e instanceof Error ? e.message : 'No se pudo completar la operación.'
const hora = (v: string | null) => v ? new Intl.DateTimeFormat('es-PE', { timeZone: 'America/Lima', hour: '2-digit', minute: '2-digit', second: '2-digit' }).format(new Date(v)) : '—'
function Tabla({ registros }: { registros: Registro[] }) {
  return <div className="as-tabla"><table><caption>Registros del día · Hora de Lima</caption><thead><tr><th>Fecha</th><th>Alumno</th><th>Ciclo</th><th>Turno</th><th>Entrada</th><th>Salida</th><th>Estado</th></tr></thead><tbody>
    {registros.map(r => <tr key={r.id}><td>{r.fecha.split('-').reverse().join('/')}</td><td><strong>{r.alumno}</strong><small>{r.codigo}</small></td><td>{r.ciclo}</td><td>{r.turno}</td><td>{hora(r.entradaEn)}{r.metodoEntrada === 'MANUAL' && <small>Registro manual</small>}</td><td>{hora(r.salidaEn)}{r.metodoSalida === 'MANUAL' && <small>Registro manual</small>}</td><td>{r.estado === 'TARDANZA' ? (r.justificada ? 'Tardanza justificada' : 'Tardanza') : r.estado === 'FALTA' ? (r.justificada ? 'Falta justificada' : 'Falta') : 'Puntual'}</td></tr>)}
    {!registros.length && <tr><td colSpan={7}>Todavía no hay registros.</td></tr>}</tbody></table></div>
}
export function AsistenciaAlumno() {
  const [qr, setQr] = useState<Qr | null>(null)
  const [imagen, setImagen] = useState('')
  const [ocupado, setOcupado] = useState(true)
  const [error, setError] = useState('')
  const [registros, setRegistros] = useState<Registro[]>([])
  useEffect(() => {
    const c = new AbortController()
    consultar<Registro[]>('/api/estudiante/mis-asistencias', c.signal)
      .then(setRegistros)
      .catch(e => { if (!c.signal.aborted) setError(mensaje(e)) })
    async function cargarQr() {
      try {
        const nuevo = await enviar<Qr>('/api/estudiante/mi-qr')
        const data = await QRCode.toDataURL(nuevo.contenido, { width: 360, margin: 4, errorCorrectionLevel: 'H' })
        setQr(nuevo)
        setImagen(data)
      } catch (e) {
        setError(mensaje(e))
      } finally {
        setOcupado(false)
      }
    }
    void cargarQr()
    return () => c.abort()
  }, [])
  return <section className="ps-tarjeta as-seccion"><h2>Mi QR y asistencia</h2><p>Este es tu QR personal, fijo y único. Conserva el mismo aunque cambies de ciclo o regreses después de un retiro. Muéstralo al portero para registrar tu entrada o salida.</p>
    {error && <p className="ps-error" role="alert">{error}</p>}<div className="as-qr" aria-busy={ocupado}>
      {ocupado && <p role="status">Cargando tu QR personal…</p>}
      {imagen && <img src={imagen} width="360" height="360" alt="QR fijo y personal de asistencia" />}
      {qr && <p>QR personal activo · No tiene fecha de vencimiento.</p>}
      {imagen && <a className="ps-boton-secundario" href={imagen} download="academia-circulo-qr.png">Descargar QR para imprimir</a>}
    </div>
    <h3>Mis entradas y salidas</h3><button className="ps-boton-secundario" onClick={() => { setError(''); void consultar<Registro[]>('/api/estudiante/mis-asistencias').then(setRegistros).catch(e => setError(mensaje(e))) }}>Actualizar asistencia</button><Tabla registros={registros} /><SolicitudesAsistencia registros={registros} />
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
  const [celularManual, setCelularManual] = useState('')
  const [alumnoManual, setAlumnoManual] = useState<AlumnoManual | null>(null)
  const [buscandoManual, setBuscandoManual] = useState(false)
  const [confirmandoManual, setConfirmandoManual] = useState(false)
  const [errorManual, setErrorManual] = useState('')
  const actualizar = useCallback(async () => {
    try { setRegistros(await consultar<Registro[]>('/api/portero/asistencias')); setErrorLista('') }
    catch(e) { setErrorLista(mensaje(e)) }
  }, [])
  async function buscarManual() {
    setBuscandoManual(true); setErrorManual(''); setAlumnoManual(null)
    try {
      const encontrado = await consultar<AlumnoManual>(`/api/portero/buscar-alumno?celular=${encodeURIComponent(celularManual.trim())}`)
      setAlumnoManual(encontrado)
    } catch (e) { setErrorManual(mensaje(e)) }
    finally { setBuscandoManual(false) }
  }
  async function confirmarManual() {
    if (!alumnoManual) return
    setConfirmandoManual(true); setErrorManual(''); setAviso('')
    try {
      const respuesta = await enviar<{ mensaje: string; registro: Registro }>('/api/portero/marcaciones-manuales', { estudianteId: alumnoManual.estudianteId, tipo })
      setAviso(`${respuesta.registro.alumno}: ${respuesta.mensaje} (registro manual)`)
      setAlumnoManual(null); setCelularManual('')
      await actualizar()
    } catch (e) { setErrorManual(mensaje(e)) }
    finally { setConfirmandoManual(false) }
  }
  useEffect(() => { const inicial = window.setTimeout(() => void actualizar(), 0); const t = window.setInterval(() => void actualizar(), 15000); return () => { clearTimeout(inicial); clearInterval(t) } }, [actualizar])
  useEffect(() => {
    if (!camara) return
    let cancelado = false
    async function iniciar() {
      try {
        const { BrowserQRCodeReader } = await import('@zxing/browser')
        if (cancelado) return
        const reader = new BrowserQRCodeReader()
        const dispositivos = await BrowserQRCodeReader.listVideoInputDevices()
        const camaraTrasera = dispositivos.find(d => /back|rear|environment|trasera/i.test(d.label)) ?? dispositivos.at(-1)
        const control = await reader.decodeFromVideoDevice(camaraTrasera?.deviceId, video.current!, resultado => {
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
      </section>      <section className="ps-tarjeta as-seccion"><h2>Búsqueda manual por celular</h2><p>Si el alumno no puede mostrar su QR, búscalo por su celular y confirma sus datos antes de registrar.</p>
        <div className="as-controles"><label htmlFor="as-celular-manual">Celular del alumno<input id="as-celular-manual" type="tel" inputMode="numeric" autoComplete="off" placeholder="9 dígitos o +51" maxLength={12} value={celularManual} onChange={e => { setCelularManual(e.target.value); setAlumnoManual(null); setErrorManual('') }} /></label><button className="ps-boton-secundario" disabled={buscandoManual || confirmandoManual || !celularManual.trim()} onClick={() => void buscarManual()}>{buscandoManual ? 'Buscando…' : 'Buscar alumno'}</button></div>
        {alumnoManual && <div className="as-alumno-encontrado"><strong>{alumnoManual.alumno}</strong><span>Código: {alumnoManual.codigo}</span><span>Ciclo: {alumnoManual.ciclo} · Turno: {alumnoManual.turno}</span><p>Movimiento seleccionado: <strong>{tipo}</strong></p><button className="ps-boton-primario" disabled={confirmandoManual || enviando} onClick={() => void confirmarManual()}>{confirmandoManual ? 'Registrando…' : `Confirmar ${tipo === 'ENTRADA' ? 'entrada' : 'salida'} manual`}</button></div>}
        {errorManual && <p className="ps-error" role="alert">{errorManual}</p>}
      </section>
      <section className="ps-tarjeta as-seccion"><h2>Alumnos registrados hoy</h2><p>Hora de Lima · Actualización cada 15 segundos.</p><button className="ps-boton-secundario" onClick={() => void actualizar()}>Actualizar tabla</button>{errorLista && <p className="ps-error" role="alert">{errorLista}</p>}<Tabla registros={registros} /></section>
    </main></div>
}
