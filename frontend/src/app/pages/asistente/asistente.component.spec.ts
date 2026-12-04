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
      ['listarConciliaciones', 'enviarMensajeAgente', 'listarPropuestasAgente', 'decidirPropuestaAgente',
        'cargarArchivoChat', 'confirmarArchivoChat', 'descartarArchivoChat', 'descargarPdfPendientes',
        'estadoTelegram', 'codigoTelegram', 'desvincularTelegram']);
    auth = jasmine.createSpyObj('AuthService', ['hasPermiso', 'hasAnyPermiso', 'getToken']);
    auth.getToken.and.returnValue('tok');
    auth.hasPermiso.and.returnValue(true); auth.hasAnyPermiso.and.returnValue(true);
    api.listarConciliaciones.and.returnValue(ok([]));
    api.listarPropuestasAgente.and.returnValue(ok([]));
    api.estadoTelegram.and.returnValue(ok({ disponible: true, vinculado: false }));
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

  it('al salir y volver conserva la conversación de la sesión', () => {
    component.enviar('Proponme un cruce');
    component.ngOnDestroy();

    const otra = TestBed.createComponent(AsistenteComponent);
    otra.detectChanges();

    expect(otra.componentInstance.mensajes.map(m => m.rol)).toEqual(['usuario', 'asistente']);
  });

  it('otra sesión no ve la conversación anterior', () => {
    component.enviar('Proponme un cruce');
    component.ngOnDestroy();
    auth.getToken.and.returnValue('otro-token');

    const otra = TestBed.createComponent(AsistenteComponent);
    otra.detectChanges();

    expect(otra.componentInstance.mensajes.length).toBe(0);
  });

  it('sin permiso para decidir no muestra los botones', () => {
    auth.hasPermiso.and.returnValue(false); auth.hasAnyPermiso.and.returnValue(false);
    component.enviar('Proponme un cruce');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('Rechazar');
  });

  it('muestra el código personal para vincular Telegram', () => {
    api.codigoTelegram.and.returnValue(ok({ codigo: 'ABCDEFGH23', enlace: 'https://t.me/bot', minutos: 10 }));

    component.vincularTelegram();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('ABCDEFGH23');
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

  it('carga el archivo solo cuando se dice cuál es y hay conciliación', () => {
    api.cargarArchivoChat.and.returnValue(ok({ estado: 'REQUIERE_CONFIRMACION', texto: 'Revise', token: 'abc' }));
    const archivo = new File(['x'], 'extracto.pdf');
    component.adjuntar(archivo);
    component.subir('EXTRACTO');
    expect(api.cargarArchivoChat).not.toHaveBeenCalled();

    component.elegir('10');
    component.subir('EXTRACTO');
    fixture.detectChanges();

    expect(api.cargarArchivoChat).toHaveBeenCalledWith(10, 'EXTRACTO', archivo);
    expect(component.porConfirmar).toBe('abc');
    expect(fixture.nativeElement.textContent).toContain('Confirmar carga');
    expect(api.confirmarArchivoChat).not.toHaveBeenCalled();
  });

  it('confirma la lectura una sola vez', () => {
    api.confirmarArchivoChat.and.returnValue(ok({ estado: 'CARGADO', texto: 'Cargado', token: null }));
    component.porConfirmar = 'abc';

    component.confirmarCarga();
    component.confirmarCarga();

    expect(api.confirmarArchivoChat).toHaveBeenCalledOnceWith('abc');
    expect(component.porConfirmar).toBeNull();
  });

  it('ofrece el PDF que entrega el asistente', () => {
    const adjunto = {
      tipo: 'PDF_PENDIENTES' as const, idConciliacion: 10, nombre: 'reporte.pdf',
      filtros: { origen: null, tipoMovimiento: null, incluirAnteriores: false }
    };
    api.enviarMensajeAgente.and.returnValue(ok({
      texto: 'Aquí está', error: false, repetido: false, propuestas: [], herramientas: [], adjuntos: [adjunto]
    }));

    component.enviar('pdf');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('reporte.pdf');
  });

  it('al confirmar una conciliación nueva queda elegida sin borrar la conversación', () => {
    const creacion: PropuestaAgente = {
      id: 5, idConciliacion: null, tipo: 'CREAR_CONCILIACION', resumen: 'Crear', estado: 'PENDIENTE', version: 1
    };
    api.decidirPropuestaAgente.and.returnValue(
      ok<PropuestaAgente>({ ...creacion, idConciliacion: 11, estado: 'APLICADA', version: 2 }));
    component.mensajes = [{ rol: 'usuario', texto: 'crea' }];

    component.decidir(creacion, 'confirmar');

    expect(component.idConciliacion).toBe(11);
    expect(component.mensajes.length).toBe(2);
  });
});
