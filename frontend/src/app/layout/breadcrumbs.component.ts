import { Component, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, Router, RouterModule } from '@angular/router';
import { Subscription } from 'rxjs';
import { filter } from 'rxjs/operators';

export interface Migaja {
  etiqueta: string;
  ruta?: string;
}

/** Traduce una URL de la app a la ruta de navegación que ve la persona. */
export function migajasDe(url: string): Migaja[] {
  const limpia = url.split('?')[0].split('#')[0];
  const p = limpia.split('/').filter(s => !!s);
  const inicio: Migaja = { etiqueta: 'Inicio', ruta: '/dashboard' };
  const conciliaciones: Migaja = { etiqueta: 'Conciliaciones', ruta: '/conciliaciones' };
  const bancos: Migaja = { etiqueta: 'Bancos', ruta: '/bancos' };

  switch (p[0]) {
    case 'dashboard': return [inicio];
    case 'conciliaciones': return [inicio, { etiqueta: 'Conciliaciones' }];
    case 'nueva-conciliacion':
      return [inicio, conciliaciones, { etiqueta: p[1] ? 'Continuar conciliación' : 'Nueva conciliación' }];
    case 'sugerencias': return [inicio, conciliaciones, { etiqueta: 'Sugerencias' }];
    case 'partidas': return [inicio, conciliaciones, { etiqueta: 'Partidas' }];
    case 'asistente': return [inicio, { etiqueta: 'Asistente' }];
    case 'bancos':
      return p[2] === 'cuentas'
        ? [inicio, bancos, { etiqueta: 'Cuentas' }]
        : [inicio, { etiqueta: 'Bancos' }];
    case 'cuentas': return [inicio, bancos, { etiqueta: 'Cuentas' }, { etiqueta: 'Gastos bancarios' }];
    case 'configuracion-extracto': return [inicio, { etiqueta: 'Configuración de extractos' }];
    case 'usuarios': return [inicio, { etiqueta: 'Usuarios' }];
    default: return [];
  }
}

@Component({
  selector: 'app-breadcrumbs',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <nav class="migas" aria-label="Ruta de navegación" *ngIf="migajas.length > 1">
      <ng-container *ngFor="let m of migajas; let ultima = last">
        <a *ngIf="m.ruta && !ultima" [routerLink]="m.ruta">{{ m.etiqueta }}</a>
        <span *ngIf="!m.ruta || ultima" class="actual" [attr.aria-current]="ultima ? 'page' : null">{{ m.etiqueta }}</span>
        <span *ngIf="!ultima" class="sep" aria-hidden="true">›</span>
      </ng-container>
    </nav>
  `,
  styles: [`
    .migas {
      display: flex; align-items: center; flex-wrap: wrap; gap: 8px;
      padding: 16px 32px 0; font-size: 13px; color: var(--cb-text-muted);
    }
    .migas a { color: var(--cb-accent); text-decoration: none; }
    .migas a:hover { text-decoration: underline; }
    .migas .actual { color: var(--cb-text); font-weight: 500; }
    .migas .sep { color: var(--cb-text-subtle); }
  `]
})
export class BreadcrumbsComponent implements OnDestroy {
  migajas: Migaja[];
  private sub: Subscription;

  constructor(private router: Router) {
    this.migajas = migajasDe(router.url);
    this.sub = router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe(e => this.migajas = migajasDe(e.urlAfterRedirects));
  }

  ngOnDestroy(): void { this.sub.unsubscribe(); }
}
