import { Component, OnInit } from '@angular/core';
import { of } from 'rxjs';
import { CommonModule, CurrencyPipe } from '@angular/common';
import { RouterModule, ActivatedRoute } from '@angular/router';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatDividerModule } from '@angular/material/divider';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { Conciliacion, Partida } from '../../core/models';
import { ReportePendientesDialogComponent } from './reporte-pendientes-dialog.component';
import { FiltrosReportePendientes, filtrarPartidasParaReporte } from './reporte-pendientes.util';
import { generarPdfPendientes } from './reporte-pendientes-pdf';

@Component({
  selector: 'app-partidas',
  standalone: true,
  imports: [
    CommonModule, RouterModule, ReactiveFormsModule, MatCardModule,
    MatIconModule, MatButtonModule, MatCheckboxModule,
    MatFormFieldModule, MatInputModule,
    MatSnackBarModule, MatProgressSpinnerModule, MatDividerModule,
    MatTooltipModule, MatDialogModule, CurrencyPipe
  ],
  template: `
    <div class="page-container">
      <div class="page-header">
        <div>
          <h1 class="page-title">Movimientos Pendientes</h1>
          <p class="page-subtitle">Conciliación #{{ idConciliacion }} — Cruce manual o dejar para el próximo mes</p>
        </div>
        <div class="header-actions">
          <button mat-stroked-button class="reporte-btn"
                  [disabled]="generandoReporte"
                  (click)="abrirReporte()">
            <mat-spinner diameter="16" *ngIf="generandoReporte"></mat-spinner>
            <mat-icon *ngIf="!generandoReporte">picture_as_pdf</mat-icon>
            {{ generandoReporte ? 'Generando…' : 'Generar reporte' }}
          </button>
          <button mat-stroked-button [routerLink]="['/sugerencias', idConciliacion]" class="back-btn">
            <mat-icon>arrow_back</mat-icon>
            Volver a Sugerencias
          </button>
        </div>
      </div>

      <div *ngIf="loading" class="loading-container">
        <mat-spinner diameter="36"></mat-spinner>
      </div>

      <ng-container *ngIf="!loading">

        <!-- ── Resumen ──────────────────────────────────────────────────────── -->
        <div class="summary-row">
          <span class="count-badge pending">{{ getPendientes() }} pendiente(s)</span>
          <span class="count-badge incomplete" *ngIf="getIncompletos() > 0">{{ getIncompletos() }} cruce(s) incompleto(s)</span>
<span class="count-badge dragged" *ngIf="getArrastradas() > 0">{{ getArrastradas() }} próximo mes</span>
          <span class="count-badge historical" *ngIf="partidasHistoricas.length > 0">
            {{ partidasHistoricas.length }} de meses anteriores
          </span>
        </div>

        <!-- ── Panel de gastos bancarios ─────────────────────────────────── -->
        <mat-card class="gastos-card" *ngIf="totalGastosBancarios > 0">
          <mat-card-content>
            <div class="gastos-row">
              <mat-icon class="gastos-icon">account_balance</mat-icon>
              <div>
                <p class="gastos-label">Gastos bancarios a registrar en contabilidad</p>
                <p class="gastos-monto">{{ totalGastosBancarios | currency:'COP':'symbol':'1.2-2' }}</p>
              </div>
            </div>
          </mat-card-content>
        </mat-card>

        <!-- ── Lista de partidas visibles ─────────────────────────────────── -->
        <ng-container *ngFor="let p of partidasVisibles()">
          <div class="partida-card"
               [class.incompleto]="esIncompleto(p)"
               [class.resuelta]="p.estado === 'ARRASTRADA'">
            <mat-card>
              <mat-card-content>

                <!-- Cabecera -->
                <div class="partida-header">
                  <div class="partida-meta">
                    <span class="origen-badge" [class.bancario]="p.tipoOrigen === 'BANCARIO'"
                                                [class.contable]="p.tipoOrigen === 'CONTABLE'">
                      <mat-icon>{{ p.tipoOrigen === 'BANCARIO' ? 'account_balance' : 'book' }}</mat-icon>
                      {{ p.tipoOrigen === 'BANCARIO' ? 'Movimiento Bancario' : 'Movimiento Contable' }}
                    </span>
                    <span class="partida-id">Partida #{{ p.id }}</span>
                  </div>
                  <span class="estado-badge"
                        [class.pendiente]="p.estado === 'PENDIENTE'"
                        [class.incompleto]="esIncompleto(p)"
                        [class.arrastrada]="p.estado === 'ARRASTRADA'">
                    {{ getEstadoLabel(p) }}
                  </span>
                </div>

                <!-- Detalles del movimiento -->
                <div class="mov-detalle">
                  <div class="mov-detalle-item">
                    <mat-icon>calendar_today</mat-icon>
                    <span>{{ p.fechaMovimiento | date:'dd/MM/yyyy' }}</span>
                  </div>
                  <div class="mov-detalle-item" *ngIf="p.descripcionMovimiento">
                    <mat-icon>description</mat-icon>
                    <span class="mov-desc-text" [title]="p.descripcionMovimiento">{{ p.descripcionMovimiento }}</span>
                  </div>
                  <div class="mov-detalle-item" *ngIf="p.ultimosDigitosTarjeta">
                    <mat-icon>credit_card</mat-icon>
                    <span class="tarjeta-tag">•••• {{ p.ultimosDigitosTarjeta }}</span>
                  </div>
                  <div class="mov-detalle-item">
                    <mat-icon>attach_money</mat-icon>
                    <span class="mov-monto"
                          [class.debito]="p.tipoMovimiento === 'DEBITO'"
                          [class.credito]="p.tipoMovimiento === 'CREDITO'">
                      {{ p.tipoMovimiento === 'DEBITO' ? '−' : '+' }}
                      {{ p.montoMovimiento | currency:'COP':'symbol':'1.2-2' }}
                    </span>
                  </div>
                </div>

                <!-- Nota de cruce incompleto -->
                <div *ngIf="esIncompleto(p)" class="nota-incompleto">
                  <mat-icon>warning</mat-icon>
                  <span>Cruce incompleto — diferencia: <strong>{{ getDiferenciaIncompleto(p) | currency:'COP':'symbol':'1.2-2' }}</strong></span>
                </div>

                <!-- Nota arrastrada -->
                <div *ngIf="p.estado === 'ARRASTRADA'" class="nota-resuelta arrastrada">
                  <mat-icon>forward</mat-icon>
                  <span>Marcada para el período <strong>{{ p.periodoArrastre }}</strong></span>
                </div>

                <!-- Acciones (solo PENDIENTE o INCOMPLETO) -->
                <div *ngIf="p.estado === 'PENDIENTE' || esIncompleto(p)" class="acciones-row">

                  <!-- Botón Dejar para próximo mes -->
                  <button class="accion-toggle"
                          [class.activo]="mostrandoProximo[p.id]"
                          (click)="toggleProximoMes(p.id)">
                    <mat-icon>{{ mostrandoProximo[p.id] ? 'expand_less' : 'forward' }}</mat-icon>
                    {{ mostrandoProximo[p.id] ? 'Cancelar' : 'Próximo mes' }}
                  </button>

                  <!-- Botón Cruzar -->
                  <button class="accion-toggle cruzar-toggle"
                          [class.activo]="cruzarAbierto === p.id"
                          (click)="toggleCruzar(p.id)">
                    <mat-icon>{{ cruzarAbierto === p.id ? 'expand_less' : 'compare_arrows' }}</mat-icon>
                    {{ cruzarAbierto === p.id ? 'Cancelar' : 'Cruzar' }}
                  </button>

                </div>

                <!-- Formulario próximo mes -->
                <form *ngIf="mostrandoProximo[p.id]"
                      [formGroup]="getArrastrarForm(p.id)"
                      (ngSubmit)="arrastrar(p)"
                      class="proximo-form">
                  <mat-form-field appearance="outline" class="field-periodo">
                    <mat-label>Período destino (YYYY-MM)</mat-label>
                    <input matInput formControlName="periodoDestino" [placeholder]="siguienteMes()">
                    <mat-error>Formato YYYY-MM requerido</mat-error>
                  </mat-form-field>
                  <button mat-flat-button class="arrastrar-btn" type="submit"
                          [disabled]="saving[p.id]">
                    <mat-spinner diameter="16" *ngIf="saving[p.id]"></mat-spinner>
                    <span *ngIf="!saving[p.id]">Confirmar</span>
                  </button>
                </form>

                <!-- Panel de cruce inline -->
                <div *ngIf="cruzarAbierto === p.id" class="cruzar-panel">

                  <!-- Opción: Gasto bancario -->
                  <button mat-stroked-button class="gasto-btn"
                          [disabled]="guardando"
                          (click)="cruzarComoGasto(p)">
                    <mat-spinner diameter="14" *ngIf="guardando && guardandoOrigen === p.id && guardandoTipo === 'GASTO_BANCARIO'"></mat-spinner>
                    <mat-icon *ngIf="!(guardando && guardandoOrigen === p.id && guardandoTipo === 'GASTO_BANCARIO')">receipt_long</mat-icon>
                    Marcar como gasto bancario
                  </button>

                  <!-- Lista de otras partidas para cruzar -->
                  <div *ngIf="otrasPartidasPendientes(p.id).length > 0">
                    <p class="cruzar-subtitle">O selecciona movimientos para cruzar con este:</p>
                    <div *ngFor="let otra of otrasPartidasPendientes(p.id)" class="otra-partida"
                         [class.seleccionada]="cruzarSeleccion.has(otra.id)"
                         (click)="toggleCruzarSeleccion(otra.id)">
                      <mat-checkbox [checked]="cruzarSeleccion.has(otra.id)"
                                    (change)="toggleCruzarSeleccion(otra.id)"
                                    (click)="$event.stopPropagation()">
                      </mat-checkbox>
                      <span class="otra-badge" [class.bancario]="otra.tipoOrigen === 'BANCARIO'"
                                               [class.contable]="otra.tipoOrigen === 'CONTABLE'">
                        {{ otra.tipoOrigen === 'BANCARIO' ? 'Bancario' : 'Contable' }}
                      </span>
                      <span class="otra-desc">
                        {{ otra.descripcionMovimiento || ('Partida #' + otra.id) }}
                        <span *ngIf="otra.ultimosDigitosTarjeta" class="tarjeta-tag-inline">•••• {{ otra.ultimosDigitosTarjeta }}</span>
                      </span>
                      <span class="otra-monto" [class.debito]="otra.tipoMovimiento === 'DEBITO'"
                                               [class.credito]="otra.tipoMovimiento === 'CREDITO'">
                        {{ otra.tipoMovimiento === 'DEBITO' ? '−' : '+' }}{{ otra.montoMovimiento | currency:'COP':'symbol':'1.2-2' }}
                      </span>
                    </div>

                    <!-- Resumen de la selección + confirmar -->
                    <div *ngIf="cruzarSeleccion.size > 0" class="cruzar-resumen">
                      <div class="cruzar-resumen-montos">
                        <span>Origen: <strong>{{ montoSignado(p) | currency:'COP':'symbol':'1.2-2' }}</strong></span>
                        <span>Seleccionados: <strong>{{ totalSeleccionados(p.id) | currency:'COP':'symbol':'1.2-2' }}</strong></span>
                        <span class="diferencia" [class.cero]="diferenciaCruce(p) === 0">
                          Diferencia: <strong>{{ diferenciaCruce(p) | currency:'COP':'symbol':'1.2-2' }}</strong>
                        </span>
                      </div>
                      <button mat-flat-button class="confirmar-btn"
                              [disabled]="guardando"
                              (click)="confirmarCruce(p)">
                        <mat-spinner diameter="14" *ngIf="guardando && guardandoOrigen === p.id && guardandoTipo === 'CRUZAR'"></mat-spinner>
                        <mat-icon *ngIf="!(guardando && guardandoOrigen === p.id && guardandoTipo === 'CRUZAR')">done</mat-icon>
                        {{ diferenciaCruce(p) === 0 ? 'Confirmar cruce' : 'Confirmar cruce incompleto' }}
                      </button>
                    </div>
                  </div>

                  <p *ngIf="otrasPartidasPendientes(p.id).length === 0" class="cruzar-empty">
                    No hay otras partidas pendientes para cruzar con este movimiento.
                  </p>
                </div>

              </mat-card-content>
            </mat-card>
          </div>
        </ng-container>

        <div *ngIf="partidasVisibles().length === 0" class="empty-state">
          <mat-icon>check_circle</mat-icon>
          <p>No hay movimientos pendientes para esta conciliación</p>
        </div>

        <!-- ── Partidas de meses anteriores ─────────────────────────────── -->
        <ng-container *ngIf="partidasHistoricas.length > 0">
          <mat-divider class="section-divider"></mat-divider>
          <div class="historicas-header">
            <mat-icon>history</mat-icon>
            <div>
              <h2 class="historicas-title">Movimientos de conciliaciones anteriores</h2>
              <p class="historicas-subtitle">Pendientes de períodos anteriores para la misma cuenta.</p>
            </div>
          </div>
          <div *ngFor="let p of partidasHistoricas" class="partida-card historica">
            <mat-card>
              <mat-card-content>
                <div class="partida-header">
                  <div class="partida-meta">
                    <span class="hist-badge">Conciliación #{{ p.idConciliacion }}</span>
                    <span class="origen-badge" [class.bancario]="p.tipoOrigen === 'BANCARIO'"
                                                [class.contable]="p.tipoOrigen === 'CONTABLE'">
                      <mat-icon>{{ p.tipoOrigen === 'BANCARIO' ? 'account_balance' : 'book' }}</mat-icon>
                      {{ p.tipoOrigen === 'BANCARIO' ? 'Bancario' : 'Contable' }}
                    </span>
                  </div>
                  <span class="estado-badge pendiente">Pendiente</span>
                </div>
                <div class="mov-detalle">
                  <div class="mov-detalle-item">
                    <mat-icon>calendar_today</mat-icon>
                    <span>{{ p.fechaMovimiento | date:'dd/MM/yyyy' }}</span>
                  </div>
                  <div class="mov-detalle-item" *ngIf="p.descripcionMovimiento">
                    <mat-icon>description</mat-icon>
                    <span class="mov-desc-text">{{ p.descripcionMovimiento }}</span>
                  </div>
                  <div class="mov-detalle-item" *ngIf="p.ultimosDigitosTarjeta">
                    <mat-icon>credit_card</mat-icon>
                    <span class="tarjeta-tag">•••• {{ p.ultimosDigitosTarjeta }}</span>
                  </div>
                  <div class="mov-detalle-item">
                    <mat-icon>attach_money</mat-icon>
                    <span class="mov-monto"
                          [class.debito]="p.tipoMovimiento === 'DEBITO'"
                          [class.credito]="p.tipoMovimiento === 'CREDITO'">
                      {{ p.tipoMovimiento === 'DEBITO' ? '−' : '+' }}
                      {{ p.montoMovimiento | currency:'COP':'symbol':'1.2-2' }}
                    </span>
                  </div>
                </div>
              </mat-card-content>
            </mat-card>
          </div>
        </ng-container>

      </ng-container>
    </div>
  `,
  styles: [`
    .page-container { padding: 32px; }
    .page-header { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 24px; }
    .page-title { font-size: 24px; font-weight: 600; color: #1a2332; margin: 0 0 4px; }
    .page-subtitle { font-size: 13px; color: var(--cb-text-muted); margin: 0; }
    .header-actions { display: flex; align-items: center; gap: 10px; }
    .back-btn { color: var(--cb-text-muted); }
    .reporte-btn { display: flex; align-items: center; gap: 6px; color: var(--cb-accent); border-color: var(--cb-accent-line); }
    .reporte-btn mat-spinner { display: inline-block; }
    .loading-container { display: flex; justify-content: center; padding: 40px; }

    .summary-row { display: flex; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
    .count-badge { padding: 5px 14px; border-radius: 20px; font-size: 13px; font-weight: 500; }
    .count-badge.pending    { background: var(--cb-warning-soft); color: var(--cb-warning-text); }
    .count-badge.incomplete, .estado-badge.incompleto { background: var(--cb-danger-soft); color: var(--cb-danger-text); }
    .count-badge.dragged, .estado-badge.arrastrada { background: var(--cb-accent-soft); color: var(--cb-accent-strong); }
    .count-badge.historical, .hist-badge { background: #f3f4f6; color: #374151; }

    .gastos-card { margin-bottom: 20px; border-left: 4px solid var(--cb-warning) !important; border-radius: 10px !important; box-shadow: 0 2px 8px rgba(0,0,0,0.06) !important; }
    .gastos-row { display: flex; align-items: center; gap: 16px; }
    .gastos-icon { font-size: 32px; width: 32px; height: 32px; color: var(--cb-warning); }
    .gastos-label { margin: 0 0 4px; font-size: 13px; color: var(--cb-text-muted); }
    .gastos-monto { margin: 0; font-size: 22px; font-weight: 700; color: var(--cb-warning-text); }

    .partida-card { margin-bottom: 14px; }
    .partida-card mat-card { border-radius: 10px !important; box-shadow: 0 2px 6px rgba(0,0,0,0.06) !important; }
    .partida-card.incompleto mat-card { border-left: 4px solid var(--cb-danger) !important; }
    .partida-card.resuelta mat-card { opacity: 0.65; }
    .partida-card.historica mat-card { border: 1px dashed #d1d5db !important; background: #fafafa; }

    .partida-header { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; flex-wrap: wrap; }
    .partida-meta { display: flex; align-items: center; gap: 10px; flex: 1; flex-wrap: wrap; }

    .origen-badge { display: flex; align-items: center; gap: 6px; padding: 4px 12px; border-radius: 6px; font-size: 13px; font-weight: 500; }
    .origen-badge mat-icon { font-size: 15px; width: 15px; height: 15px; }
    .origen-badge.bancario, .otra-badge.bancario { background: var(--cb-accent-soft); color: var(--cb-accent-strong); }
    .origen-badge.contable, .otra-badge.contable { background: var(--cb-neutral-soft); color: var(--cb-text-strong); }
    .partida-id { font-size: 12px; color: var(--cb-text-subtle); }
    .hist-badge { padding: 3px 10px; border-radius: 6px; font-size: 12px; font-weight: 500; }

    .estado-badge { padding: 4px 12px; border-radius: 20px; font-size: 12px; font-weight: 600; white-space: nowrap; margin-left: auto; }
    .estado-badge.pendiente  { background: var(--cb-warning-soft); color: var(--cb-warning-text); }

    .mov-detalle {
      display: flex; gap: 20px; flex-wrap: wrap; align-items: center;
      background: #f8fafc; border: 1px solid #e5e7eb; border-radius: 8px;
      padding: 10px 14px; margin-bottom: 10px;
    }
    .mov-detalle-item { display: flex; align-items: center; gap: 6px; font-size: 13px; color: #374151; }
    .mov-detalle-item mat-icon { font-size: 15px; width: 15px; height: 15px; color: var(--cb-text-subtle); }
    .mov-desc-text { max-width: 320px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .tarjeta-tag {
      background: #f3f4f6; color: #4b5563; font-size: 12px; font-weight: 600;
      padding: 2px 8px; border-radius: 10px; letter-spacing: 0.5px;
    }
    .tarjeta-tag-inline {
      font-size: 12px; color: var(--cb-text-subtle); margin-left: 6px; white-space: nowrap;
    }
    .mov-monto { font-weight: 600; }
    .mov-monto.debito,  .otra-monto.debito  { color: var(--cb-danger); }
    .mov-monto.credito, .otra-monto.credito { color: var(--cb-success); }

    .nota-incompleto {
      display: flex; align-items: center; gap: 8px;
      background: var(--cb-danger-faint); border: 1px solid var(--cb-danger-line); border-radius: 8px;
      padding: 8px 14px; font-size: 13px; color: var(--cb-danger-text); margin-bottom: 10px;
    }
    .nota-incompleto mat-icon { font-size: 16px; width: 16px; height: 16px; color: var(--cb-danger); flex-shrink: 0; }
    .nota-resuelta { display: flex; align-items: center; gap: 8px; border-radius: 8px; padding: 8px 14px; font-size: 13px; margin-bottom: 8px; }
    .nota-resuelta mat-icon { font-size: 18px; width: 18px; height: 18px; flex-shrink: 0; }
    .nota-resuelta.arrastrada { background: var(--cb-accent-soft); border: 1px solid var(--cb-accent-line); color: var(--cb-accent); }

    .acciones-row { display: flex; gap: 10px; margin-top: 6px; flex-wrap: wrap; }
    .accion-toggle {
      display: inline-flex; align-items: center; gap: 6px;
      border: 1px solid #d1d5db; border-radius: 8px;
      background: #fff; color: var(--cb-text-muted); padding: 6px 14px;
      font-size: 13px; cursor: pointer; transition: all 0.15s;
    }
    .accion-toggle mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .accion-toggle:hover { border-color: var(--cb-accent); color: var(--cb-accent); background: var(--cb-accent-faint); }
    .accion-toggle.activo { border-color: var(--cb-accent); color: var(--cb-accent); background: var(--cb-accent-soft); }
    .accion-toggle.cruzar-toggle:hover { border-color: var(--cb-accent-strong); color: var(--cb-accent-strong); background: var(--cb-accent-faint); }
    .accion-toggle.cruzar-toggle.activo { border-color: var(--cb-accent-strong); color: var(--cb-accent-strong); background: var(--cb-accent-soft); }

    .proximo-form { display: flex; align-items: center; gap: 12px; margin-top: 12px; flex-wrap: wrap; }
    .field-periodo { width: 220px; }
    .arrastrar-btn { background: var(--cb-accent) !important; color: #fff !important; border-radius: 8px !important; height: 42px; }

    /* Panel de cruce inline */
    .cruzar-panel {
      margin-top: 12px;
      background: var(--cb-accent-faint);
      border: 1px solid var(--cb-accent-line);
      border-radius: 10px;
      padding: 16px;
    }
    .gasto-btn {
      border-color: var(--cb-warning) !important; color: var(--cb-warning-text) !important;
      background: var(--cb-warning-faint) !important; border-radius: 8px !important;
      font-weight: 500 !important; margin-bottom: 16px;
      display: flex; align-items: center; gap: 6px;
    }
    .gasto-btn mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .cruzar-subtitle { font-size: 13px; color: #374151; margin: 0 0 10px; font-weight: 500; }
    .cruzar-empty { font-size: 13px; color: var(--cb-text-muted); margin: 8px 0 0; }

    .otra-partida {
      display: flex; align-items: center; gap: 10px;
      background: #fff; border: 1px solid #e5e7eb; border-radius: 8px;
      padding: 8px 12px; margin-bottom: 6px; cursor: pointer; transition: all 0.12s;
    }
    .otra-partida:hover { border-color: var(--cb-accent-line); background: var(--cb-accent-faint); }
    .otra-partida.seleccionada { border-color: var(--cb-accent); background: var(--cb-accent-faint); }
    .otra-badge { padding: 2px 8px; border-radius: 5px; font-size: 12px; font-weight: 600; flex-shrink: 0; }
    .otra-desc { flex: 1; font-size: 13px; color: #374151; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .otra-monto { font-size: 13px; font-weight: 600; flex-shrink: 0; }

    .cruzar-resumen {
      margin-top: 12px; padding: 12px; background: #fff;
      border: 1px solid var(--cb-accent-line); border-radius: 8px;
      display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap;
    }
    .cruzar-resumen-montos { display: flex; gap: 20px; flex-wrap: wrap; font-size: 13px; color: #374151; }
    .diferencia { color: var(--cb-danger); }
    .diferencia.cero { color: var(--cb-success); }
    .confirmar-btn { background: var(--cb-accent-strong) !important; color: #fff !important; border-radius: 8px !important; display: flex; align-items: center; gap: 6px; }
    .confirmar-btn mat-icon { font-size: 18px; width: 18px; height: 18px; }

.empty-state { text-align: center; padding: 60px; color: var(--cb-text-subtle); }
    .empty-state mat-icon { font-size: 48px; width: 48px; height: 48px; display: block; margin: 0 auto 12px; color: var(--cb-success); }
    .section-divider { margin: 32px 0 24px; }
    .historicas-header { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 20px; }
    .historicas-header mat-icon { color: var(--cb-text-muted); margin-top: 4px; font-size: 22px; }
    .historicas-title { font-size: 17px; font-weight: 600; color: #374151; margin: 0 0 4px; }
    .historicas-subtitle { font-size: 13px; color: var(--cb-text-muted); margin: 0; }
  `]
})
export class PartidasComponent implements OnInit {
  idConciliacion!: number;
  periodoConciliacion: string | null = null;
  /** Conciliación completa (banco + período) -- la necesita el reporte de pendientes en PDF. */
  conciliacion: Conciliacion | null = null;
  partidas: any[] = [];
  partidasHistoricas: any[] = [];
  loading = true;
  guardando = false;
  guardandoOrigen: number | null = null;
  guardandoTipo: string | null = null;
  totalGastosBancarios = 0;
  generandoReporte = false;

  saving: Record<number, boolean> = {};
  mostrandoProximo: Record<number, boolean> = {};
  cruzarAbierto: number | null = null;
  cruzarSeleccion = new Set<number>();
private arrastrarForms: Record<number, FormGroup> = {};

  constructor(
    private route: ActivatedRoute,
    private api: ApiService,
    private fb: FormBuilder,
    private snackBar: MatSnackBar,
    private dialog: MatDialog
  ) {}

  ngOnInit(): void {
    this.idConciliacion = +this.route.snapshot.paramMap.get('id')!;
    // El período debe estar disponible ANTES de cargar() -- ese método arma los
    // formularios de "próximo mes" usando siguienteMes(), que depende de él.
    this.api.obtenerConciliacion(this.idConciliacion).subscribe({
      next: res => {
        this.conciliacion = res.data;
        this.periodoConciliacion = res.data.periodo;
        this.cargar();
      },
      error: () => this.cargar()  // periodoConciliacion/conciliacion quedan null; siguienteMes() cae al fallback de hoy
    });
  }

  cargar(): void {
    this.loading = true;
    this.api.listarPartidas(this.idConciliacion).subscribe({
      next: res => {
        this.partidas = res.data;
        this.partidas.forEach(p => {
          if (p.estado === 'PENDIENTE' || this.esIncompleto(p)) {
            this.arrastrarForms[p.id] = this.fb.group({
              periodoDestino: [this.siguienteMes(), [
                Validators.required,
                Validators.pattern(/^\d{4}-(0[1-9]|1[0-2])$/)
              ]]
            });
          }
        });
        this.loading = false;
      },
      error: () => { this.loading = false; }
    });
    this.api.listarPartidasHistoricas(this.idConciliacion).subscribe({
      next: res => { this.partidasHistoricas = res.data; }
    });
    this.actualizarGastos();
  }

  /** Vuelve a pedir las partidas sin mostrar la pantalla de carga. */
  private refrescarPartidas(): void {
    this.api.listarPartidas(this.idConciliacion).subscribe({
      next: res => { this.partidas = res.data; },
      error: () => this.snackBar.open('No se pudo actualizar la lista. Recargue la página.', 'Cerrar',
        { duration: 4000 })
    });
  }

  actualizarGastos(): void {
    this.api.listarGastosAgrupadosConciliacion(this.idConciliacion).subscribe({
      next: res => {
        this.totalGastosBancarios = (res.data as any[]).reduce((sum: number, g: any) => sum + (g.total ?? 0), 0);
      }
    });
  }

  // ── Filtros ───────────────────────────────────────────────────────────────

  esIncompleto(p: any): boolean {
    return p.estado === 'CRUZADA' && p.justificacion?.startsWith('INCOMPLETO|');
  }

  partidasVisibles(): any[] {
    return this.partidas.filter(p =>
      p.estado === 'PENDIENTE' || p.estado === 'ARRASTRADA' || this.esIncompleto(p)
    );
  }

  otrasPartidasPendientes(idOrigen: number): any[] {
    return this.partidas.filter(p => p.id !== idOrigen && (p.estado === 'PENDIENTE' || this.esIncompleto(p)));
  }

  // ── Toggle paneles ────────────────────────────────────────────────────────

  toggleProximoMes(id: number): void {
    this.mostrandoProximo[id] = !this.mostrandoProximo[id];
    if (this.mostrandoProximo[id]) this.cruzarAbierto = null;
  }

  toggleCruzar(id: number): void {
    if (this.cruzarAbierto === id) {
      this.cruzarAbierto = null;
      this.cruzarSeleccion.clear();
    } else {
      this.cruzarAbierto = id;
      this.cruzarSeleccion.clear();
      this.mostrandoProximo[id] = false;
    }
  }

  toggleCruzarSeleccion(id: number): void {
    if (this.cruzarSeleccion.has(id)) {
      this.cruzarSeleccion.delete(id);
    } else {
      this.cruzarSeleccion.add(id);
    }
  }

  // ── Montos y diferencias ─────────────────────────────────────────────────

  montoSignado(p: any): number {
    const m = p.montoMovimiento ?? 0;
    return p.tipoMovimiento === 'DEBITO' ? -m : m;
  }

  totalSeleccionados(idOrigen: number): number {
    return this.aCentavos(this.partidas
      .filter(p => this.cruzarSeleccion.has(p.id))
      .reduce((s, p) => s + Math.abs(p.montoMovimiento ?? 0), 0));
  }

  diferenciaCruce(origen: any): number {
    return this.aCentavos(Math.abs(origen.montoMovimiento ?? 0) - this.totalSeleccionados(origen.id));
  }

  /** Evita que sumas con decimales (0,1 + 0,2) dejen una diferencia fantasma de 0,0000001. */
  private aCentavos(valor: number): number {
    return Math.round(valor * 100) / 100;
  }

  // ── Acciones ──────────────────────────────────────────────────────────────

  cruzarComoGasto(p: any): void {
    if (this.guardando) return;
    this.guardando = true;
    this.guardandoOrigen = p.id;
    this.guardandoTipo = 'GASTO_BANCARIO';
    this.api.cruzarPartidas(this.idConciliacion, p.id, [], 'GASTO_BANCARIO').subscribe({
      next: res => {
        res.data.forEach((u: any) => this.actualizarLocal(u));
        this.cruzarAbierto = null;
        this.cruzarSeleccion.clear();
        this.guardando = false;
        this.guardandoOrigen = null;
        this.guardandoTipo = null;
        // El agrupado lo crea o actualiza el servidor y no viene en esta respuesta.
        this.refrescarPartidas();
        this.actualizarGastos();
        this.snackBar.open('Marcado como gasto bancario y configuración guardada', 'Cerrar',
          { duration: 3500, panelClass: 'snack-success' });
      },
      error: err => {
        this.guardando = false;
        this.guardandoOrigen = null;
        this.guardandoTipo = null;
        this.snackBar.open(err.error?.message ?? 'Error al marcar gasto bancario', 'Cerrar', { duration: 4000 });
      }
    });
  }

  confirmarCruce(origen: any): void {
    if (this.guardando || this.cruzarSeleccion.size === 0) return;
    this.guardando = true;
    this.guardandoOrigen = origen.id;
    this.guardandoTipo = 'CRUZAR';
    const idsDestino = Array.from(this.cruzarSeleccion);
    this.api.cruzarPartidas(this.idConciliacion, origen.id, idsDestino, 'CRUZAR').subscribe({
      next: res => {
        res.data.forEach((u: any) => this.actualizarLocal(u));
        this.cruzarAbierto = null;
        this.cruzarSeleccion.clear();
        this.guardando = false;
        this.guardandoOrigen = null;
        this.guardandoTipo = null;
        const esCompleto = this.diferenciaCruce(origen) === 0;
        const msg = esCompleto ? 'Partidas cruzadas correctamente' : 'Cruce incompleto guardado — la diferencia queda pendiente';
        this.snackBar.open(msg, 'Cerrar', { duration: 3500, panelClass: 'snack-success' });
      },
      error: err => {
        this.guardando = false;
        this.guardandoOrigen = null;
        this.guardandoTipo = null;
        this.snackBar.open(err.error?.message ?? 'Error al cruzar partidas', 'Cerrar', { duration: 4000 });
      }
    });
  }

  private actualizarLocal(updated: any): void {
    const p = this.partidas.find(x => x.id === updated.id);
    if (p) {
      p.estado = updated.estado;
      p.justificacion = updated.justificacion;
      p.periodoArrastre = updated.periodoArrastre;
    } else {
      // Partida nueva que no existía localmente -- p.ej. el "resto" de un cruce
      // incompleto, que el backend crea y devuelve en la misma respuesta.
      this.partidas.push(updated);
    }
  }

  // ── Próximo mes ──────────────────────────────────────────────────────────

  getArrastrarForm(id: number): FormGroup {
    if (!this.arrastrarForms[id]) {
      this.arrastrarForms[id] = this.fb.group({
        periodoDestino: [this.siguienteMes(), [
          Validators.required,
          Validators.pattern(/^\d{4}-(0[1-9]|1[0-2])$/)
        ]]
      });
    }
    return this.arrastrarForms[id];
  }

  arrastrar(partida: any): void {
    const form = this.arrastrarForms[partida.id];
    if (form.invalid) { form.markAllAsTouched(); return; }
    this.saving[partida.id] = true;
    const periodoDestino = form.value.periodoDestino;
    this.api.arrastrarPartida(this.idConciliacion, partida.id, periodoDestino).subscribe({
      next: () => {
        partida.estado = 'ARRASTRADA';
        partida.periodoArrastre = periodoDestino;
        this.mostrandoProximo[partida.id] = false;
        this.saving[partida.id] = false;
        this.snackBar.open(`Marcado para el período ${periodoDestino}`, 'Cerrar',
          { duration: 3000, panelClass: 'snack-success' });
      },
      error: err => {
        this.saving[partida.id] = false;
        this.snackBar.open(err.error?.message ?? 'Error al arrastrar partida', 'Cerrar', { duration: 3000 });
      }
    });
  }

  // ── Helpers ──────────────────────────────────────────────────────────────

  /**
   * Mes siguiente al PERÍODO DE LA CONCILIACIÓN, no a la fecha real de hoy -- si el
   * usuario está conciliando julio en agosto (o en cualquier otro momento posterior),
   * "próximo mes" debe proponer agosto (el mes después de julio), no el mes después de
   * la fecha en que efectivamente hace clic.
   */
  siguienteMes(): string {
    if (this.periodoConciliacion && /^\d{4}-\d{2}$/.test(this.periodoConciliacion)) {
      const [anioStr, mesStr] = this.periodoConciliacion.split('-');
      let anio = parseInt(anioStr, 10);
      let mes = parseInt(mesStr, 10) + 1;
      if (mes > 12) { mes = 1; anio += 1; }
      return `${anio}-${String(mes).padStart(2, '0')}`;
    }
    // Fallback si por algún motivo no se pudo cargar el período de la conciliación.
    const d = new Date();
    d.setMonth(d.getMonth() + 1);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  }

  getEstadoLabel(p: any): string {
    if (this.esIncompleto(p)) return 'Cruce incompleto';
    return ({ PENDIENTE: 'Pendiente', ARRASTRADA: 'Próximo mes' } as any)[p.estado] ?? p.estado;
  }

  getDiferenciaIncompleto(p: any): number {
    if (!p.justificacion) return 0;
    const match = p.justificacion.match(/diferencia:([+-]?[\d.]+)/);
    return match ? parseFloat(match[1]) : 0;
  }

  getPendientes(): number  { return this.partidas.filter(p => p.estado === 'PENDIENTE').length; }
  getIncompletos(): number { return this.partidas.filter(p => this.esIncompleto(p)).length; }
  getArrastradas(): number { return this.partidas.filter(p => p.estado === 'ARRASTRADA').length; }

  // ── Reporte de pendientes en PDF ─────────────────────────────────────────────

  /**
   * Abre el diálogo de filtros. Valida ANTES de abrirlo que la conciliación tenga banco y
   * período cargados (los necesita el título/nombre del PDF) -- así el usuario no llena el
   * diálogo para terminar en un error. Si cancela, afterClosed() emite undefined y no se
   * genera nada.
   */
  abrirReporte(): void {
    if (!this.conciliacion?.nombreBanco || !this.conciliacion?.periodo) {
      this.snackBar.open('No se pudo generar el reporte: falta el banco o el período de la conciliación', 'Cerrar', { duration: 4000 });
      return;
    }

    const dialogRef = this.dialog.open(ReportePendientesDialogComponent, { width: '380px' });
    dialogRef.afterClosed().subscribe(filtros => {
      if (filtros) this.generarReporte(filtros);
    });
  }

  /**
   * El diálogo solo captura los filtros; armar el arreglo filtrado y generar el PDF ocurre
   * aquí, después de cerrado -- así ambos pasos quedan testeables por separado (ver
   * reporte-pendientes.util.ts y reporte-pendientes-pdf.ts). El spinner "generando" se
   * muestra en el botón "Generar reporte" de la página, no en uno del diálogo -- el
   * diálogo ya se cerró para cuando arranca el trabajo async.
   *
   * Las partidas del período actual reusan partidasVisibles() (mismo criterio que ya
   * define "pendiente visible" en esta pantalla). Las históricas se piden frescas al
   * backend en vez de reusar partidasHistoricas -- ese arreglo se carga en paralelo en
   * cargar() y podría no haber llegado todavía cuando el usuario abre el diálogo
   * (loading=false no espera a listarPartidasHistoricas), así que confiar en el caché en
   * memoria del componente sería una condición de carrera.
   */
  generarReporte(filtros: FiltrosReportePendientes): void {
    if (this.generandoReporte) return;
    this.generandoReporte = true;

    const historicas$ = filtros.incluirHistoricas
      ? this.api.listarPartidasHistoricas(this.idConciliacion)
      : of({ success: true, message: '', timestamp: '', data: [] as Partida[] });

    historicas$.subscribe({
      next: res => {
        this.generandoReporte = false;
        try {
          const filtradas = filtrarPartidasParaReporte(this.partidasVisibles(), res.data, filtros);
          generarPdfPendientes(this.conciliacion!, filtradas);
        } catch (e: any) {
          this.snackBar.open(e?.message ?? 'No se pudo generar el reporte', 'Cerrar', { duration: 4000 });
        }
      },
      error: () => {
        this.generandoReporte = false;
        this.snackBar.open('Error al cargar los pendientes de meses anteriores', 'Cerrar', { duration: 4000 });
      }
    });
  }
}
