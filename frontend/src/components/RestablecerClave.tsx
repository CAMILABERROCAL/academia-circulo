import { useState } from 'react'
import { enviar } from '../lib/api'
export default function RestablecerClave({ perfilId, tipo }: { perfilId: string; tipo: 'estudiantes' | 'apoderados' }) {
  const [clave, setClave] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  async function restablecer() {
    if (!window.confirm('¿Generar una nueva contraseña temporal? La anterior dejará de funcionar y se cerrarán las sesiones de esta cuenta.')) return
    setOcupado(true); setError(''); setClave('')
    try { const r = await enviar<{ passwordTemporal: string }>(`/api/secretaria/${tipo}/${perfilId}/restablecer-password`, {}); setClave(r.passwordTemporal) }
    catch(e) { setError(e instanceof Error ? e.message : 'No se pudo restablecer la contraseña.') }
    finally { setOcupado(false) }
  }
  return <section style={{ margin: '16px 0' }}><button type="button" className="ps-boton-secundario" disabled={ocupado} onClick={() => void restablecer()}>{ocupado ? 'Generando…' : 'Restablecer contraseña'}</button>
    {error && <p role="alert" className="ps-error">{error}</p>}
    {clave && <div role="status"><p>Entrega esta clave únicamente al titular. Deberá cambiarla al ingresar.</p><code>{clave}</code> <button type="button" onClick={() => setClave('')}>Ocultar clave</button></div>}
  </section>
}
