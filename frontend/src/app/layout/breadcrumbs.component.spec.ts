import { migajasDe } from './breadcrumbs.component';

describe('migajasDe', () => {
  it('una página de primer nivel solo muestra su ubicación', () => {
    expect(migajasDe('/dashboard').length).toBe(1);
    expect(migajasDe('/asistente').map(m => m.etiqueta)).toEqual(['Inicio', 'Asistente']);
  });

  it('las pantallas de una conciliación cuelgan de Conciliaciones', () => {
    expect(migajasDe('/sugerencias/12').map(m => m.etiqueta))
      .toEqual(['Inicio', 'Conciliaciones', 'Sugerencias']);
    expect(migajasDe('/partidas/12?x=1').map(m => m.etiqueta))
      .toEqual(['Inicio', 'Conciliaciones', 'Partidas']);
  });

  it('distingue una conciliación nueva de una en curso', () => {
    expect(migajasDe('/nueva-conciliacion').pop()!.etiqueta).toBe('Nueva conciliación');
    expect(migajasDe('/nueva-conciliacion/5').pop()!.etiqueta).toBe('Continuar conciliación');
  });

  it('los bancos y sus cuentas conservan el camino de vuelta', () => {
    const m = migajasDe('/cuentas/3/gastos-bancarios');
    expect(m.map(x => x.etiqueta)).toEqual(['Inicio', 'Bancos', 'Cuentas', 'Gastos bancarios']);
    expect(m[1].ruta).toBe('/bancos');
  });

  it('una ruta desconocida no muestra migas', () => {
    expect(migajasDe('/login')).toEqual([]);
  });
});
