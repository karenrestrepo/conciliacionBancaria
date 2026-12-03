export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  email: string;
  rol: string;
  empresaId: number | null;
  nombreEmpresa: string | null;
  permisos: string[];
  expiresIn: number;
}

export type TipoIdentificacion = 'CEDULA' | 'NIT';

export interface VerificarEmpresaRequest {
  tipoIdentificacion: TipoIdentificacion;
  numeroIdentificacion: string;
  digitoVerificacion?: string;
}

export interface RegistroRequest {
  tipoIdentificacion: TipoIdentificacion;
  numeroIdentificacion: string;
  digitoVerificacion?: string;
  nombreEmpresa: string;
  nombreAdmin: string;
  emailAdmin: string;
  passwordAdmin: string;
}

export type RolUsuario = 'AUXILIAR' | 'CONTADOR' | 'FINANZAS' | 'ADMIN';

export type Permiso =
  | 'VER_CONCILIACIONES'
  | 'CREAR_CONCILIACION'
  | 'APROBAR_CONCILIACION'
  | 'CERRAR_CONCILIACION'
  | 'VER_MOVIMIENTOS'
  | 'GESTIONAR_BANCOS'
  | 'GESTIONAR_EXTRACTOS'
  | 'CARGAR_ARCHIVOS'
  | 'GESTIONAR_USUARIOS';

export interface UsuarioResponse {
  id: number;
  nombre: string;
  email: string;
  rol: RolUsuario;
  activo: boolean;
  tsCreacion: string;
  permisos: Permiso[];
}

export interface UsuarioCreateRequest {
  nombre: string;
  email: string;
  password: string;
  rol: RolUsuario;
  permisos: Permiso[];
}

export interface UsuarioUpdateRequest {
  nombre: string;
  email: string;
  password?: string;
  rol: RolUsuario;
  activo: boolean;
  permisos: Permiso[];
}

export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  timestamp: string;
}

export type TipoCuenta = 'CORRIENTE' | 'AHORRO' | 'FIDUCIARIA' | 'TARJETA_CREDITO' | 'OTRA';

export interface Banco {
  id: number;
  nombre: string;
  codigo: string | null;
  activo: boolean;
  tsCreacion: string;
}

export interface Cuenta {
  id: number;
  idBanco: number;
  nombreBanco: string | null;
  numeroCuenta: string;
  tipo: TipoCuenta;
  descripcion: string | null;
  activo: boolean;
  auxiliarConjunto: boolean;
  tsCreacion: string;
}

export interface Conciliacion {
  id: number;
  periodo: string;
  idCuenta: number;
  numeroCuenta: string | null;
  tipoCuenta: string | null;
  idBanco: number | null;
  nombreBanco: string | null;
  estado: 'BORRADOR' | 'EN_REVISION' | 'CERRADA' | 'ANULADA';
  idUsuarioCreador: number;
  idUsuarioAprobador: number | null;
  tsCreacion: string;
  tsCierre: string | null;
  saldoExtracto: number | null;
  saldoAuxiliar: number | null;
  diferenciaSaldo: number | null;
  auxiliarConjunto: boolean | null;
  motivoAnulacion?: string | null;
  tsAnulacion?: string | null;
  extractoCargado?: boolean;
  auxiliarCargado?: boolean;
}

export interface Sugerencia {
  id: number;
  idConciliacion: number;
  confianza: number;
  criterio: string;
  estado: 'PENDIENTE_REVISION' | 'ACEPTADA' | 'RECHAZADA' | 'REASIGNADA';
  idMovBancario: number;
  fechaBancario: string;
  descripcionBancario: string;
  montoBancario: number;
  tipoBancario: string;
  ultimosDigitosTarjeta: string | null;
  idMovContable: number;
  fechaContable: string;
  descripcionContable: string;
  montoContable: number;
  tipoContable: string;
}

export type TipoOrigenPartida = 'BANCARIO' | 'CONTABLE';
export type TipoMovimientoPartida = 'DEBITO' | 'CREDITO';

/** Corresponde a PartidaResponse del backend (GET .../partidas y .../partidas-historicas). */
export interface Partida {
  id: number;
  idConciliacion: number;
  idMovimiento: number;
  tipoOrigen: TipoOrigenPartida;
  estado: string;
  justificacion: string | null;
  fechaJustificacion: string | null;
  periodoArrastre: string | null;
  fechaMovimiento: string | null;
  descripcionMovimiento: string | null;
  montoMovimiento: number | null;
  tipoMovimiento: TipoMovimientoPartida | null;
  ultimosDigitosTarjeta: string | null;
  esHistorica: boolean;
}

export interface JobStatus {
  jobId: string;
  estado: 'PENDING' | 'IN_PROGRESS' | 'COMPLETED' | 'FAILED';
  progreso: number;
  mensajeError: string | null;
}

/** Resultado de recargar el libro auxiliar: nuevos renglones, bajas por anulación, y cuántas de esas requirieron revertir una conciliación. */
export interface ResumenCargaAuxiliar {
  jobId: string | null;
  nuevos: number;
  anulados: number;
  revertidos: number;
}

export type TipoArchivoExtracto = 'CSV' | 'TXT' | 'XLS' | 'XLSX' | 'PDF';

/** Layout estructural del extracto — determina qué estrategia de parseo usa el motor genérico. */
export type TipoOrigenExtracto = 'DELIMITADO' | 'ANCHO_FIJO' | 'EXCEL';

/** Convención de signo para un extracto de ancho fijo. */
export type ConvencionSigno = 'SUFIJO' | 'PREFIJO' | 'COLUMNAS_SEPARADAS' | 'COLUMNA_TIPO';

/** Campo lógico que puede ocupar una columna de ancho fijo. */
export type CampoAnchoFijo =
  'dia' | 'mes' | 'anio' | 'fecha' | 'descripcion' | 'monto' | 'debito' | 'credito' | 'signo' | 'tipo';

/** Una columna definida por posición de caracter (1-based, inclusive) — sin regex. */
export interface ColumnaPosicion {
  campo: CampoAnchoFijo;
  inicio: number;
  fin: number;
}

export interface ConfigDelimitado {
  separador?: string;
  filasASaltar?: number;
  columnaFecha?: number;
  formatoFecha?: string;
  columnaDescripcion?: number;
  columnaReferencia?: number;
  columnaMonto?: number;
  columnaDebito?: number;
  columnaCredito?: number;
  columnaTipoMovimiento?: number;
  debitoYCreditoSeparados?: boolean;
}

export interface ConfigExcel {
  numeroHoja?: number;
  filasASaltar?: number;
  columnaFecha?: number;
  formatoFecha?: string;
  columnaDescripcion?: number;
  columnaReferencia?: number;
  columnaMonto?: number;
  columnaDebito?: number;
  columnaCredito?: number;
  debitoYCreditoSeparados?: boolean;
}

export interface ConfigAnchoFijo {
  columnas: ColumnaPosicion[];
  convencionSigno: ConvencionSigno;
  formatoFecha?: string;
  /** Invierte DEBITO/CREDITO (tarjetas de crédito: "+" es cargo, "-" es pago). No aplica a columnas separadas. */
  invertir?: boolean;
}

export interface ReglaContinuacion {
  habilitada: boolean;
  campoAncla?: string;
  campoDestino?: string;
}

export interface ReglaCuadre {
  habilitada: boolean;
  etiquetaSaldoAnterior?: string;
  etiquetaCreditos?: string;
  etiquetaDebitos?: string;
  etiquetaSaldoFinal?: string;
  tolerancia?: number;
}

/** Schema tipado único de configuración de extracto — el mismo objeto para editar en el wizard y para probar/guardar. */
export interface ConfiguracionExtractoDetalle {
  tipoOrigen: TipoOrigenExtracto | null;
  encoding?: string;
  factorMonto?: number;
  separadorMiles?: string;
  separadorDecimales?: string;
  delimitado?: ConfigDelimitado;
  anchoFijo?: ConfigAnchoFijo;
  excel?: ConfigExcel;
  continuacion?: ReglaContinuacion;
  cuadre?: ReglaCuadre;
}

export interface ResultadoCuadre {
  habilitada: boolean;
  saldoAnterior?: number;
  creditos?: number;
  debitos?: number;
  saldoFinal?: number;
  saldoCalculado?: number;
  diferencia?: number;
  cuadra: boolean;
  advertencias: string[];
}

export interface MovimientoPreview {
  fecha: string;
  descripcion: string;
  monto: number;
  tipo: string;
}

export interface PruebaConfiguracionResultado {
  movimientos: MovimientoPreview[];
  totalMovimientos: number;
  cuadre: ResultadoCuadre;
  advertencias: string[];
}

export interface ConfiguracionExtracto {
  id: number;
  idBanco: number;
  nombreBanco: string | null;
  nombre: string;
  tipoArchivo: TipoArchivoExtracto;
  aplicaParaTodasLasCuentas: boolean;
  idsCuentas: number[];
  configuracionDetalle: string | null;
  activo: boolean;
  fechaCreacion: string;
  fechaModificacion: string | null;
}

export interface MovimientoAgrupado {
  id: number;
  descripcion: string;
  monto: number;
  fecha: string;
  tipo: string;
}

export interface GrupoGastoBancario {
  descripcion: string;
  count: number;
  total: number;
  tipo: string;
  movimientos: MovimientoAgrupado[];
}

export interface GastoBancario {
  id: number;
  idCuenta: number;
  descripcion: string;
  activo: boolean;
  fechaCreacion: string;
}

export interface MetricasResumen {
  totalConciliaciones: number;
  enBorrador: number;
  enRevision: number;
  cerradas: number;
  totalMovimientosBancarios: number;
  totalMovimientosContables: number;
  totalSugerencias: number;
  sugerenciasAceptadas: number;
  sugerenciasRechazadas: number;
  sugerenciasPendientes: number;
  diferenciaPromedio: number;
}

// Lectura de extractos PDF con IA
export interface MovimientoLeido {
  fecha: string;
  descripcion: string;
  monto: number;
  tipo: string;
}

export interface LecturaExtracto {
  tipoProducto: 'CUENTA' | 'TARJETA_CREDITO';
  ultimosDigitosTarjeta: string | null;
  nombreBanco?: string | null;
  numeroCuenta?: string | null;
  saldoAnterior: number | null;
  saldoFinal: number | null;
  totalCreditos: number | null;
  totalDebitos: number | null;
  movimientos: MovimientoLeido[];
}

export interface RevisionLectura {
  lectura: LecturaExtracto;
  sumaCreditos: number | null;
  sumaDebitos: number | null;
  saldoCalculado: number | null;
  diferencia: number | null;
  estadoCuadre: 'CUADRA' | 'NO_CUADRA' | 'NO_VERIFICABLE';
  errores: string[];
  advertencias: string[];
}

export interface ResultadoLectura {
  estado: 'CARGADO' | 'REQUIERE_CONFIRMACION' | 'RECHAZADO';
  mensaje: string;
  revision: RevisionLectura;
  jobId: string | null;
}

export interface RevisionAuxiliar {
  /** Columnas identificadas por la IA (solo archivos en tabla); se devuelve al confirmar. */
  mapeo: unknown;
  /** Tal como se guardan: el débito contable llega como CREDITO. */
  movimientos: MovimientoLeido[];
  sumaDebitos: number | null;
  sumaCreditos: number | null;
  totalDebitosArchivo: number | null;
  totalCreditosArchivo: number | null;
  saldoInicial: number | null;
  saldoFinal: number | null;
  estadoCuadre: 'CUADRA' | 'NO_CUADRA' | 'NO_VERIFICABLE';
  errores: string[];
  advertencias: string[];
}

export interface ResultadoAuxiliar {
  estado: 'CARGADO' | 'REQUIERE_CONFIRMACION' | 'RECHAZADO';
  mensaje: string;
  revision: RevisionAuxiliar;
  /** Solo en documentos (PDF, foto, texto): se devuelve al confirmar para no leerlos otra vez. */
  lectura: unknown;
  resumen: ResumenCargaAuxiliar | null;
}

export interface PropuestaAgente {
  id: number;
  /** Vacío en una conciliación por crear, hasta que se confirma. */
  idConciliacion: number | null;
  tipo: 'CRUZAR' | 'GASTO_BANCARIO' | 'PROXIMO_MES' | 'CREAR_CONCILIACION';
  periodoDestino?: string | null;
  explicacion?: string;
  resumen: string;
  diferencia?: number | null;
  estado: 'PENDIENTE' | 'APLICADA' | 'RECHAZADA' | 'OBSOLETA';
  version: number;
}

export interface EstadoTelegram {
  disponible: boolean;
  vinculado: boolean;
}

export interface CodigoTelegram {
  codigo: string;
  enlace: string;
  minutos: number;
}

export interface AdjuntoAgente {
  tipo: 'PDF_PENDIENTES';
  idConciliacion: number;
  nombre: string;
  filtros: { origen: string | null; tipoMovimiento: string | null; incluirAnteriores: boolean };
}

export interface ResultadoArchivoChat {
  estado: 'CARGADO' | 'REQUIERE_CONFIRMACION' | 'RECHAZADO';
  texto: string;
  /** Solo cuando requiere confirmación. */
  token: string | null;
}

export interface RespuestaAgente {
  texto: string;
  error: boolean;
  repetido: boolean;
  propuestas: PropuestaAgente[];
  herramientas: string[];
  adjuntos?: AdjuntoAgente[];
}

export interface SolicitudAgente {
  idMensaje: string;
  mensaje: string;
  idConciliacion: number | null;
  historial: { rol: 'usuario' | 'asistente'; texto: string }[];
}
