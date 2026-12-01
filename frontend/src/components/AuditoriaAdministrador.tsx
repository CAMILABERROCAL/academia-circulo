import { useEffect, useState } from 'react'
import { consultar, ErrorApi } from '../lib/api'

type Evento = {
  eventoId: string
  usuario: string | null
  modulo: string
  accion: string
  entidadTipo: string | null
  entidadId: string | null
  resultado: string
  descripcion: string | null
  ocurridoEn: string
}

const TAMANIO = 20
const fecha = new Intl.DateTimeFormat('es-PE', {
  timeZone: 'America/Lima', dateStyle: 'medium', timeStyle: 'short',
})

function mostrarFecha(valor: string) {
  const parsed = new Date(valor)
  return Number.isNaN(parsed.getTime()) ? 'Fecha no disponible' : fecha.format(parsed)
}

export default function AuditoriaAdministrador() {
  const [pagina, setPagina] = useState(0)
  const [modulo, setModulo] = useState('')
  const [resultado, setResultado] = useState('')
  const [eventos, setEventos] = useState<Evento[]>([])
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)

  useEffect(() => {
    const controlador = new AbortController()
    async function cargar() {
      setCargando(true)
      setError('')
      const params = new URLSearchParams({
        pagina: String(pagina), tamanio: String(TAMANIO), modulo, resultado,
      })
      try {
        const datos = await consultar<Evento[]>(`/api/admin/auditoria?${params}`, controlador.signal)
        if (!controlador.signal.aborted) setEventos(datos)
      } catch (fallo) {
        if (controlador.signal.aborted) return
        setEventos([])
        setError(fallo instanceof ErrorApi && fallo.estado === 401
          ? 'Tu sesión ha finalizado. Vuelve a ingresar.'
          : fallo instanceof Error ? fallo.message : 'No se pudo consultar la auditoría.')
      } finally {
        if (!controlador.signal.aborted) setCargando(false)
      }
    }
    void cargar()
    return () => controlador.abort()
  }, [pagina, modulo, resultado, intento])

  function cambiarModulo(valor: string) { setModulo(valor); setPagina(0) }
  function cambiarResultado(valor: string) { setResultado(valor); setPagina(0) }

  return (
    <section className="ps-tarjeta" aria-labelledby="admin-auditoria-titulo">
      <div className="ps-tarjeta-cabecera">
        <div><h2 id="admin-auditoria-titulo">Registro de auditoría</h2>
          <p>Operaciones registradas en el sistema · Hora de Lima</p></div>
        <button className="ps-boton-secundario" type="button" disabled={cargando}
          onClick={() => setIntento(v => v + 1)}>Actualizar</button>
      </div>
      <div className="ps-busqueda">
        <div className="ps-busqueda-campo"><label htmlFor="auditoria-modulo">Módulo</label>
          <select id="auditoria-modulo" value={modulo} onChange={e => cambiarModulo(e.target.value)}>
            <option value="">Todos los módulos</option>
            <option value="AUTH">Autenticación</option><option value="ESTUDIANTES">Estudiantes</option>
            <option value="ASISTENCIA">Asistencia</option><option value="MATRICULAS">Matrículas</option>
            <option value="PAGOS">Pagos</option><option value="CICLOS">Ciclos</option>
          </select></div>
        <div className="ps-busqueda-campo"><label htmlFor="auditoria-resultado">Resultado</label>
          <select id="auditoria-resultado" value={resultado} onChange={e => cambiarResultado(e.target.value)}>
            <option value="">Todos</option><option value="EXITOSO">Exitoso</option>
            <option value="FALLIDO">Fallido</option><option value="DENEGADO">Denegado</option>
          </select></div>
      </div>
      <div aria-busy={cargando}>
        {cargando ? <p className="ps-estado" role="status">Cargando eventos…</p>
          : error ? <div className="ps-estado"><p className="ps-error" role="alert">{error}</p>
            <button className="ps-boton-secundario" type="button" onClick={() => setIntento(v => v + 1)}>Reintentar</button></div>
          : eventos.length === 0 ? <p className="ps-estado">No hay eventos para los filtros seleccionados.</p>
            : <div className="ps-tabla-contenedor" role="region" aria-label="Eventos de auditoría" tabIndex={0}>
              <table className="ps-tabla">
                <thead><tr><th>Fecha y hora</th><th>Usuario</th><th>Módulo</th><th>Acción</th><th>Entidad</th><th>Resultado</th><th>Descripción</th></tr></thead>
                <tbody>{eventos.map(e => <tr key={e.eventoId}>
                  <td>{mostrarFecha(e.ocurridoEn)}</td><td>{e.usuario || 'Usuario no disponible'}</td>
                  <td>{e.modulo}</td><td>{e.accion}</td>
                  <td>{e.entidadTipo ? `${e.entidadTipo}${e.entidadId ? ` · ${e.entidadId}` : ''}` : '—'}</td>
                  <td>{e.resultado}</td><td>{e.descripcion || '—'}</td>
                </tr>)}</tbody>
              </table>
            </div>}
      </div>
      <div className="ps-paginacion"><span>Página {pagina + 1}</span><div>
        <button className="ps-boton-secundario" type="button" disabled={cargando || pagina === 0} onClick={() => setPagina(v => v - 1)}>← Anterior</button>
        <button className="ps-boton-secundario" type="button" disabled={cargando || eventos.length < TAMANIO} onClick={() => setPagina(v => v + 1)}>Siguiente →</button>
      </div></div>
    </section>
  )
}
