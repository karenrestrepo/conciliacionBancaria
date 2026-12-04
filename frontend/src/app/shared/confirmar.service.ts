import { Component, Inject, Injectable } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';

export interface DatosConfirmacion {
  titulo: string;
  mensaje: string;
  accion?: string;   // texto del botón principal
  peligro?: boolean; // acción destructiva: botón en rojo apagado
}

@Component({
  selector: 'app-confirmar-dialog',
  standalone: true,
  imports: [MatDialogModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>{{ datos.titulo }}</h2>
    <mat-dialog-content><p class="mensaje">{{ datos.mensaje }}</p></mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" [mat-dialog-close]="false" cdkFocusInitial>Cancelar</button>
      <button mat-flat-button type="button" [mat-dialog-close]="true"
              [class.peligro]="datos.peligro">{{ datos.accion || 'Aceptar' }}</button>
    </mat-dialog-actions>
  `,
  styles: [`
    .mensaje { color: var(--cb-text-muted); line-height: 1.5; }
    .peligro { background: var(--cb-danger) !important; color: #fff !important; }
  `]
})
export class ConfirmarDialogComponent {
  constructor(@Inject(MAT_DIALOG_DATA) public datos: DatosConfirmacion) {}
}

/** Reemplaza el confirm() del navegador: explica la consecuencia y enfoca "Cancelar". */
@Injectable({ providedIn: 'root' })
export class ConfirmarService {
  constructor(private dialog: MatDialog) {}

  confirmar(datos: DatosConfirmacion): Observable<boolean> {
    return this.dialog
      .open(ConfirmarDialogComponent, { data: datos, width: '420px', autoFocus: false })
      .afterClosed()
      .pipe(map(r => r === true));
  }
}
