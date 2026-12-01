import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';
import { AsistenteComponent } from './asistente.component';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { PropuestaAgente } from '../../core/models';

describe('AsistenteComponent', () => {
  let fixture: ComponentFixture<AsistenteComponent>;
  let component: AsistenteComponent;
  let api: jasmine.SpyObj<ApiService>;
  let auth: jasmine.SpyObj<AuthService>;

  const propuesta: PropuestaAgente = {
    id: 4, idConciliacion: 10, tipo: 'CRUZAR', resumen: '#1 Banco ficticio', estado: 'PENDIENTE', version: 1
  };
  const ok = <T>(data: T, message = 'OK') => of({ success: true, data, message, timestamp: '' });

  beforeEach(async () => {
    api = jasmine.createSpyObj('ApiService',
      ['listarConciliaciones', 'enviarMensajeAgente', 'listarPropuestasAgente', 'decidirPropuestaAgente']);
    auth = jasmine.createSpyObj('AuthService', ['hasRole']);
    auth.hasRole.and.returnValue(true);
    api.listarConciliaciones.and.returnValue(ok([]));
    api.listarPropuestasAgente.and.returnValue(ok([]));
    api.enviarMensajeAgente.and.returnValue(ok({
      texto: 'Guardé la propuesta', error: false, repetido: false, propuestas: [propuesta], herramientas: []
    }));

    await TestBed.configureTestingModule({
      imports: [AsistenteComponent, NoopAnimationsModule, RouterTestingModule],
      providers: [{ provide: ApiService, useValue: api }, { provide: AuthService, useValue: auth }]
    }).compileComponents();
    fixture = TestBed.createComponent(AsistenteComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('muestra la respuesta y la propuesta con botones de confirmación', () => {
    component.enviar('Proponme un cruce');
    fixture.detectChanges();

    expect(component.mensajes.map(m => m.rol)).toEqual(['usuario', 'asistente']);
    expect(fixture.nativeElement.textContent).toContain('Confirmar');
    expect(api.decidirPropuestaAgente).not.toHaveBeenCalled();
  });

  it('sin permiso para decidir no muestra los botones', () => {
    auth.hasRole.and.returnValue(false);
    component.enviar('Proponme un cruce');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('Rechazar');
  });

  it('no envía mensajes vacíos', () => {
    component.enviar('   ');

    expect(api.enviarMensajeAgente).not.toHaveBeenCalled();
  });

  it('reintentar usa el mismo identificador de mensaje', () => {
    api.enviarMensajeAgente.and.returnValue(throwError(() => ({})));
    component.enviar('resumen');
    component.reintentar();

    const [primero, segundo] = api.enviarMensajeAgente.calls.allArgs().map(a => a[0].idMensaje);
    expect(primero).toBe(segundo);
  });

  it('confirma con la versión mostrada y actualiza el estado', () => {
    api.decidirPropuestaAgente.and.returnValue(ok<PropuestaAgente>({ ...propuesta, estado: 'APLICADA', version: 2 }));
    component.propuestas = [propuesta];

    component.decidir(propuesta, 'confirmar');

    expect(api.decidirPropuestaAgente).toHaveBeenCalledWith(4, 'confirmar', 1);
    expect(component.propuestas[0].estado).toBe('APLICADA');
  });

  it('al cambiar de conciliación empieza otra conversación', () => {
    component.enviar('resumen');
    component.elegir('10');

    expect(component.mensajes).toEqual([]);
    expect(api.listarPropuestasAgente).toHaveBeenCalledWith(10);
  });
});
