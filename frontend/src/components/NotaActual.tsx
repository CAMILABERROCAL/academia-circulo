import { useEffect, useState } from 'react'
import { consultar } from '../lib/api'

type NotaPersonal = {
  disponible: boolean
  cicloId: string | null
  cicloNombre: string | null
  semana: number | null
  nota: number | null
  puesto: number | null
  publicadoEn: string | null
}

type Props = { ruta: string }

export default function NotaActual({ ruta }: Props) {
  const [dato, setDato] = useState<NotaPersonal | null>(null)
  const [cargando, setCargando] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    const abort = new AbortController()
    setCargando(true)
    consultar<NotaPersonal>(ruta, abort.signal)
      .then(setDato)
      .catch(fallo => {
        if (!abort.signal.aborted) {
          setError(fallo instanceof Error ? fallo.message : 'No se pudo consultar la nota.')
        }
      })
      .finally(() => {
        if (!abort.signal.aborted) setCargando(false)
      })
    return () => abort.abort()
  }, [ruta])

  return (
    <section className="ps-tarjeta" style={{ marginTop: 18, padding: 20 }} aria-labelledby="nota-personal-titulo">
      <h3 id="nota-personal-titulo">Resultado académico</h3>
      {cargando ? <p role="status">Consultando tu última nota publicada…</p>
        : error ? <p className="ps-error" role="alert">{error}</p>
        : !dato?.disponible ? <p>Aún no hay una nota publicada para tu matrícula activa.</p>
        : <>
          <p>{dato.cicloNombre} · Semana {dato.semana}</p>
          <dl className="fe-datos">
            <div><dt>Nota general</dt><dd>{dato.nota} / 2000</dd></div>
            <div><dt>Puesto del alumno</dt><dd>{dato.puesto}</dd></div>
          </dl>
          <p>Se muestra únicamente el resultado de este alumno.</p>
        </>}
    </section>
  )
}
