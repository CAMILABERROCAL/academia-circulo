import { useEffect, useState } from 'react'
import { consultar, enviar, ErrorApi } from '../lib/api'

type Ciclo = {
  cicloId: string
  codigo: string
  nombre: string
  estado: string
}

type AlumnoNota = {
  estudianteId: string
  codigoEstudiante: string
  nombres: string
  apellidos: string
  nota: number | null
  puesto: number | null
}

type Publicacion = {
  publicacionId: string | null
  cicloId: string
  semana: number
  estado: 'BORRADOR' | 'PUBLICADA'
  alumnos: AlumnoNota[]
}

function mensajeError(error: unknown) {
  if (error instanceof ErrorApi && error.estado === 401) {
    return 'Tu sesión ha finalizado. Vuelve a ingresar.'
  }
  return error instanceof Error ? error.message : 'No se pudo completar la operación.'
}

export default function NotasSecretaria() {
  const [ciclos, setCiclos] = useState<Ciclo[]>([])
  const [cicloId, setCicloId] = useState('')
  const [semana, setSemana] = useState('1')
  const [publicacion, setPublicacion] = useState<Publicacion | null>(null)
  const [cargandoCiclos, setCargandoCiclos] = useState(true)
  const [cargando, setCargando] = useState(false)
  const [guardando, setGuardando] = useState(false)
  const [error, setError] = useState('')
  const [aviso, setAviso] = useState('')
  const [intento, setIntento] = useState(0)

  useEffect(() => {
    const abort = new AbortController()
    consultar<Ciclo[]>('/api/secretaria/ciclos?pagina=0&tamanio=100', abort.signal)
      .then(datos => {
        if (abort.signal.aborted) return
        const disponibles = datos.filter(c => c.estado !== 'CANCELADO')
        setCiclos(disponibles)
        if (disponibles.length > 0) setCicloId(disponibles[0].cicloId)
      })
      .catch(fallo => {
        if (!abort.signal.aborted) setError(mensajeError(fallo))
      })
      .finally(() => {
        if (!abort.signal.aborted) setCargandoCiclos(false)
      })
    return () => abort.abort()
  }, [])

  useEffect(() => {
    if (!cicloId || !Number.isInteger(Number(semana)) || Number(semana) < 1 ) {
      setPublicacion(null)
      setCargando(false)
      return
    }
    const abort = new AbortController()
    async function cargar() {
      setCargando(true)
      setError('')
      setAviso('')
      try {
        const datos = await consultar<Publicacion>(
          `/api/secretaria/notas/${encodeURIComponent(cicloId)}/${Number(semana)}`,
          abort.signal,
        )
        if (!abort.signal.aborted) setPublicacion(datos)
      } catch (fallo) {
        if (!abort.signal.aborted) {
          setPublicacion(null)
          setError(mensajeError(fallo))
        }
      } finally {
        if (!abort.signal.aborted) setCargando(false)
      }
    }
    void cargar()
    return () => abort.abort()
  }, [cicloId, semana, intento])

  function cambiarNota(estudianteId: string, valor: string) {
    setPublicacion(actual => actual ? {
      ...actual,
      alumnos: actual.alumnos.map(alumno =>
        alumno.estudianteId === estudianteId
          ? { ...alumno, nota: valor === '' ? null : Number(valor) }
          : alumno,
      ),
    } : actual)
  }

  async function guardar() {
    if (!publicacion || publicacion.estado !== 'BORRADOR') return
    setGuardando(true)
    setError('')
    setAviso('')
    try {
      const datos = await enviar<Publicacion>(
        `/api/secretaria/notas/${encodeURIComponent(cicloId)}/${Number(semana)}`,
        {
          notas: publicacion.alumnos.map(alumno => ({
            estudianteId: alumno.estudianteId,
            nota: alumno.nota,
          })),
        },
        'PUT',
      )
      setPublicacion(datos)
      setAviso('Borrador guardado. Las filas vacías siguen pendientes; registra 0 si el alumno no rindió.')
    } catch (fallo) {
      setError(mensajeError(fallo))
    } finally {
      setGuardando(false)
    }
  }

  async function publicar() {
    if (!publicacion || publicacion.estado !== 'BORRADOR') return
    if (!window.confirm('La publicación será definitiva y no se podrán editar las notas. ¿Deseas continuar?')) return
    setGuardando(true)
    setError('')
    setAviso('')
    try {
      const borradorGuardado = await enviar<Publicacion>(
        `/api/secretaria/notas/${encodeURIComponent(cicloId)}/${Number(semana)}`,
        {
          notas: publicacion.alumnos.map(alumno => ({
            estudianteId: alumno.estudianteId,
            nota: alumno.nota,
          })),
        },
        'PUT',
      )
      setPublicacion(borradorGuardado)
      const datos = await enviar<Publicacion>(
        `/api/secretaria/notas/${encodeURIComponent(cicloId)}/${Number(semana)}/publicar`,
        undefined,
        'POST',
      )
      setPublicacion(datos)
      setAviso('Notas publicadas definitivamente para este ciclo y semana.')
    } catch (fallo) {
      setError(mensajeError(fallo))
    } finally {
      setGuardando(false)
    }
  }

  const pendientes = publicacion?.alumnos.filter(a => a.nota === null || a.nota === undefined).length ?? 0
  const seleccion = ciclos.find(c => c.cicloId === cicloId)

  return (
    <>
      <div className="ps-titulo">
        <p className="ps-antetitulo">GESTIÓN ACADÉMICA</p>
        <h1>Notas semanales</h1>
        <p>Registra una nota general de 0 a 2000 por alumno. La publicación es conjunta y definitiva.</p>
      </div>

      <section className="ps-tarjeta" aria-labelledby="notas-titulo">
        <div className="ps-tarjeta-cabecera">
          <div>
            <h2 id="notas-titulo">Registro de calificaciones</h2>
            <p>{seleccion ? `${seleccion.codigo} · ${seleccion.nombre}` : 'Selecciona un ciclo'}</p>
          </div>
          <button type="button" className="ps-boton-secundario" disabled={cargando || cargandoCiclos} onClick={() => setIntento(v => v + 1)}>Actualizar</button>
        </div>

        <div className="ps-busqueda">
          <div className="ps-busqueda-campo">
            <label htmlFor="notas-ciclo">Ciclo</label>
            <select id="notas-ciclo" value={cicloId} disabled={cargandoCiclos || guardando} onChange={e => setCicloId(e.target.value)}>
              <option value="">Seleccionar ciclo</option>
              {ciclos.map(c => <option key={c.cicloId} value={c.cicloId}>{c.codigo} · {c.nombre}</option>)}
            </select>
          </div>
          <div className="ps-busqueda-campo">
            <label htmlFor="notas-semana">Semana</label>
            <input id="notas-semana" type="number" min="1" step="1" value={semana} disabled={guardando} onChange={e => setSemana(e.target.value)} />
          </div>
        </div>

        {error && <p className="ps-error" role="alert">{error}</p>}
        {aviso && <p role="status">{aviso}</p>}

        {cargandoCiclos ? <p className="ps-estado" role="status">Cargando ciclos…</p>
          : ciclos.length === 0 ? <div className="ps-estado"><strong>No hay ciclos disponibles</strong><p>Registra un ciclo antes de ingresar notas.</p></div>
          : cargando ? <p className="ps-estado" role="status">Cargando alumnos y notas…</p>
          : publicacion ? (
            <>
              <div className="ps-tarjeta-cabecera">
                <p><strong>Estado:</strong> {publicacion.estado === 'PUBLICADA' ? 'Publicación definitiva' : 'Borrador'}</p>
                <p><strong>Pendientes:</strong> {pendientes} de {publicacion.alumnos.length}</p>
              </div>
              {publicacion.alumnos.length === 0 ? <div className="ps-estado"><strong>No hay alumnos con matrícula activa</strong><p>Este ciclo no tiene alumnos para registrar en esta semana.</p></div>
                : <div className="ps-tabla-contenedor" role="region" aria-label="Tabla de notas" tabIndex={0}>
                  <table className="ps-tabla">
                    <thead><tr><th>Código</th><th>Alumno</th><th>Nota general</th><th>Estado</th></tr></thead>
                    <tbody>
                      {publicacion.alumnos.map(alumno => (
                        <tr key={alumno.estudianteId}>
                          <td><span className="ps-codigo">{alumno.codigoEstudiante}</span></td>
                          <td>{alumno.apellidos}, {alumno.nombres}</td>
                          <td>
                            <input
                              aria-label={`Nota de ${alumno.nombres} ${alumno.apellidos}`}
                              type="number"
                              min="0"
                              max="2000"
                              step="1"
                              value={alumno.nota ?? ''}
                              disabled={guardando || publicacion.estado === 'PUBLICADA'}
                              placeholder="Pendiente"
                              onChange={e => cambiarNota(alumno.estudianteId, e.target.value)}
                            />
                          </td>
                          <td>{alumno.nota === null || alumno.nota === undefined ? 'Pendiente' : 'Registrada'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>}
              <p>Una nota de <strong>0</strong> es válida y significa que el alumno no rindió. Una celda vacía es una nota pendiente.</p>
              <p><a href={`/api/secretaria/notas/${encodeURIComponent(cicloId)}/${Number(semana)}/excel`}>Descargar Excel de notas (sin puestos)</a></p>
              {publicacion.estado === 'BORRADOR' && (
                <div className="ps-paginacion">
                  <button type="button" className="ps-boton-secundario" disabled={guardando || publicacion.alumnos.length === 0} onClick={() => void guardar()}>{guardando ? 'Guardando…' : 'Guardar borrador'}</button>
                  <button type="button" className="ps-boton-primario" disabled={guardando || pendientes > 0 || publicacion.alumnos.length === 0} onClick={() => void publicar()}>{guardando ? 'Procesando…' : 'Publicar definitivamente'}</button>
                </div>
              )}
            </>
          ) : null}
      </section>
    </>
  )
}
