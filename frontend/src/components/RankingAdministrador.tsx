import { useEffect, useState } from 'react'
import { consultar, ErrorApi } from '../lib/api'

type Ciclo = { cicloId: string; codigo: string; nombre: string }
type PublicacionResumen = { cicloId: string; cicloNombre: string; semana: number; publicadoEn: string }
type AlumnoRanking = { estudianteId: string; codigoEstudiante: string; nombres: string; apellidos: string; nota: number; puesto: number }
type Ranking = { cicloId: string; cicloNombre: string; semana: number; estado: string; alumnos: AlumnoRanking[] }

function mensajeError(error: unknown) {
  if (error instanceof ErrorApi && error.estado === 401) return 'Tu sesión ha finalizado. Vuelve a ingresar.'
  return error instanceof Error ? error.message : 'No se pudo consultar el ranking.'
}

export default function RankingAdministrador() {
  const [ciclos, setCiclos] = useState<Ciclo[]>([])
  const [cicloId, setCicloId] = useState('')
  const [publicaciones, setPublicaciones] = useState<PublicacionResumen[]>([])
  const [semana, setSemana] = useState('')
  const [ranking, setRanking] = useState<Ranking | null>(null)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    consultar<Ciclo[]>('/api/admin/ciclos?pagina=0&tamanio=100', abort.signal)
      .then(datos => {
        if (abort.signal.aborted) return
        setCiclos(datos)
        if (datos.length) setCicloId(datos[0].cicloId)
      })
      .catch(fallo => { if (!abort.signal.aborted) setError(mensajeError(fallo)) })
      .finally(() => { if (!abort.signal.aborted) setCargando(false) })
    return () => abort.abort()
  }, [])

  useEffect(() => {
    if (!cicloId) return
    const abort = new AbortController()
    setCargando(true)
    setError('')
    setPublicaciones([])
    setRanking(null)
    consultar<PublicacionResumen[]>(`/api/admin/notas/ciclos/${encodeURIComponent(cicloId)}`, abort.signal)
      .then(datos => {
        if (abort.signal.aborted) return
        setPublicaciones(datos)
        setSemana(datos.length ? String(datos[0].semana) : '')
      })
      .catch(fallo => { if (!abort.signal.aborted) setError(mensajeError(fallo)) })
      .finally(() => { if (!abort.signal.aborted) setCargando(false) })
    return () => abort.abort()
  }, [cicloId, intento])

  useEffect(() => {
    if (!cicloId || !semana) {
      setRanking(null)
      return
    }
    const abort = new AbortController()
    setCargando(true)
    setError('')
    consultar<Ranking>(`/api/admin/notas/ciclos/${encodeURIComponent(cicloId)}/semanas/${Number(semana)}/ranking`, abort.signal)
      .then(datos => { if (!abort.signal.aborted) setRanking(datos) })
      .catch(fallo => { if (!abort.signal.aborted) setError(mensajeError(fallo)) })
      .finally(() => { if (!abort.signal.aborted) setCargando(false) })
    return () => abort.abort()
  }, [cicloId, semana, intento])

  const ciclo = ciclos.find(c => c.cicloId === cicloId)
  return (
    <>
      <div className="ps-titulo">
        <p className="ps-antetitulo">SEGUIMIENTO ACADÉMICO</p>
        <h1>Ranking e historial</h1>
        <p>Consulta las publicaciones definitivas y el ranking completo por ciclo.</p>
      </div>
      <section className="ps-tarjeta" aria-labelledby="ranking-admin-titulo">
        <div className="ps-tarjeta-cabecera">
          <div><h2 id="ranking-admin-titulo">Publicaciones de notas</h2><p>{ciclo ? `${ciclo.codigo} · ${ciclo.nombre}` : 'Selecciona un ciclo'}</p></div>
          <button type="button" className="ps-boton-secundario" disabled={cargando} onClick={() => setIntento(v => v + 1)}>Actualizar</button>
        </div>
        <div className="ps-busqueda">
          <div className="ps-busqueda-campo">
            <label htmlFor="ranking-ciclo">Ciclo</label>
            <select id="ranking-ciclo" value={cicloId} onChange={e => setCicloId(e.target.value)}>
              <option value="">Seleccionar ciclo</option>
              {ciclos.map(c => <option key={c.cicloId} value={c.cicloId}>{c.codigo} · {c.nombre}</option>)}
            </select>
          </div>
          <div className="ps-busqueda-campo">
            <label htmlFor="ranking-semana">Publicación semanal</label>
            <select id="ranking-semana" value={semana} onChange={e => setSemana(e.target.value)} disabled={!publicaciones.length}>
              {publicaciones.length === 0 && <option value="">Sin publicaciones</option>}
              {publicaciones.map(p => <option key={p.semana} value={p.semana}>Semana {p.semana}</option>)}
            </select>
          </div>
        </div>
        {error && <p className="ps-error" role="alert">{error}</p>}
        {cargando ? <p className="ps-estado" role="status">Consultando publicaciones…</p>
          : publicaciones.length === 0 ? <div className="ps-estado"><strong>No hay publicaciones definitivas</strong><p>El ranking aparecerá cuando secretaría publique las notas de una semana.</p></div>
          : ranking && <div className="ps-tabla-contenedor" role="region" aria-label="Ranking académico completo" tabIndex={0}>
            <table className="ps-tabla">
              <thead><tr><th>Puesto</th><th>Código</th><th>Alumno</th><th>Nota</th></tr></thead>
              <tbody>{ranking.alumnos.slice().sort((a,b) => a.puesto-b.puesto || b.nota-a.nota || a.apellidos.localeCompare(b.apellidos)).map(a => (
                <tr key={a.estudianteId}><td><strong>{a.puesto}</strong></td><td><span className="ps-codigo">{a.codigoEstudiante}</span></td><td>{a.apellidos}, {a.nombres}</td><td>{a.nota} / 2000</td></tr>
              ))}</tbody>
            </table>
          </div>}
        {ranking && <p><a href={`/api/admin/notas/ciclos/${encodeURIComponent(cicloId)}/semanas/${Number(semana)}/excel`}>Descargar Excel con ranking completo</a></p>}
      </section>
    </>
  )
}
