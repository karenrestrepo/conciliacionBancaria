import { Injectable } from '@angular/core';
import { AdjuntoAgente, PropuestaAgente, SolicitudAgente } from '../../core/models';

export interface MensajeChat {
  rol: 'usuario' | 'asistente';
  texto: string;
  error?: boolean;
  adjuntos?: AdjuntoAgente[];
}

export interface ConversacionChat {
  mensajes: MensajeChat[];
  propuestas: PropuestaAgente[];
  porConfirmar: string | null;
  fallido: SolicitudAgente | null;
}

/**
 * Guarda la conversación del asistente mientras la sesión siga abierta, para que
 * cambiar de página y volver no la borre. Se descarta al iniciar otra sesión.
 */
@Injectable({ providedIn: 'root' })
export class AsistenteEstadoService {
  private sesion: string | null = null;
  private idConciliacion: number | null = null;
  private conversaciones = new Map<string, ConversacionChat>();

  /** Reinicia todo si la sesión (token) cambió desde la última vez. */
  validar(sesion: string | null): void {
    if (this.sesion !== sesion) {
      this.sesion = sesion;
      this.idConciliacion = null;
      this.conversaciones.clear();
    }
  }

  ultimaConciliacion(): number | null { return this.idConciliacion; }

  recordarConciliacion(id: number | null): void { this.idConciliacion = id; }

  conversacion(id: number | null): ConversacionChat {
    const clave = String(id);
    let c = this.conversaciones.get(clave);
    if (!c) {
      c = { mensajes: [], propuestas: [], porConfirmar: null, fallido: null };
      this.conversaciones.set(clave, c);
    }
    return c;
  }
}
