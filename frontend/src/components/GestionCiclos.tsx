import { useState } from 'react'
import ListadoCiclos from './ListadoCiclos'
import TurnosDelCiclo from './TurnosDelCiclo'

export default function GestionCiclos() {
  const [ciclo, setCiclo] = useState<{ cicloId: string; nombre: string; estado: string } | null>(null)
  return <>
    <ListadoCiclos onVerTurnos={setCiclo} />
    {ciclo && <TurnosDelCiclo cicloId={ciclo.cicloId} nombreCiclo={ciclo.nombre}
      onCerrar={() => setCiclo(null)} />}
  </>
}
