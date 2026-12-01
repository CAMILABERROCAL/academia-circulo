import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { consultar, ErrorApi } from '../lib/api'

type Alumno = {
  estudianteId: string
  codigoEstudiante: string
  nombres: string
  apellidos: string
  tieneMatriculaActiva: boolean
}

type PaginaAlumnos = {
  estudiantes: Alumno[]
  pagina: number
  tamanio: number
  totalElementos: number
  totalPaginas: number
}

const TAMANIO = 20

export default function AlumnosAdministrador() {
  const [texto, setTexto] = useState('')
  const [busqueda, setBusqueda] = useState('')
  const [pagina, setPagina] = useState(0)
  const [datos, setDatos] = useState<PaginaAlumnos | null>(null)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)

  useEffect(() => {
    const controlador = new AbortController()
    async function cargar() {
      setCargando(true)
      setError('')
      const params = new URLSearchParams({
        pagina: String(pagina),
        tamanio: String(TAMANIO),
        busqueda,
      })
      try {
        const resultado = await consultar<PaginaAlumnos>(
          `/api/admin/estudiantes?${params}`,
          controlador.signal,
        )
        if (!controlador.signal.aborted) setDatos(resultado)
      } catch (fallo) {
        if (controlador.signal.aborted) return
        setDatos(null)
        setError(fallo instanceof ErrorApi && fallo.estado === 401
          ? 'Tu sesión ha finalizado. Vuelve a ingresar.'
          : fallo instanceof Error ? fallo.message : 'No se pudo consultar a los alumnos.')
      } finally {
        if (!controlador.signal.aborted) setCargando(false)
      }
    }
    void cargar()
    return () => controlador.abort()
  }, [pagina, busqueda, intento])

  function buscar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    setPagina(0)
    setBusqueda(texto.trim())
    setIntento(v => v + 1)
  }

  return (
    <section className="ps-tarjeta" aria-labelledby="admin-alumnos-titulo">
      <div className="ps-tarjeta-cabecera">
        <div>
          <h2 id="admin-alumnos-titulo">Consulta de alumnos</h2>
          <p>{cargando ? 'Consultando registros…' : datos ? `${datos.totalElementos} alumnos registrados` : 'Listado general de estudiantes'}</p>
        </div>
      </div>
      <form className="ps-busqueda" onSubmit={buscar}>
        <div className="ps-busqueda-campo">
          <label htmlFor="admin-buscar-alumno">Buscar por código, nombre o apellido</label>
          <input id="admin-buscar-alumno" type="search" maxLength={120}
            placeholder="Código o nombre del alumno" value={texto}
            onChange={e => setTexto(e.target.value)} />
        </div>
        <button className="ps-boton-primario" type="submit">Buscar</button>
        {(texto || busqueda) && <button className="ps-boton-secundario" type="button"
          onClick={() => { setTexto(''); setBusqueda(''); setPagina(0); setIntento(v => v + 1) }}>Limpiar</button>}
      </form>
      <div aria-busy={cargando}>
        {cargando ? <p className="ps-estado" role="status">Cargando alumnos…</p>
          : error ? <div className="ps-estado"><p className="ps-error" role="alert">{error}</p>
            <button className="ps-boton-secundario" type="button" onClick={() => setIntento(v => v + 1)}>Reintentar</button></div>
          : !datos?.estudiantes.length ? <p className="ps-estado">No se encontraron alumnos.</p>
            : <div className="ps-tabla-contenedor" role="region" aria-label="Alumnos registrados" tabIndex={0}>
              <table className="ps-tabla">
                <thead><tr><th>Código</th><th>Nombres</th><th>Apellidos</th><th>Matrícula</th></tr></thead>
                <tbody>{datos.estudiantes.map(a => <tr key={a.estudianteId}>
                  <td><span className="ps-codigo">{a.codigoEstudiante}</span></td>
                  <td>{a.nombres}</td><td>{a.apellidos}</td>
                  <td>{a.tieneMatriculaActiva ? 'Matriculado' : 'Sin matrícula activa'}</td>
                </tr>)}</tbody>
              </table>
            </div>}
      </div>
      <div className="ps-paginacion">
        <span aria-live="polite">{datos ? `Página ${pagina + 1} de ${Math.max(datos.totalPaginas, 1)}` : '—'}</span>
        <div>
          <button className="ps-boton-secundario" type="button" disabled={cargando || pagina === 0} onClick={() => setPagina(v => v - 1)}>← Anterior</button>
          <button className="ps-boton-secundario" type="button" disabled={cargando || !datos || pagina + 1 >= datos.totalPaginas} onClick={() => setPagina(v => v + 1)}>Siguiente →</button>
        </div>
      </div>
    </section>
  )
}
