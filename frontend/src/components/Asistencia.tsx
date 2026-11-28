import { useCallback, useEffect, useRef, useState } from 'react'
import QRCode from 'qrcode'
import type { IScannerControls } from '@zxing/browser'
import { consultar, enviar } from '../lib/api'
import type { Sesion } from '../lib/api'
import './Asistencia.css'
import './PanelSecretaria.css'

type Registro = { id: string; codigo: string; alumno: string; turno: string; fecha: string; entradaEn: string; salidaEn: string | null; estado: string }
type Qr = { contenido: string; expiraEn: string }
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
  const [ahora, setAhora] = useState(() => Date.now())
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [registros, setRegistros] = useState<Registro[]>([])
  useEffect(() => {
    const c = new AbortController()
    consultar<Registro[]>('/api/estudiante/mis-asistencias', c.signal).then(setRegistros).catch(e => { if (!c.signal.aborted) setError(mensaje(e)) })
    const t = window.setInterval(() => setAhora(Date.now()), 1000)
    return () => { c.abort(); clearInterval(t) }
  }, [])
  async function generar() {
    setOcupado(true); setError(''); setImagen(''); setQr(null)
    try {
      const nuevo = await enviar<Qr>('/api/estudiante/mi-qr')
      setImagen(await QRCode.toDataURL(nuevo.contenido, { width: 300, margin: 4, errorCorrectionLevel: 'M' }))
      setQr(nuevo); setAhora(Date.now())
    } catch(e) { setError(mensaje(e)) } finally { setOcupado(false) }
  }
  const segundos = qr ? Math.max(0, Math.ceil((Date.parse(qr.expiraEn) - ahora) / 1000)) : 0
  return <section className="ps-tarjeta as-seccion"><h2>Mi QR y asistencia</h2><p>Genera tu QR al llegar o salir y muéstralo al portero. Dura 5 minutos. Al generar otro, el anterior deja de funcionar.</p>
    {error && <p className="ps-error" role="alert">{error}</p>}<div className="as-qr">
      {imagen && segundos > 0 && <img src={imagen} width="300" height="300" alt="QR personal de asistencia" />}
      {qr && <p>{segundos > 0 ? `Válido durante ${Math.floor(segundos / 60)}:${String(segundos % 60).padStart(2, '0')}` : 'Tu QR venció. Genera uno nuevo.'}</p>}
      <button className="ps-boton-primario" disabled={ocupado} onClick={() => void generar()}>{ocupado ? 'Generando…' : 'Generar mi QR'}</button></div>
    <h3>Mis entradas y salidas</h3><button className="ps-boton-secundario" onClick={() => { setError(''); void consultar<Registro[]>('/api/estudiante/mis-asistencias').then(setRegistros).catch(e => setError(mensaje(e))) }}>Actualizar asistencia</button><Tabla registros={registros} />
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
      </section><section className="ps-tarjeta as-seccion"><h2>Alumnos registrados hoy</h2><p>Hora de Lima · Actualización cada 15 segundos.</p><button className="ps-boton-secundario" onClick={() => void actualizar()}>Actualizar tabla</button>{errorLista && <p className="ps-error" role="alert">{errorLista}</p>}<Tabla registros={registros} /></section>
    </main></div>
}
