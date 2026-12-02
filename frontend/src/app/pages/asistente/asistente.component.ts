import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { AdjuntoAgente, CodigoTelegram, Conciliacion, EstadoTelegram, PropuestaAgente, ResultadoArchivoChat, SolicitudAgente } from '../../core/models';
import { AsistenteEstadoService, MensajeChat } from './asistente-estado.service';

type Mensaje = MensajeChat;

@Component({
  selector: 'app-asistente',
  standalone: true,
  imports: [CommonModule, RouterModule, MatCardModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule],
  template: `
    <div class="page-container">
      <h1 class="page-title">Asistente</h1>
      <p class="page-subtitle">
        Consulta, crea conciliaciones, adjunta archivos y pide el PDF de pendientes. Las propuestas
        se aplican solo cuando tú las confirmas.
      </p>

      <div class="telegram" *ngIf="telegram?.disponible">
        <ng-container *ngIf="telegram?.vinculado">
          <span>Tu Telegram está vinculado.</span>
          <button mat-stroked-button type="button" (click)="desvincularTelegram()">Desvincular</button>
        </ng-container>
        <ng-container *ngIf="!telegram?.vinculado && !codigo">
          <span>Usa el asistente desde tu celular.</span>
          <button mat-stroked-button type="button" (click)="vincularTelegram()">Vincular Telegram</button>
        </ng-container>
        <ng-container *ngIf="!telegram?.vinculado && codigo">
          <span>
            <a [href]="codigo.enlace" target="_blank" rel="noopener">Abre el bot</a> y pulsa Iniciar,
            o envíale el código <strong>{{ codigo.codigo }}</strong>. Es personal y vence en
            {{ codigo.minutos }} minutos.
          </span>
          <button mat-stroked-button type="button" (click)="consultarTelegram()">Ya lo envié</button>
        </ng-container>
        <span class="aviso-error" role="alert" *ngIf="errorTelegram">{{ errorTelegram }}</span>
      </div>

      <div class="selector">
        <label for="conciliacion">Conciliación</label>
        <select id="conciliacion" [disabled]="enviando" (change)="elegir($any($event.target).value)">
          <option value="" [selected]="idConciliacion === null">Sin elegir</option>
          <option *ngFor="let c of conciliaciones" [value]="c.id" [selected]="c.id === idConciliacion">
            {{ c.periodo }} — {{ c.nombreBanco }} {{ c.numeroCuenta }} ({{ etiquetaEstado(c.estado) }})
          </option>
        </select>
        <a mat-stroked-button *ngIf="idConciliacion && puedeVerPartidas()" [routerLink]="['/partidas', idConciliacion]">Ver partidas</a>
      </div>

      <mat-card class="conversacion" aria-live="polite">
        <div class="vacio" *ngIf="mensajes.length === 0">
          <p>Puedes empezar con una de estas preguntas:</p>
          <button mat-stroked-button type="button" *ngFor="let s of sugeridas" (click)="enviar(s)"
                  [disabled]="enviando">{{ s }}</button>
        </div>
        <div *ngFor="let m of mensajes" class="mensaje" [ngClass]="m.rol" [class.con-error]="m.error">
          <span class="autor">{{ m.rol === 'usuario' ? 'Tú' : 'Asistente' }}</span>
          <p>{{ m.texto }}</p>
          <button mat-stroked-button type="button" class="adjunto" *ngFor="let a of m.adjuntos"
                  (click)="descargar(a)">
            <mat-icon>picture_as_pdf</mat-icon> {{ a.nombre }}
          </button>
        </div>
        <div class="pensando" *ngIf="enviando">
          <mat-spinner diameter="20"></mat-spinner> {{ ocupado }}
        </div>
        <button mat-stroked-button type="button" class="reintentar" *ngIf="fallido && !enviando"
                (click)="reintentar()">Reintentar</button>
        <div class="acciones" *ngIf="porConfirmar && !enviando">
          <button mat-stroked-button type="button" (click)="descartarCarga()">Descartar</button>
          <button mat-flat-button type="button" class="action-btn" (click)="confirmarCarga()">Confirmar carga</button>
        </div>
      </mat-card>

      <div class="adjuntar" *ngIf="puedeCargar()">
        <input #selector type="file" hidden
               accept=".pdf,.csv,.txt,.xls,.xlsx,.html,.htm,.png,.jpg,.jpeg"
               (change)="adjuntar(selector.files?.[0] ?? null); selector.value = ''">
        <button mat-stroked-button type="button" (click)="selector.click()" [disabled]="enviando">
          <mat-icon>attach_file</mat-icon> Adjuntar archivo
        </button>
        <ng-container *ngIf="archivo">
          <span class="nombre">{{ archivo.name }}</span>
          <span *ngIf="!idConciliacion">Elige una conciliación para cargarlo.</span>
          <ng-container *ngIf="idConciliacion">
            <span>¿Qué archivo es?</span>
            <button mat-flat-button type="button" class="action-btn" (click)="subir('EXTRACTO')"
                    [disabled]="enviando">Es el extracto</button>
            <button mat-flat-button type="button" class="action-btn" (click)="subir('AUXILIAR')"
                    [disabled]="enviando">Es el auxiliar</button>
          </ng-container>
        </ng-container>
      </div>

      <form class="entrada" (submit)="$event.preventDefault(); enviar(borrador)">
        <textarea rows="2" maxlength="2000" aria-label="Mensaje para el asistente"
                  placeholder="Escribe tu pregunta" [value]="borrador"
                  (input)="borrador = $any($event.target).value"
                  (keydown.enter)="alPulsarEnter($any($event))"></textarea>
        <button mat-flat-button type="submit" class="action-btn" [disabled]="enviando || !borrador.trim()">
          <mat-icon>send</mat-icon> Enviar
        </button>
      </form>

      <section *ngIf="propuestas.length > 0">
        <h2>Propuestas</h2>
        <p class="aviso-error" role="alert" *ngIf="errorDecision">{{ errorDecision }}</p>
        <mat-card *ngFor="let p of propuestas" class="propuesta">
          <div class="propuesta-titulo">
            <strong>{{ titulo(p) }}</strong>
            <span class="estado" [ngClass]="p.estado.toLowerCase()">{{ etiquetaPropuesta(p.estado) }}</span>
          </div>
          <pre>{{ p.resumen }}</pre>
          <p *ngIf="p.explicacion">{{ p.explicacion }}</p>
          <p class="diferencia" *ngIf="p.diferencia">
            Los valores no coinciden: quedará una diferencia de
            {{ valorAbsoluto(p.diferencia) | currency:'COP':'symbol':'1.0-2' }} como nueva partida pendiente.
          </p>
          <p *ngIf="p.tipo === 'GASTO_BANCARIO' && p.estado === 'PENDIENTE'">
            Al confirmar, la descripción se recordará como gasto bancario de esta cuenta.
          </p>
          <div class="acciones" *ngIf="p.estado === 'PENDIENTE' && puedeDecidir()">
            <button mat-stroked-button type="button" (click)="decidir(p, 'rechazar')"
                    [disabled]="decidiendo !== null">Rechazar</button>
            <button mat-flat-button type="button" class="action-btn" (click)="decidir(p, 'confirmar')"
                    [disabled]="decidiendo !== null">Confirmar</button>
          </div>
        </mat-card>
      </section>
    </div>
  `,
  styles: [`
    .page-container { padding: 32px; max-width: 900px; }
    .page-title { font-size: 26px; font-weight: 600; color: #1a2332; margin: 0 0 4px; }
    .page-subtitle { font-size: 14px; color: var(--cb-text-muted); margin: 0 0 20px; }
    .telegram { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 16px; font-size: 14px; }
    .selector { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-bottom: 16px; }
    .selector label { font-size: 14px; font-weight: 500; }
    .selector select { padding: 8px; border: 1px solid #cbd5e1; border-radius: 8px; font: inherit; max-width: 100%; }
    .conversacion { padding: 16px; max-height: 50vh; overflow-y: auto; gap: 10px; border-radius: 10px !important; }
    .vacio { display: flex; flex-direction: column; align-items: flex-start; gap: 8px; color: var(--cb-text-muted); }
    .mensaje { padding: 10px 14px; border-radius: 10px; max-width: 85%; }
    .mensaje p { margin: 2px 0 0; white-space: pre-wrap; overflow-wrap: anywhere; font-size: 14px; }
    .mensaje.usuario { background: var(--cb-accent-soft); align-self: flex-end; }
    .mensaje.asistente { background: #f1f5f9; align-self: flex-start; }
    .mensaje.con-error { background: var(--cb-danger-soft); }
    .autor { font-size: 12px; font-weight: 600; color: var(--cb-text-muted); }
    .pensando { display: flex; align-items: center; gap: 8px; color: var(--cb-text-muted); font-size: 13px; }
    .reintentar { align-self: flex-start; }
    .entrada { display: flex; gap: 10px; margin-top: 12px; align-items: stretch; }
    .entrada textarea { flex: 1; padding: 10px; border: 1px solid #cbd5e1; border-radius: 8px; font: inherit; resize: vertical; }
    .action-btn:not([disabled]) { background: #1a2332 !important; color: #fff !important; }
    h2 { font-size: 18px; color: #1a2332; margin: 24px 0 10px; }
    .propuesta { padding: 16px; margin-bottom: 12px; border-radius: 10px !important; }
    .propuesta-titulo { display: flex; justify-content: space-between; gap: 12px; }
    .propuesta pre { white-space: pre-wrap; overflow-wrap: anywhere; background: #f8fafc; padding: 10px; border-radius: 8px; font-size: 12px; }
    .propuesta p { font-size: 14px; margin: 4px 0; }
    .diferencia { color: var(--cb-warning-text); }
    .estado { font-size: 12px; padding: 2px 10px; border-radius: 20px; background: #f1f5f9; }
    .estado.pendiente { background: var(--cb-warning-soft); color: var(--cb-warning-text); }
    .estado.aplicada { background: var(--cb-success-soft); color: var(--cb-success-text); }
    .estado.rechazada, .estado.obsoleta { background: var(--cb-danger-soft); color: var(--cb-danger-text); }
    .adjuntar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 10px; font-size: 14px; }
    .nombre { font-weight: 600; overflow-wrap: anywhere; }
    .adjunto { margin-top: 8px; }
    .acciones { display: flex; justify-content: flex-end; gap: 10px; margin-top: 8px; }
    .aviso-error { color: var(--cb-danger); font-size: 14px; }
  `]
})
export class AsistenteComponent implements OnInit, OnDestroy {
  readonly sugeridas = [
    '¿Cómo va esta conciliación?',
    '¿Qué partidas están pendientes?',
    '¿Qué pendientes coinciden en valor?',
    'Dame el PDF de pendientes'
  ];

  conciliaciones: Conciliacion[] = [];
  idConciliacion: number | null = null;
  mensajes: Mensaje[] = [];
  propuestas: PropuestaAgente[] = [];
  borrador = '';
  enviando = false;
  ocupado = 'Consultando...';
  archivo: File | null = null;
  /** Lectura de un archivo que la persona debe revisar antes de cargarla. */
  porConfirmar: string | null = null;
  decidiendo: number | null = null;
  errorDecision = '';
  telegram: EstadoTelegram | null = null;
  codigo: CodigoTelegram | null = null;
  errorTelegram = '';
  /** Último envío que falló: reintentarlo usa el mismo identificador. */
  fallido: SolicitudAgente | null = null;

  constructor(private api: ApiService, private auth: AuthService, private estado: AsistenteEstadoService) {}

  ngOnInit(): void {
    // Al volver a esta página se recupera la conversación de esta sesión.
    this.estado.validar(this.auth.getToken());
    this.idConciliacion = this.estado.ultimaConciliacion();
    this.restaurar();
    if (this.idConciliacion !== null) this.cargarPropuestas();
    this.cargarConciliaciones();
    this.consultarTelegram();
  }

  private restaurar(): void {
    const c = this.estado.conversacion(this.idConciliacion);
    this.mensajes = c.mensajes;
    this.propuestas = c.propuestas;
    this.porConfirmar = c.porConfirmar;
    this.fallido = c.fallido;
  }

  /** Guarda en el servicio lo que no es una lista compartida por referencia. */
  private guardar(): void {
    const c = this.estado.conversacion(this.idConciliacion);
    c.propuestas = this.propuestas;
    c.porConfirmar = this.porConfirmar;
    c.fallido = this.fallido;
  }

  ngOnDestroy(): void {
    this.guardar();
  }

  consultarTelegram(): void {
    this.errorTelegram = '';
    this.api.estadoTelegram().subscribe({
      next: res => {
        this.telegram = res.data;
        if (res.data.vinculado) this.codigo = null;
        else if (this.codigo) this.errorTelegram = 'Todavía no aparece vinculado.';
      }
    });
  }

  vincularTelegram(): void {
    this.errorTelegram = '';
    this.api.codigoTelegram().subscribe({
      next: res => this.codigo = res.data,
      error: err => this.errorTelegram = err.error?.message ?? 'No se pudo generar el código'
    });
  }

  desvincularTelegram(): void {
    this.errorTelegram = '';
    this.api.desvincularTelegram().subscribe({
      next: res => this.telegram = res.data,
      error: err => this.errorTelegram = err.error?.message ?? 'No se pudo desvincular'
    });
  }

  private cargarConciliaciones(): void {
    this.api.listarConciliaciones().subscribe({
      next: res => this.conciliaciones = res.data.filter(c => c.estado !== 'ANULADA')
    });
  }

  elegir(valor: string): void {
    this.guardar();
    this.idConciliacion = valor ? Number(valor) : null;
    this.estado.recordarConciliacion(this.idConciliacion);
    // Cada conciliación tiene su propia conversación, para no mezclar datos.
    this.restaurar();
    this.errorDecision = '';
    this.cargarPropuestas();
  }

  alPulsarEnter(evento: KeyboardEvent): void {
    if (evento.shiftKey) return;
    evento.preventDefault();
    this.enviar(this.borrador);
  }

  enviar(texto: string): void {
    const mensaje = texto.trim();
    if (!mensaje || this.enviando) return;
    const historial = this.mensajes
      .filter(m => !m.error)
      .slice(-6)
      .map(m => ({ rol: m.rol, texto: m.texto.slice(0, 2000) }));
    this.mensajes.push({ rol: 'usuario', texto: mensaje });
    this.borrador = '';
    this.despachar({
      idMensaje: crypto.randomUUID(), mensaje, idConciliacion: this.idConciliacion, historial
    });
  }

  reintentar(): void {
    if (this.fallido && !this.enviando) this.despachar(this.fallido);
  }

  private despachar(solicitud: SolicitudAgente): void {
    this.enviando = true;
    this.ocupado = 'Consultando...';
    this.fallido = null;
    this.api.enviarMensajeAgente(solicitud).subscribe({
      next: res => {
        this.enviando = false;
        this.mensajes.push({
          rol: 'asistente', texto: res.data.texto, error: res.data.error, adjuntos: res.data.adjuntos
        });
        if (res.data.error) this.fallido = solicitud;
        this.mezclar(res.data.propuestas);
      },
      error: err => {
        this.enviando = false;
        this.fallido = solicitud;
        this.mensajes.push({
          rol: 'asistente', error: true,
          texto: err.error?.message ?? 'No se pudo comunicar con el asistente'
        });
      }
    });
  }

  decidir(propuesta: PropuestaAgente, decision: 'confirmar' | 'rechazar'): void {
    if (this.decidiendo !== null) return;
    this.decidiendo = propuesta.id;
    this.errorDecision = '';
    this.api.decidirPropuestaAgente(propuesta.id, decision, propuesta.version).subscribe({
      next: res => {
        this.decidiendo = null;
        if (res.data.estado === 'OBSOLETA') this.errorDecision = res.message;
        this.mezclar([res.data]);
        if (res.data.tipo === 'CREAR_CONCILIACION' && res.data.estado === 'APLICADA') {
          // La nueva queda elegida sin perder la conversación.
          this.idConciliacion = res.data.idConciliacion;
          this.cargarConciliaciones();
          this.mensajes.push({
            rol: 'asistente', texto: 'Conciliación creada y elegida. Adjunta el extracto y el auxiliar.'
          });
        }
      },
      error: err => {
        this.decidiendo = null;
        this.errorDecision = err.error?.message ?? 'No se pudo guardar la decisión';
        this.cargarPropuestas();
      }
    });
  }

  adjuntar(archivo: File | null): void {
    this.archivo = archivo;
  }

  subir(tipo: 'EXTRACTO' | 'AUXILIAR'): void {
    if (!this.archivo || this.idConciliacion === null || this.enviando) return;
    const archivo = this.archivo;
    this.archivo = null;
    this.porConfirmar = null;
    this.mensajes.push({ rol: 'usuario', texto: `Adjunté el ${tipo.toLowerCase()}: ${archivo.name}` });
    this.procesarArchivo(this.api.cargarArchivoChat(this.idConciliacion, tipo, archivo),
      'Leyendo el archivo. Puede tardar un par de minutos...');
  }

  confirmarCarga(): void {
    const token = this.porConfirmar;
    if (!token || this.enviando) return;
    this.porConfirmar = null;
    this.mensajes.push({ rol: 'usuario', texto: 'Confirmé la carga.' });
    this.procesarArchivo(this.api.confirmarArchivoChat(token), 'Cargando...');
  }

  descartarCarga(): void {
    const token = this.porConfirmar;
    if (!token || this.enviando) return;
    this.porConfirmar = null;
    this.api.descartarArchivoChat(token).subscribe({
      next: () => this.mensajes.push({ rol: 'asistente', texto: 'Lectura descartada. No se cargó nada.' }),
      error: err => this.mensajes.push({
        rol: 'asistente', error: true, texto: err.error?.message ?? 'No se pudo descartar la lectura'
      })
    });
  }

  private procesarArchivo(peticion: ReturnType<ApiService['cargarArchivoChat']>, aviso: string): void {
    const conciliacion = this.idConciliacion;
    this.enviando = true;
    this.ocupado = aviso;
    this.fallido = null;
    peticion.subscribe({
      next: res => {
        this.enviando = false;
        if (conciliacion !== this.idConciliacion) return;
        const resultado: ResultadoArchivoChat = res.data;
        this.mensajes.push({ rol: 'asistente', texto: resultado.texto });
        this.porConfirmar = resultado.token;
        this.cargarConciliaciones();
      },
      error: err => {
        this.enviando = false;
        this.mensajes.push({
          rol: 'asistente', error: true, texto: err.error?.message ?? 'No se pudo cargar el archivo'
        });
      }
    });
  }

  descargar(adjunto: AdjuntoAgente): void {
    this.api.descargarPdfPendientes(adjunto).subscribe({
      next: contenido => {
        const enlace = document.createElement('a');
        enlace.href = URL.createObjectURL(contenido);
        enlace.download = adjunto.nombre;
        enlace.click();
        URL.revokeObjectURL(enlace.href);
      },
      error: () => this.mensajes.push({ rol: 'asistente', error: true, texto: 'No se pudo descargar el PDF' })
    });
  }

  private cargarPropuestas(): void {
    const id = this.idConciliacion;
    if (id === null) return;
    this.api.listarPropuestasAgente(id).subscribe({
      next: res => {
        if (id === this.idConciliacion) this.mezclar(res.data);
      }
    });
  }

  /** Agrega o actualiza por id; las más recientes quedan arriba. */
  private mezclar(nuevas: PropuestaAgente[]): void {
    const porId = new Map(this.propuestas.map(p => [p.id, p]));
    nuevas.forEach(p => porId.set(p.id, p));
    this.propuestas = Array.from(porId.values()).sort((a, b) => b.id - a.id);
  }

  puedeVerPartidas(): boolean {
    return this.auth.hasPermiso('VER_MOVIMIENTOS');
  }

  puedeCargar(): boolean {
    return this.auth.hasPermiso('CARGAR_ARCHIVOS');
  }

  puedeDecidir(): boolean {
    return this.auth.hasAnyPermiso('APROBAR_CONCILIACION', 'CREAR_CONCILIACION');
  }

  titulo(p: PropuestaAgente): string {
    if (p.tipo === 'CRUZAR') return 'Cruzar partidas';
    if (p.tipo === 'GASTO_BANCARIO') return 'Marcar como gasto bancario';
    if (p.tipo === 'CREAR_CONCILIACION') return 'Crear conciliación';
    return `Dejar para ${p.periodoDestino}`;
  }

  etiquetaPropuesta(estado: PropuestaAgente['estado']): string {
    return { PENDIENTE: 'Por confirmar', APLICADA: 'Aplicada', RECHAZADA: 'Rechazada', OBSOLETA: 'Desactualizada' }[estado];
  }

  etiquetaEstado(estado: string): string {
    const mapa: Record<string, string> = { BORRADOR: 'Borrador', EN_REVISION: 'En revisión', CERRADA: 'Cerrada' };
    return mapa[estado] ?? estado;
  }

  valorAbsoluto(valor: number): number {
    return Math.abs(valor);
  }
}
