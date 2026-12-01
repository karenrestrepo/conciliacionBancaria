import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuthService } from './auth.service';
import { ApiResponse, Banco, Cuenta, TipoCuenta, Conciliacion, Sugerencia, JobStatus, ResumenCargaAuxiliar, MetricasResumen, ConfiguracionExtracto, ConfiguracionExtractoDetalle, PruebaConfiguracionResultado, GastoBancario, MovimientoAgrupado, UsuarioResponse, UsuarioCreateRequest, UsuarioUpdateRequest, Permiso, RolUsuario, LecturaExtracto, ResultadoLectura, ResultadoAuxiliar, PropuestaAgente, RespuestaAgente, SolicitudAgente, AdjuntoAgente, ResultadoArchivoChat, EstadoTelegram, CodigoTelegram
} from './models';

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly API = 'http://localhost:8080/api/v1';

  constructor(private http: HttpClient, private auth: AuthService) {}

  private headers(): HttpHeaders {
    return new HttpHeaders({ Authorization: `Bearer ${this.auth.getToken()}` });
  }

  // Conciliaciones
  listarConciliaciones(): Observable<ApiResponse<Conciliacion[]>> {
    return this.http.get<ApiResponse<Conciliacion[]>>(
      `${this.API}/conciliaciones`, { headers: this.headers() });
  }

  crearConciliacion(periodo: string, idCuenta: number): Observable<ApiResponse<Conciliacion>> {
    return this.http.post<ApiResponse<Conciliacion>>(
      `${this.API}/conciliaciones`, { periodo, idCuenta }, { headers: this.headers() });
  }

  // Asistente
  enviarMensajeAgente(solicitud: SolicitudAgente): Observable<ApiResponse<RespuestaAgente>> {
    return this.http.post<ApiResponse<RespuestaAgente>>(
      `${this.API}/agente/mensajes`, solicitud, { headers: this.headers() });
  }

  listarPropuestasAgente(idConciliacion: number): Observable<ApiResponse<PropuestaAgente[]>> {
    return this.http.get<ApiResponse<PropuestaAgente[]>>(
      `${this.API}/agente/conciliaciones/${idConciliacion}/propuestas`, { headers: this.headers() });
  }

  decidirPropuestaAgente(id: number, decision: 'confirmar' | 'rechazar', version: number): Observable<ApiResponse<PropuestaAgente>> {
    return this.http.post<ApiResponse<PropuestaAgente>>(
      `${this.API}/agente/propuestas/${id}/${decision}`, { version }, { headers: this.headers() });
  }

  cargarArchivoChat(idConciliacion: number, tipo: 'EXTRACTO' | 'AUXILIAR', archivo: File):
      Observable<ApiResponse<ResultadoArchivoChat>> {
    const datos = new FormData();
    datos.append('tipo', tipo);
    datos.append('archivo', archivo);
    // Sin Content-Type: el navegador pone el de formulario con su separador.
    return this.http.post<ApiResponse<ResultadoArchivoChat>>(
      `${this.API}/agente/conciliaciones/${idConciliacion}/archivos`, datos,
      { headers: this.headers().delete('Content-Type') });
  }

  confirmarArchivoChat(token: string): Observable<ApiResponse<ResultadoArchivoChat>> {
    return this.http.post<ApiResponse<ResultadoArchivoChat>>(
      `${this.API}/agente/archivos/${token}/confirmar`, {}, { headers: this.headers() });
  }

  descartarArchivoChat(token: string): Observable<ApiResponse<string>> {
    return this.http.post<ApiResponse<string>>(
      `${this.API}/agente/archivos/${token}/descartar`, {}, { headers: this.headers() });
  }

  descargarPdfPendientes(adjunto: AdjuntoAgente): Observable<Blob> {
    const filtros = adjunto.filtros;
    let params = new HttpParams().set('incluirAnteriores', String(filtros.incluirAnteriores));
    if (filtros.origen) params = params.set('origen', filtros.origen);
    if (filtros.tipoMovimiento) params = params.set('tipoMovimiento', filtros.tipoMovimiento);
    return this.http.get(`${this.API}/agente/conciliaciones/${adjunto.idConciliacion}/pendientes.pdf`,
      { headers: this.headers(), params, responseType: 'blob' });
  }

  estadoTelegram(): Observable<ApiResponse<EstadoTelegram>> {
    return this.http.get<ApiResponse<EstadoTelegram>>(
      `${this.API}/agente/telegram`, { headers: this.headers() });
  }

  codigoTelegram(): Observable<ApiResponse<CodigoTelegram>> {
    return this.http.post<ApiResponse<CodigoTelegram>>(
      `${this.API}/agente/telegram/codigo`, {}, { headers: this.headers() });
  }

  desvincularTelegram(): Observable<ApiResponse<EstadoTelegram>> {
    return this.http.delete<ApiResponse<EstadoTelegram>>(
      `${this.API}/agente/telegram`, { headers: this.headers() });
  }

  // Bancos
  listarBancos(): Observable<ApiResponse<Banco[]>> {
    return this.http.get<ApiResponse<Banco[]>>(
      `${this.API}/bancos`, { headers: this.headers() });
  }

  crearBanco(nombre: string, codigo: string): Observable<ApiResponse<Banco>> {
    return this.http.post<ApiResponse<Banco>>(
      `${this.API}/bancos`, { nombre, codigo }, { headers: this.headers() });
  }

  eliminarBanco(id: number): Observable<ApiResponse<void>> {
    return this.http.delete<ApiResponse<void>>(
      `${this.API}/bancos/${id}`, { headers: this.headers() });
  }

  // Cuentas
  listarCuentasPorBanco(idBanco: number): Observable<ApiResponse<Cuenta[]>> {
    return this.http.get<ApiResponse<Cuenta[]>>(
      `${this.API}/bancos/${idBanco}/cuentas`, { headers: this.headers() });
  }

  listarTodasCuentas(): Observable<ApiResponse<Cuenta[]>> {
    return this.http.get<ApiResponse<Cuenta[]>>(
      `${this.API}/cuentas`, { headers: this.headers() });
  }

  crearCuenta(idBanco: number, numeroCuenta: string, tipo: TipoCuenta, descripcion: string, auxiliarConjunto: boolean = false): Observable<ApiResponse<Cuenta>> {
    return this.http.post<ApiResponse<Cuenta>>(
      `${this.API}/bancos/${idBanco}/cuentas`,
      { numeroCuenta, tipo, descripcion, auxiliarConjunto },
      { headers: this.headers() });
  }

  cambiarEstadoCuenta(id: number, activo: boolean): Observable<ApiResponse<Cuenta>> {
    return this.http.patch<ApiResponse<Cuenta>>(
      `${this.API}/cuentas/${id}/estado?activo=${activo}`, {}, { headers: this.headers() });
  }

  eliminarCuenta(id: number): Observable<ApiResponse<void>> {
    return this.http.delete<ApiResponse<void>>(
      `${this.API}/cuentas/${id}`, { headers: this.headers() });
  }

  obtenerConciliacion(id: number): Observable<ApiResponse<Conciliacion>> {
    return this.http.get<ApiResponse<Conciliacion>>(
      `${this.API}/conciliaciones/${id}`, { headers: this.headers() });
  }

  cargarExtracto(id: number, archivo: File): Observable<ApiResponse<string>> {
    const form = new FormData();
    form.append('archivo', archivo);
    return this.http.post<ApiResponse<string>>(
      `${this.API}/conciliaciones/${id}/extracto`, form, { headers: new HttpHeaders({ Authorization: `Bearer ${this.auth.getToken()}` }) });
  }

  /** La IA lee el PDF; si el backend puede verificarlo, lo guarda y lanza el motor. */
  procesarExtractoIa(id: number, archivo: File): Observable<ApiResponse<ResultadoLectura>> {
    const form = new FormData();
    form.append('archivo', archivo);
    return this.http.post<ApiResponse<ResultadoLectura>>(
      `${this.API}/conciliaciones/${id}/extracto-ia/procesar`, form, { headers: this.headers() });
  }

  /** Guarda una lectura aprobada por el usuario y devuelve el id del job del motor. */
  confirmarExtractoIa(id: number, lectura: LecturaExtracto, aceptaSinCuadre: boolean): Observable<ApiResponse<string>> {
    return this.http.post<ApiResponse<string>>(
      `${this.API}/conciliaciones/${id}/extracto-ia/confirmar?aceptaSinCuadre=${aceptaSinCuadre}`,
      lectura, { headers: this.headers() });
  }

  cargarAuxiliar(id: number, archivo: File): Observable<ApiResponse<ResumenCargaAuxiliar>> {
    const form = new FormData();
    form.append('archivo', archivo);
    return this.http.post<ApiResponse<ResumenCargaAuxiliar>>(
      `${this.API}/conciliaciones/${id}/auxiliar`, form, { headers: new HttpHeaders({ Authorization: `Bearer ${this.auth.getToken()}` }) });
  }

  /** La IA interpreta el auxiliar; si el backend puede verificarlo, lo carga. */
  procesarAuxiliarIa(id: number, archivo: File): Observable<ApiResponse<ResultadoAuxiliar>> {
    const form = new FormData();
    form.append('archivo', archivo);
    return this.http.post<ApiResponse<ResultadoAuxiliar>>(
      `${this.API}/conciliaciones/${id}/auxiliar-ia/procesar`, form,
      { headers: new HttpHeaders({ Authorization: `Bearer ${this.auth.getToken()}` }) });
  }

  /** Carga un auxiliar que el usuario aprobó, sin volver a usar la IA. */
  confirmarAuxiliarIa(id: number, archivo: File, mapeo: unknown, lectura: unknown): Observable<ApiResponse<ResumenCargaAuxiliar>> {
    const form = new FormData();
    form.append('archivo', archivo);
    if (mapeo) form.append('mapeo', JSON.stringify(mapeo));
    if (lectura) form.append('lectura', JSON.stringify(lectura));
    return this.http.post<ApiResponse<ResumenCargaAuxiliar>>(
      `${this.API}/conciliaciones/${id}/auxiliar-ia/confirmar`, form,
      { headers: new HttpHeaders({ Authorization: `Bearer ${this.auth.getToken()}` }) });
  }

  jobStatus(jobId: string): Observable<ApiResponse<JobStatus>> {
    return this.http.get<ApiResponse<JobStatus>>(
      `${this.API}/conciliaciones/jobs/${jobId}/status`, { headers: this.headers() });
  }

  cruzarPartidas(id: number, idOrigen: number, idsDestino: number[], tipo: string): Observable<ApiResponse<any[]>> {
    return this.http.post<ApiResponse<any[]>>(
      `${this.API}/conciliaciones/${id}/partidas/cruzar`, { idOrigen, idsDestino, tipo }, { headers: this.headers() });
  }

  reprocesarMotor(id: number): Observable<ApiResponse<string>> {
    return this.http.post<ApiResponse<string>>(
      `${this.API}/conciliaciones/${id}/reprocesar`, {}, { headers: this.headers() });
  }

  pasarARevision(id: number): Observable<ApiResponse<Conciliacion>> {
    return this.http.post<ApiResponse<Conciliacion>>(
      `${this.API}/conciliaciones/${id}/revision`, {}, { headers: this.headers() });
  }

  cerrarConciliacion(id: number): Observable<ApiResponse<Conciliacion>> {
    return this.http.post<ApiResponse<Conciliacion>>(
      `${this.API}/conciliaciones/${id}/cerrar`, {}, { headers: this.headers() });
  }

  anularConciliacion(id: number, motivo: string): Observable<ApiResponse<Conciliacion>> {
    return this.http.post<ApiResponse<Conciliacion>>(
      `${this.API}/conciliaciones/${id}/anular`, { motivo }, { headers: this.headers() });
  }

  listarPartidas(id: number): Observable<ApiResponse<any[]>> {
    return this.http.get<ApiResponse<any[]>>(
      `${this.API}/conciliaciones/${id}/partidas`, { headers: this.headers() });
  }

  justificarPartida(idConciliacion: number, idPartida: number, justificacion: string, fecha: string): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(
      `${this.API}/conciliaciones/${idConciliacion}/partidas/${idPartida}/justificar`,
      { justificacion, fecha }, { headers: this.headers() });
  }

  arrastrarPartida(idConciliacion: number, idPartida: number, periodoDestino: string): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(
      `${this.API}/conciliaciones/${idConciliacion}/partidas/${idPartida}/arrastrar`,
      { periodoDestino }, { headers: this.headers() });
  }

  listarPartidasHistoricas(idConciliacion: number): Observable<ApiResponse<any[]>> {
    return this.http.get<ApiResponse<any[]>>(
      `${this.API}/conciliaciones/${idConciliacion}/partidas-historicas`, { headers: this.headers() });
  }

  // Sugerencias
  obtenerSugerencias(id: number): Observable<ApiResponse<Sugerencia[]>> {
    return this.http.get<ApiResponse<Sugerencia[]>>(
      `${this.API}/conciliaciones/${id}/sugerencias`, { headers: this.headers() });
  }

  aceptarSugerencia(idConciliacion: number, idSugerencia: number): Observable<ApiResponse<Sugerencia>> {
    return this.http.post<ApiResponse<Sugerencia>>(
      `${this.API}/conciliaciones/${idConciliacion}/sugerencias/${idSugerencia}/aceptar`,
      {}, { headers: this.headers() });
  }

  aceptarSugerenciasLote(idConciliacion: number, ids: number[]): Observable<ApiResponse<Sugerencia[]>> {
    return this.http.post<ApiResponse<Sugerencia[]>>(
      `${this.API}/conciliaciones/${idConciliacion}/sugerencias/aceptar-lote`,
      ids, { headers: this.headers() });
  }

  rechazarSugerencia(idConciliacion: number, idSugerencia: number): Observable<ApiResponse<Sugerencia>> {
    return this.http.post<ApiResponse<Sugerencia>>(
      `${this.API}/conciliaciones/${idConciliacion}/sugerencias/${idSugerencia}/rechazar`,
      {}, { headers: this.headers() });
  }

  listarGastosAgrupadosConciliacion(idConciliacion: number): Observable<ApiResponse<MovimientoAgrupado[]>> {
    return this.http.get<ApiResponse<MovimientoAgrupado[]>>(
      `${this.API}/conciliaciones/${idConciliacion}/gastos-bancarios-agrupados`, { headers: this.headers() });
  }

  // Gastos bancarios (agrupación de cargos recurrentes del extracto)
  listarGastosBancarios(idCuenta: number): Observable<ApiResponse<GastoBancario[]>> {
    return this.http.get<ApiResponse<GastoBancario[]>>(
      `${this.API}/cuentas/${idCuenta}/gastos-bancarios`, { headers: this.headers() });
  }

  agregarGastoBancario(idCuenta: number, descripcion: string): Observable<ApiResponse<GastoBancario>> {
    return this.http.post<ApiResponse<GastoBancario>>(
      `${this.API}/cuentas/${idCuenta}/gastos-bancarios`,
      { descripcion }, { headers: this.headers() });
  }

  eliminarGastoBancario(idCuenta: number, id: number): Observable<ApiResponse<void>> {
    return this.http.delete<ApiResponse<void>>(
      `${this.API}/cuentas/${idCuenta}/gastos-bancarios/${id}`, { headers: this.headers() });
  }

  // Métricas
  obtenerMetricas(): Observable<ApiResponse<MetricasResumen>> {
    return this.http.get<ApiResponse<MetricasResumen>>(
      `${this.API}/metricas/resumen`, { headers: this.headers() });
  }

  // Configuraciones de extracto
  listarConfiguracionesPorBanco(idBanco: number): Observable<ApiResponse<ConfiguracionExtracto[]>> {
    return this.http.get<ApiResponse<ConfiguracionExtracto[]>>(
      `${this.API}/configuraciones-extracto/banco/${idBanco}`, { headers: this.headers() });
  }

  crearConfiguracion(req: any): Observable<ApiResponse<ConfiguracionExtracto>> {
    return this.http.post<ApiResponse<ConfiguracionExtracto>>(
      `${this.API}/configuraciones-extracto`, req, { headers: this.headers() });
  }

  actualizarConfiguracion(id: number, req: any): Observable<ApiResponse<ConfiguracionExtracto>> {
    return this.http.put<ApiResponse<ConfiguracionExtracto>>(
      `${this.API}/configuraciones-extracto/${id}`, req, { headers: this.headers() });
  }

  eliminarConfiguracion(id: number): Observable<ApiResponse<any>> {
    return this.http.delete<ApiResponse<any>>(
      `${this.API}/configuraciones-extracto/${id}`, { headers: this.headers() });
  }

  /** Prueba una configuración (aún no guardada) contra un archivo de muestra: preview + cuadre. */
  probarConfiguracion(archivo: File, detalle: ConfiguracionExtractoDetalle, periodo?: string):
      Observable<ApiResponse<PruebaConfiguracionResultado>> {
    const form = new FormData();
    form.append('archivo', archivo);
    form.append('configuracionDetalle', JSON.stringify(detalle));
    if (periodo) form.append('periodo', periodo);
    return this.http.post<ApiResponse<PruebaConfiguracionResultado>>(
      `${this.API}/configuraciones-extracto/probar`, form, { headers: this.headers() });
  }

  // Usuarios (solo ADMIN)
  listarUsuarios(): Observable<ApiResponse<UsuarioResponse[]>> {
    return this.http.get<ApiResponse<UsuarioResponse[]>>(
      `${this.API}/usuarios`, { headers: this.headers() });
  }

  permisosDefaultsRol(rol: RolUsuario): Observable<ApiResponse<Permiso[]>> {
    return this.http.get<ApiResponse<Permiso[]>>(
      `${this.API}/usuarios/permisos-defaults/${rol}`, { headers: this.headers() });
  }

  crearUsuario(req: UsuarioCreateRequest): Observable<ApiResponse<UsuarioResponse>> {
    return this.http.post<ApiResponse<UsuarioResponse>>(
      `${this.API}/usuarios`, req, { headers: this.headers() });
  }

  actualizarUsuario(id: number, req: UsuarioUpdateRequest): Observable<ApiResponse<UsuarioResponse>> {
    return this.http.put<ApiResponse<UsuarioResponse>>(
      `${this.API}/usuarios/${id}`, req, { headers: this.headers() });
  }
}
