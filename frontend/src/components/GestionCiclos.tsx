import { useState } from 'react'
import ListadoCiclos from './ListadoCiclos'
import CrearCiclo from './CrearCiclo'
import CrearTurno from './CrearTurno'
import TurnosDelCiclo from './TurnosDelCiclo'

export default function GestionCiclos() {
  const [version, setVersion] = useState(0)
  const [crear, setCrear] = useState(false)
  const [turno, setTurno] = useState(false)
  const [ciclo, setCiclo] = useState<{ cicloId: string; nombre: string; estado: string } | null>(null)
  return <>
    <button className="ps-boton-primario" onClick={() => setCrear(true)}>Crear ciclo</button>
    {crear && <CrearCiclo onCerrar={() => setCrear(false)} onCreado={() => { setCrear(false); setVersion(v => v + 1) }} />}
    <ListadoCiclos key={version} onVerTurnos={setCiclo} />
    {ciclo && !turno && <TurnosDelCiclo cicloId={ciclo.cicloId} nombreCiclo={ciclo.nombre}
      onCerrar={() => setCiclo(null)} onCrear={['ACTIVO', 'PLANIFICADO'].includes(ciclo.estado) ? () => setTurno(true) : undefined} />}
    {ciclo && turno && <CrearTurno cicloId={ciclo.cicloId} nombreCiclo={ciclo.nombre}
      onCerrar={() => setTurno(false)} onCreado={() => setTurno(false)} />}
  </>
}
