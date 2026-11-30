import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { consultar, enviar } from '../lib/api'

export default function CrearPersonal() {
  const [personal, setPersonal] = useState<{ id: string; nombres: string; apellidos: string; correo: string; estado: string; roles: string }[]>([])
  const [busqueda, setBusqueda] = useState('')
  const [version, setVersion] = useState(0)
  async function cambiarEstado(id: string, activo: boolean) {
    if (!window.confirm(activo ? '¿Activar esta cuenta?' : '¿Desactivar esta cuenta y cerrar sus sesiones?')) return
    setOcupado(true); setError('')
    try { await enviar(`/api/admin/personal/${id}/estado`, { activo }); setVersion(v => v + 1) }
    catch(e) { setError(e instanceof Error ? e.message : 'No se pudo actualizar la cuenta.') }
    finally { setOcupado(false) }
  }
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [aviso, setAviso] = useState('')
  useEffect(() => {
    const c = new AbortController()
    consultar<typeof personal>(`/api/admin/personal?busqueda=${encodeURIComponent(busqueda)}`, c.signal)
      .then(p => { if (!c.signal.aborted) setPersonal(p) })
      .catch(e => { if (!c.signal.aborted) setError(e instanceof Error ? e.message : 'No se pudo cargar el personal.') })
    return () => c.abort()
  }, [busqueda, version])
  async function crear(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = e.currentTarget
    const datos = new FormData(form)
    setOcupado(true); setError(''); setAviso('')
    try {
      const nombreUsuario = String(datos.get('nombreUsuario')).trim()
      await enviar('/api/usuarios', {
        nombreUsuario, correo: String(datos.get('correo')).trim(), nombres: String(datos.get('nombres')).trim(), apellidos: String(datos.get('apellidos')).trim(),
        password: datos.get('password'), telefono: String(datos.get('telefono')).trim(), rol: datos.get('rol'),
      })
      setVersion(v => v + 1); form.reset(); setAviso(`Cuenta ${nombreUsuario} creada. Al ingresar deberá cambiar su contraseña temporal.`)
    } catch(e) { setError(e instanceof Error ? e.message : 'No se pudo crear la cuenta.') }
    finally { setOcupado(false) }
  }
  return <section className="ps-tarjeta as-seccion" id="personal"><h2>Crear cuenta de personal</h2><p>Registra al portero o a secretaría. Los alumnos se registran desde el panel de secretaría.</p>
    {error && <p className="ps-error" role="alert">{error}</p>}{aviso && <p className="as-exito" role="status">{aviso}</p>}
    <form onSubmit={e => void crear(e)}><fieldset disabled={ocupado} className="as-personal">
      <label>Usuario<input name="nombreUsuario" required minLength={4} maxLength={80} pattern="[A-Za-z0-9._\-]+" autoComplete="off" /></label>
      <label>Correo de acceso<input name="correo" type="email" required maxLength={254} /></label>
      <label>Nombres<input name="nombres" required maxLength={120} /></label><label>Apellidos<input name="apellidos" required maxLength={120} /></label>
      <label>Celular<input name="telefono" type="tel" required pattern="(?:\+51)?9[0-9]{8}" placeholder="9 dígitos" /></label>
      <label>Rol<select name="rol"><option value="ROLE_PORTERO">Portero</option><option value="ROLE_SECRETARIA">Secretaría</option></select></label>
      <label>Contraseña temporal<input name="password" type="password" required minLength={12} maxLength={64} autoComplete="new-password" /></label>
      <p>Usa entre 12 y 64 caracteres. Entrega la contraseña únicamente al titular de la cuenta.</p>
      <button className="ps-boton-primario" type="submit">{ocupado ? 'Creando…' : 'Crear cuenta'}</button>
    </fieldset></form>
    <h3>Personal registrado</h3>
    <label>Buscar por nombre o correo<input maxLength={120} value={busqueda} onChange={e => setBusqueda(e.target.value)} /></label>
    <p>Hasta 100 coincidencias. Afina la búsqueda para encontrar una cuenta.</p>
    <div className="ps-tabla-contenedor"><table className="ps-tabla"><thead><tr><th>Nombre</th><th>Correo</th><th>Rol</th><th>Estado</th><th>Acción</th></tr></thead>
    <tbody>{personal.map(p => <tr key={p.id}><td>{p.nombres} {p.apellidos}</td><td>{p.correo || 'Sin correo: requiere regularización'}</td><td>{p.roles.replaceAll('ROLE_', '')}</td><td>{p.estado}</td><td><button disabled={ocupado} className="ps-boton-secundario" onClick={() => void cambiarEstado(p.id, p.estado !== 'ACTIVO')}>{p.estado === 'ACTIVO' ? 'Desactivar' : 'Activar'}</button></td></tr>)}</tbody></table></div>
  </section>
}
