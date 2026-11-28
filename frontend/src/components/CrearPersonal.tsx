import { useState } from 'react'
import type { FormEvent } from 'react'
import { enviar } from '../lib/api'

export default function CrearPersonal() {
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [aviso, setAviso] = useState('')
  async function crear(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = e.currentTarget
    const datos = new FormData(form)
    setOcupado(true); setError(''); setAviso('')
    try {
      const nombreUsuario = String(datos.get('nombreUsuario')).trim()
      await enviar('/api/usuarios', {
        nombreUsuario, nombres: String(datos.get('nombres')).trim(), apellidos: String(datos.get('apellidos')).trim(),
        password: datos.get('password'), telefono: String(datos.get('telefono')).trim(), rol: datos.get('rol'),
      })
      form.reset(); setAviso(`Cuenta ${nombreUsuario} creada. Al ingresar deberá cambiar su contraseña temporal.`)
    } catch(e) { setError(e instanceof Error ? e.message : 'No se pudo crear la cuenta.') }
    finally { setOcupado(false) }
  }
  return <section className="ps-tarjeta as-seccion" id="personal"><h2>Crear cuenta de personal</h2><p>Registra al portero o a secretaría. Los alumnos se registran desde el panel de secretaría.</p>
    {error && <p className="ps-error" role="alert">{error}</p>}{aviso && <p className="as-exito" role="status">{aviso}</p>}
    <form onSubmit={e => void crear(e)}><fieldset disabled={ocupado} className="as-personal">
      <label>Usuario<input name="nombreUsuario" required minLength={4} maxLength={80} pattern="[A-Za-z0-9._\-]+" autoComplete="off" /></label>
      <label>Nombres<input name="nombres" required maxLength={120} /></label><label>Apellidos<input name="apellidos" required maxLength={120} /></label>
      <label>Celular<input name="telefono" type="tel" required pattern="(?:\+51)?9[0-9]{8}" placeholder="9 dígitos" /></label>
      <label>Rol<select name="rol"><option value="ROLE_PORTERO">Portero</option><option value="ROLE_SECRETARIA">Secretaría</option></select></label>
      <label>Contraseña temporal<input name="password" type="password" required minLength={12} maxLength={64} autoComplete="new-password" /></label>
      <p>Usa entre 12 y 64 caracteres. Entrega la contraseña únicamente al titular de la cuenta.</p>
      <button className="ps-boton-primario" type="submit">{ocupado ? 'Creando…' : 'Crear cuenta'}</button>
    </fieldset></form>
  </section>
}
