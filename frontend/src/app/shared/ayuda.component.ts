import { Component, ContentChild, Directive, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatIconModule } from '@angular/material/icon';

/** Marca el texto largo de una ayuda: queda oculto hasta que se pide "Ver detalle". */
@Directive({ selector: '[ayudaDetalle]', standalone: true })
export class AyudaDetalleDirective {}

/**
 * Nota breve de una sola idea. El texto principal va en el contenido y,
 * opcionalmente, `<span ayudaDetalle>…</span>` guarda el detalle plegado.
 */
@Component({
  selector: 'app-ayuda',
  standalone: true,
  imports: [CommonModule, MatIconModule],
  template: `
    <div class="ayuda" [class.ayuda-aviso]="tipo === 'aviso'" role="note">
      <mat-icon aria-hidden="true">{{ tipo === 'aviso' ? 'warning_amber' : 'info_outline' }}</mat-icon>
      <div class="ayuda-cuerpo">
        <span class="ayuda-resumen"><ng-content></ng-content></span>
        <button *ngIf="detalle" type="button" class="ayuda-mas"
                [attr.aria-expanded]="abierto" (click)="abierto = !abierto">
          {{ abierto ? 'Ocultar' : 'Ver detalle' }}
        </button>
        <div class="ayuda-detalle" [hidden]="!abierto">
          <ng-content select="[ayudaDetalle]"></ng-content>
        </div>
      </div>
    </div>
  `,
  styles: [`
    :host { display: block; }
    .ayuda {
      display: flex; align-items: flex-start; gap: 8px;
      padding: 8px 12px; margin: 0 0 12px; border-radius: 8px;
      font-size: 13px; line-height: 1.45;
      background: var(--cb-accent-faint); border: 1px solid var(--cb-accent-line);
      color: var(--cb-text-strong);
    }
    .ayuda mat-icon { flex-shrink: 0; width: 18px; height: 18px; font-size: 18px; color: var(--cb-accent); margin-top: 1px; }
    .ayuda-aviso { background: var(--cb-warning-faint); border-color: var(--cb-warning-line); }
    .ayuda-aviso mat-icon { color: var(--cb-warning); }
    .ayuda-mas {
      background: none; border: 0; padding: 0; margin-left: 8px; cursor: pointer;
      font: inherit; color: var(--cb-accent); text-decoration: underline;
    }
    .ayuda-detalle { margin-top: 4px; color: var(--cb-text-muted); }
    .ayuda-detalle[hidden] { display: none; }
  `]
})
export class AyudaComponent {
  @Input() tipo: 'info' | 'aviso' = 'info';
  @ContentChild(AyudaDetalleDirective) detalle?: AyudaDetalleDirective;
  abierto = false;
}
