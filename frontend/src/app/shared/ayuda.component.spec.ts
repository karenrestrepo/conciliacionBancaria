import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AyudaComponent, AyudaDetalleDirective } from './ayuda.component';

@Component({
  standalone: true,
  imports: [AyudaComponent, AyudaDetalleDirective],
  template: `
    <app-ayuda id="con">Resumen corto <span ayudaDetalle>Texto largo</span></app-ayuda>
    <app-ayuda id="sin">Solo resumen</app-ayuda>`
})
class HostComponent {}

describe('AyudaComponent', () => {
  it('oculta el detalle hasta que se pide y permite ocultarlo otra vez', () => {
    const f = TestBed.createComponent(HostComponent);
    f.detectChanges();
    const el: HTMLElement = f.nativeElement.querySelector('#con');
    const detalle = el.querySelector('.ayuda-detalle') as HTMLElement;
    const boton = el.querySelector('.ayuda-mas') as HTMLButtonElement;
    expect(detalle.hidden).toBeTrue();
    expect(boton.textContent!.trim()).toBe('Ver detalle');
    boton.click(); f.detectChanges();
    expect(detalle.hidden).toBeFalse();
    expect(boton.getAttribute('aria-expanded')).toBe('true');
    boton.click(); f.detectChanges();
    expect(detalle.hidden).toBeTrue();
  });

  it('sin detalle no muestra el botón', () => {
    const f = TestBed.createComponent(HostComponent);
    f.detectChanges();
    expect(f.nativeElement.querySelector('#sin .ayuda-mas')).toBeNull();
  });
});
