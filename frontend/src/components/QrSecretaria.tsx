import { useState } from 'react'
import QRCode from 'qrcode'
import { enviar } from '../lib/api'
export default function QrSecretaria({ estudianteId }: { estudianteId: string }) {
 const [imagen,setImagen]=useState('');const [error,setError]=useState('');const [ocupado,setOcupado]=useState(false)
 async function cargar(){setOcupado(true);setError('');try{const q=await enviar<{contenido:string}>(`/api/secretaria/estudiantes/${estudianteId}/qr`);setImagen(await QRCode.toDataURL(q.contenido,{width:600,margin:3}))}catch(e){setError(e instanceof Error?e.message:'No se pudo consultar el QR.')}finally{setOcupado(false)}}
 return <section><h3>QR personal del alumno</h3><button className="ps-boton-secundario" disabled={ocupado} onClick={()=>void cargar()}>{ocupado?'Consultando…':'Mostrar QR para imprimir'}</button>{error&&<p className="ps-error" role="alert">{error}</p>}{imagen&&<div><img src={imagen} width={240} height={240} alt="QR personal del alumno"/><a href={imagen} download="academia-circulo-qr.png">Descargar QR</a></div>}</section>
}
