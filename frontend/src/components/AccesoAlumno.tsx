import { useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { consultar } from '../lib/api'
import './Pagos.css'
type Estado = { habilitado: boolean; motivo: string; mostrarSaldo: boolean; pendiente: number | null; deudaVencida: boolean }
const soles = (n: number) => new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(n)
export default function AccesoAlumno({ children, onSalir }: { children: ReactNode; onSalir: () => Promise<void> }) {
  const [estado, setEstado] = useState<Estado | null>(null)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)
  useEffect(() => {
    const abort = new AbortController()
    const cargar = () => consultar<Estado>('/api/estudiante/estado-acceso', abort.signal).then(d => {if(!abort.signal.aborted){setEstado(d);setError('')}}).catch(e => {if(!abort.signal.aborted){setEstado(null);setError(e instanceof Error?e.message:'No se pudo verificar el acceso.')}})
    void cargar();const timer = window.setInterval(() => void cargar(), 30000)
    return () => {abort.abort();window.clearInterval(timer)}
  }, [intento])
  if (!estado?.habilitado) return <main className="pagos" style={{maxWidth:650,padding:'3rem 1rem'}}><section className="pagos-form"><h1>Academia Círculo</h1><h2>{estado?.deudaVencida ? 'Pago pendiente de regularización' : 'Estado de acceso'}</h2><p role="status">{error || estado?.motivo || 'Verificando matrícula y pagos…'}</p>{estado?.mostrarSaldo && estado.pendiente !== null && <p>Monto pendiente: <strong>{soles(estado.pendiente)}</strong></p>}<p>Secretaría puede ayudarte a regularizar tu situación. El acceso se habilita cuando el registro queda actualizado.</p><button onClick={() => setIntento(v => v + 1)}>Comprobar nuevamente</button> <button onClick={() => void onSalir()}>Cerrar sesión</button></section></main>
  return <>{estado.mostrarSaldo && estado.pendiente !== null && <div className="saldo-alumno">Monto pendiente: <strong>{soles(estado.pendiente)}</strong> · Los pagos se registran en secretaría.</div>}{children}</>
}
export function SaldoApoderado({ estudianteId }: { estudianteId: string }) {
  const [saldo, setSaldo] = useState<number | null>(null)
  const [error, setError] = useState('')
  useEffect(() => {
    const abort = new AbortController()
    consultar<{pendiente:number}>(`/api/apoderado/hijos/${estudianteId}/saldo`,abort.signal).then(d => {if(!abort.signal.aborted)setSaldo(d.pendiente)}).catch(e => {if(!abort.signal.aborted)setError(e instanceof Error?e.message:'No se pudo consultar el saldo.')})
    return () => abort.abort()
  }, [estudianteId])
  return <section className="pagos-form"><h3>Pagos pendientes</h3>{error ? <p role="alert">{error}</p> : <p>Monto pendiente: <strong>{saldo===null?'Consultando…':soles(saldo)}</strong></p>}<p>Para registrar o regularizar un pago, comunícate con secretaría.</p></section>
}
