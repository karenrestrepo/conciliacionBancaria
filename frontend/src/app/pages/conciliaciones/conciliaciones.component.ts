import { Component, OnInit, TemplateRef, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Conciliacion } from '../../core/models';

@Component({
  selector: 'app-conciliaciones',
  standalone: true,
  imports: [
    CommonModule, RouterModule, MatCardModule, MatTableModule,
    MatIconModule, MatButtonModule, MatChipsModule,
    MatProgressSpinnerModule, MatTooltipModule, MatDialogModule
  ],
  template: `
    <div class="page-container">
      <div class="page-header">
        <div>
          <h1 class="page-title">Conciliaciones</h1>
          <p class="page-subtitle">Gestión de procesos de conciliación bancaria</p>
        </div>
        <button mat-flat-button routerLink="/nueva-conciliacion"
                *ngIf="canCreate()" class="action-btn">
          <mat-icon>add</mat-icon>
          Nueva conciliación
        </button>
      </div>

      <div class="filtros" *ngIf="!loading && conciliaciones.length > 0" role="search">
        <div class="campo">
          <label for="filtro-texto">Buscar</label>
          <input id="filtro-texto" type="search" placeholder="Banco, cuenta o período (ej. 2026-10)"
                 [value]="texto" (input)="texto = $any($event.target).value">
        </div>
        <div class="campo">
          <label for="filtro-estado">Estado</label>
          <select id="filtro-estado" [value]="estado" (change)="estado = $any($event.target).value">
            <option value="">Todos</option>
            <option value="BORRADOR">Borrador</option>
            <option value="EN_REVISION">En revisión</option>
            <option value="CERRADA">Cerrada</option>
            <option value="ANULADA">Anulada</option>
          </select>
        </div>
        <button mat-button type="button" (click)="limpiarFiltros()" *ngIf="hayFiltros()">
          Limpiar filtros
        </button>
        <span class="conteo" aria-live="polite">
          {{ filtradas.length }} de {{ conciliaciones.length }}
        </span>
      </div>

      <mat-card class="table-card">
        <div *ngIf="loading" class="loading-container">
          <mat-spinner diameter="36"></mat-spinner>
        </div>

        <div *ngIf="!loading && conciliaciones.length === 0" class="empty-state">
          <mat-icon>account_balance</mat-icon>
          <p>No hay conciliaciones registradas</p>
          <button mat-flat-button routerLink="/nueva-conciliacion"
                  *ngIf="canCreate()" class="action-btn">
            Crear primera conciliación
          </button>
        </div>

        <div *ngIf="!loading && conciliaciones.length > 0 && filtradas.length === 0" class="empty-state">
          <mat-icon>search_off</mat-icon>
          <p>Ninguna conciliación coincide con la búsqueda</p>
          <button mat-stroked-button type="button" (click)="limpiarFiltros()">Limpiar filtros</button>
        </div>

        <table mat-table [dataSource]="filtradas"
               *ngIf="!loading && filtradas.length > 0" class="data-table">

          <ng-container matColumnDef="periodo">
            <th mat-header-cell *matHeaderCellDef>Período</th>
            <td mat-cell *matCellDef="let row">
              <span class="periodo-badge">{{ row.periodo }}</span>
            </td>
          </ng-container>

          <ng-container matColumnDef="nombreBanco">
            <th mat-header-cell *matHeaderCellDef>Banco / Cuenta</th>
            <td mat-cell *matCellDef="let row">
              <span class="banco-cuenta">
                <span class="banco-label">{{ row.nombreBanco ?? '—' }}</span>
                <span class="cuenta-label" *ngIf="row.numeroCuenta">{{ row.numeroCuenta }}</span>
              </span>
            </td>
          </ng-container>

          <ng-container matColumnDef="estado">
            <th mat-header-cell *matHeaderCellDef>Estado</th>
            <td mat-cell *matCellDef="let row">
              <span class="estado-chip" [ngClass]="getEstadoClass(row.estado)"
                    [matTooltip]="row.motivoAnulacion ? 'Motivo: ' + row.motivoAnulacion : ''">
                {{ getEstadoLabel(row.estado) }}
              </span>
            </td>
          </ng-container>

          <ng-container matColumnDef="tsCreacion">
            <th mat-header-cell *matHeaderCellDef>Fecha Creación</th>
            <td mat-cell *matCellDef="let row">
              {{ row.tsCreacion | date:'dd/MM/yyyy HH:mm' }}
            </td>
          </ng-container>

          <ng-container matColumnDef="saldoExtracto">
            <th mat-header-cell *matHeaderCellDef>Saldo Extracto</th>
            <td mat-cell *matCellDef="let row">
              {{ row.saldoExtracto != null ? (row.saldoExtracto | currency:'COP':'symbol':'1.0-0') : '—' }}
            </td>
          </ng-container>

          <ng-container matColumnDef="saldoAuxiliar">
            <th mat-header-cell *matHeaderCellDef>Saldo Auxiliar</th>
            <td mat-cell *matCellDef="let row">
              {{ row.saldoAuxiliar != null ? (row.saldoAuxiliar | currency:'COP':'symbol':'1.0-0') : '—' }}
            </td>
          </ng-container>

          <ng-container matColumnDef="diferencia">
            <th mat-header-cell *matHeaderCellDef>Diferencia</th>
            <td mat-cell *matCellDef="let row">
              <span [ngClass]="getDiferenciaClass(row.diferenciaSaldo)">
                {{ row.diferenciaSaldo != null ? (row.diferenciaSaldo | currency:'COP':'symbol':'1.0-0') : '—' }}
              </span>
            </td>
          </ng-container>

          <ng-container matColumnDef="acciones">
            <th mat-header-cell *matHeaderCellDef>Acciones</th>
            <td mat-cell *matCellDef="let row">
              <button mat-icon-button aria-label="Ver sugerencias"
                      [routerLink]="['/sugerencias', row.id]"
                      matTooltip="Ver sugerencias"
                      *ngIf="row.estado !== 'BORRADOR'">
                <mat-icon>rate_review</mat-icon>
              </button>
              <button mat-icon-button aria-label="Cargar archivos"
                      [routerLink]="['/nueva-conciliacion', row.id]"
                      matTooltip="Cargar archivos"
                      *ngIf="row.estado === 'BORRADOR' && canUpload()">
                <mat-icon>upload_file</mat-icon>
              </button>
              <button mat-icon-button type="button" aria-label="Anular conciliación"
                      matTooltip="Anular y liberar el período"
                      (click)="pedirAnulacion(row)"
                      *ngIf="row.estado !== 'ANULADA' && canAnnul()">
                <mat-icon>block</mat-icon>
              </button>
            </td>
          </ng-container>

          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let row; columns: columns;" class="data-row"></tr>
        </table>
      </mat-card>
    </div>
    <ng-template #anularDialog>
      <div class="anular-dialogo" *ngIf="porAnular">
        <h2 mat-dialog-title>Anular la conciliación de {{ porAnular.periodo }} — {{ porAnular.nombreBanco }}</h2>
        <mat-dialog-content>
          <p>
            Quedará como historial de solo consulta y el período se liberará para crear otra.
            No se puede deshacer.
            <strong *ngIf="porAnular.estado === 'CERRADA'">Esta conciliación ya está cerrada.</strong>
          </p>
          <label for="motivo-anulacion">Motivo (obligatorio)</label>
          <textarea id="motivo-anulacion" rows="3" maxlength="500" cdkFocusInitial [value]="motivo"
                    (input)="motivo = $any($event.target).value"></textarea>
          <p class="anular-error" role="alert" *ngIf="errorAnulacion">{{ errorAnulacion }}</p>
        </mat-dialog-content>
        <mat-dialog-actions align="end">
          <button mat-stroked-button type="button" (click)="cancelarAnulacion()" [disabled]="anulando">
            Cancelar
          </button>
          <button mat-flat-button type="button" class="anular-btn" (click)="confirmarAnulacion()"
                  [disabled]="anulando || !motivo.trim()">
            {{ anulando ? 'Anulando...' : 'Anular conciliación' }}
          </button>
        </mat-dialog-actions>
      </div>
    </ng-template>
  `,
  styles: [`
    .page-container { padding: 32px; max-width: 1200px; }

    .page-header {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      margin-bottom: 32px;
    }

    .page-title {
      font-size: 26px;
      font-weight: 600;
      color: #1a2332;
      margin: 0 0 4px;
    }

    .page-subtitle { font-size: 14px; color: var(--cb-text-muted); margin: 0; }

    .action-btn {
      background: #1a2332 !important;
      color: #fff !important;
      border-radius: 8px !important;
      height: 42px;
      gap: 6px;
    }

    .table-card {
      border-radius: 10px !important;
      box-shadow: 0 2px 8px rgba(0,0,0,0.06) !important;
      overflow: hidden;
    }

    .loading-container {
      display: flex;
      justify-content: center;
      padding: 60px;
    }

    .empty-state {
      display: flex;
      flex-direction: column;
      align-items: center;
      padding: 60px;
      color: var(--cb-text-muted);
      gap: 12px;
    }

    .empty-state mat-icon {
      font-size: 48px;
      width: 48px;
      height: 48px;
      color: #b0bec5;
    }

    .data-table { width: 100%; }

    .mat-mdc-header-row { background: #f8fafc; }

    .mat-mdc-header-cell {
      font-size: 12px !important;
      font-weight: 600 !important;
      color: var(--cb-text-muted) !important;
      text-transform: uppercase;
      letter-spacing: 0.5px;
    }

    .data-row:hover { background: #f8fafc; }

    .mat-mdc-cell {
      font-size: 14px;
      color: #1a2332;
      padding: 14px 16px !important;
    }

    .periodo-badge {
      background: var(--cb-accent-soft);
      color: #1a2332;
      padding: 4px 10px;
      border-radius: 6px;
      font-weight: 600;
      font-size: 13px;
    }

    .estado-chip {
      padding: 4px 12px;
      border-radius: 20px;
      font-size: 12px;
      font-weight: 500;
    }

    .estado-borrador { background: var(--cb-neutral-soft); color: var(--cb-text-strong); }
    .estado-revision { background: var(--cb-warning-soft); color: var(--cb-warning-text); }
    .estado-cerrada { background: var(--cb-success-soft); color: var(--cb-success-text); }
    .estado-anulada { background: var(--cb-danger-soft); color: var(--cb-danger-text); }

    .anular-dialogo h2 { font-size: 17px; color: #1a2332; }
    .anular-dialogo p, .anular-dialogo label { font-size: 14px; color: #4b5563; }
    .anular-dialogo textarea {
      width: 100%; box-sizing: border-box; margin-top: 6px; padding: 8px;
      border: 1px solid #cbd5e1; border-radius: 8px; font: inherit; resize: vertical;
    }
    .anular-error { color: var(--cb-danger) !important; }
    .anular-dialogo mat-dialog-actions { gap: 10px; padding: 12px 24px 20px; }
    .anular-btn:not([disabled]) { background: var(--cb-danger) !important; color: #fff !important; }

    .filtros {
      display: flex; flex-wrap: wrap; align-items: flex-end; gap: 16px;
      margin-bottom: 16px;
    }
    .filtros .campo { display: flex; flex-direction: column; gap: 4px; }
    .filtros label { font-size: 12px; font-weight: 600; color: var(--cb-text-muted); }
    .filtros input, .filtros select {
      height: 40px; padding: 0 12px; border: 1px solid var(--cb-border); border-radius: 8px;
      font: inherit; font-size: 14px; background: #fff; color: var(--cb-text);
    }
    .filtros input { width: 320px; max-width: 100%; }
    .filtros .conteo { margin-left: auto; font-size: 13px; color: var(--cb-text-muted); }

    .diff-cero { color: var(--cb-success); font-weight: 600; }
    .diff-positivo { color: var(--cb-warning); font-weight: 600; }
    .diff-negativo { color: var(--cb-danger); font-weight: 600; }

    .banco-cuenta { display: flex; flex-direction: column; gap: 2px; }
    .banco-label { font-weight: 500; font-size: 13px; }
    .cuenta-label { font-size: 12px; color: var(--cb-text-muted); font-family: monospace; }
  `]
})
export class ConciliacionesComponent implements OnInit {
  conciliaciones: Conciliacion[] = [];
  loading = true;
  columns = ['periodo', 'nombreBanco', 'estado', 'tsCreacion', 'saldoExtracto', 'saldoAuxiliar', 'diferencia', 'acciones'];

  texto = '';
  estado = '';

  porAnular: Conciliacion | null = null;
  motivo = '';
  anulando = false;
  errorAnulacion = '';

  @ViewChild('anularDialog') anularDialog!: TemplateRef<unknown>;
  private dialogRef: MatDialogRef<unknown> | null = null;

  constructor(private api: ApiService, public auth: AuthService, private dialog: MatDialog) {}

  ngOnInit(): void {
    this.cargar();
  }

  private cargar(): void {
    this.api.listarConciliaciones().subscribe({
      next: res => {
        this.conciliaciones = res.data;
        this.loading = false;
      },
      error: () => { this.loading = false; }
    });
  }

  canUpload(): boolean {
    return this.auth.hasPermiso('CARGAR_ARCHIVOS');
  }

  get filtradas(): Conciliacion[] {
    const q = normalizar(this.texto);
    return this.conciliaciones.filter(c =>
      (!this.estado || c.estado === this.estado) &&
      (!q || normalizar(`${c.periodo} ${c.nombreBanco ?? ''} ${c.numeroCuenta ?? ''}`).includes(q)));
  }

  hayFiltros(): boolean {
    return !!this.texto.trim() || !!this.estado;
  }

  limpiarFiltros(): void {
    this.texto = '';
    this.estado = '';
  }

  canAnnul(): boolean {
    return this.auth.hasPermiso('APROBAR_CONCILIACION');
  }

  pedirAnulacion(conciliacion: Conciliacion): void {
    this.porAnular = conciliacion;
    this.motivo = '';
    this.errorAnulacion = '';
    this.dialogRef = this.dialog.open(this.anularDialog, { width: '480px', maxWidth: '92vw' });
    this.dialogRef.afterClosed().subscribe(() => this.porAnular = null);
  }

  cancelarAnulacion(): void {
    this.dialogRef?.close();
    this.dialogRef = null;
    this.porAnular = null;
  }

  confirmarAnulacion(): void {
    if (!this.porAnular || !this.motivo.trim() || this.anulando) return;
    this.anulando = true;
    this.errorAnulacion = '';
    // Mientras se guarda, la ventana no se cierra con Esc ni con clic afuera.
    if (this.dialogRef) this.dialogRef.disableClose = true;
    this.api.anularConciliacion(this.porAnular.id, this.motivo.trim()).subscribe({
      next: () => {
        this.anulando = false;
        this.cancelarAnulacion();
        this.cargar();
      },
      error: err => {
        this.anulando = false;
        if (this.dialogRef) this.dialogRef.disableClose = false;
        this.errorAnulacion = err.error?.message ?? 'No se pudo anular la conciliación';
      }
    });
  }

  canCreate(): boolean {
    return this.auth.hasPermiso('CREAR_CONCILIACION');
  }

  getEstadoClass(estado: string): string {
    const map: Record<string, string> = {
      'BORRADOR': 'estado-borrador',
      'EN_REVISION': 'estado-revision',
      'CERRADA': 'estado-cerrada',
      'ANULADA': 'estado-anulada'
    };
    return map[estado] ?? '';
  }

  getEstadoLabel(estado: string): string {
    const map: Record<string, string> = {
      'BORRADOR': 'Borrador',
      'EN_REVISION': 'En Revisión',
      'CERRADA': 'Cerrada',
      'ANULADA': 'Anulada'
    };
    return map[estado] ?? estado;
  }

  getDiferenciaClass(diff: number | null): string {
    if (diff === null) return '';
    if (diff === 0) return 'diff-cero';
    if (diff > 0) return 'diff-positivo';
    return 'diff-negativo';
  }
}

/** Sin tildes ni mayúsculas, para que "bogota" encuentre "Bogotá". */
function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
}
