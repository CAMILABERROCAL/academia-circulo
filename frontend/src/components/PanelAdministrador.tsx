import HorarioSemanal from './HorarioSemanal'
import AsistenciaSecretaria from './AsistenciaSecretaria'
import { useState } from 'react'
import DashboardAdministrador from './DashboardAdministrador'
import Pagos from './Pagos'
import type { Sesion } from '../lib/api'
import ListadoCiclos from './ListadoCiclos'
import './PanelSecretaria.css'
import CrearPersonal from './CrearPersonal'
import './Asistencia.css'
import RankingAdministrador from './RankingAdministrador'
import AlumnosAdministrador from './AlumnosAdministrador'
import AuditoriaAdministrador from './AuditoriaAdministrador'

type Props = {
  sesion: Sesion
  ocupado: boolean
  errorSesion: string
  onSalir: () => Promise<void>
}

export default function PanelAdministrador({
  sesion,
  ocupado,
  errorSesion,
  onSalir,
}: Props) {
  const [seccion, setSeccion] = useState<'inicio' | 'personal' | 'ciclos' | 'pagos' | 'ranking' | 'asistencia' | 'alumnos' | 'auditoria'>('inicio')
  const [cicloHorario,setCicloHorario] = useState<string|null>(null)
  const iniciales = [
    sesion.nombres.trim().charAt(0),
    sesion.apellidos.trim().charAt(0),
  ].join('')

  return (
    <div className="panel-secretaria">
      <aside className="ps-lateral" aria-label="Menú de administración">
        <div className="ps-marca">
          <span className="ps-marca-icono" aria-hidden="true">C</span>
          <div>
            <small>ACADEMIA</small>
            <strong>CÍRCULO</strong>
          </div>
        </div>

        <p className="ps-menu-titulo">ADMINISTRACIÓN</p>

        <nav className="ps-navegacion" aria-label="Secciones disponibles">
          {([['inicio','Inicio'],['alumnos','Alumnos'],['auditoria','Auditoría'],['personal','Personal'],['ciclos','Ciclos'],['pagos','Mensualidades y pagos'],['ranking','Ranking académico'],['asistencia','Asistencia y reportes']] as const).map(([id,titulo]) => <button key={id} type="button" className={`ps-menu-opcion ${seccion === id ? 'ps-menu-activo' : ''}`} aria-current={seccion === id ? 'page' : undefined} onClick={() => setSeccion(id)}>{titulo}</button>)}
        </nav>

        <div className="ps-lateral-pie">
          <span>Gestión académica</span>
          <small>Academia Círculo</small>
        </div>
      </aside>

      <div className="ps-cuerpo">
        <header className="ps-cabecera">
          <span className="ps-ubicacion">Área de administración</span>

          <div className="ps-cuenta">
            <span className="ps-avatar" aria-hidden="true">
              {iniciales}
            </span>
            <div className="ps-nombre-cuenta">
              <strong>{sesion.nombres}</strong>
              <small>Administrador</small>
            </div>
            <button
              type="button"
              className="ps-boton-secundario"
              disabled={ocupado}
              onClick={() => void onSalir()}
            >
              {ocupado ? 'Cerrando…' : 'Cerrar sesión'}
            </button>
          </div>
        </header>

        <main className="ps-contenido" id="ciclos-admin">
          {seccion === 'inicio' && <DashboardAdministrador />}
          {seccion === 'alumnos' && <AlumnosAdministrador />}
          {seccion === 'auditoria' && <AuditoriaAdministrador />}
          {seccion === 'personal' && <CrearPersonal />}
          {seccion === 'pagos' && <Pagos administrador />}
          {seccion === 'asistencia' && <AsistenciaSecretaria administrador />}
          {seccion === 'ranking' && <RankingAdministrador />}
          {errorSesion && (
            <div className="ps-error" role="alert">
              {errorSesion}
            </div>
          )}

          {seccion === 'ciclos' && <><ListadoCiclos ruta="/api/admin/ciclos" onVerTurnos={c=>setCicloHorario(c.cicloId)} />{cicloHorario&&<HorarioSemanal cicloId={cicloHorario}/>}</>}

          <footer className="ps-pie">
            Academia Círculo · Sistema académico
          </footer>
        </main>
      </div>
    </div>
  )
}