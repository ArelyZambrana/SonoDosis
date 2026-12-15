export interface GroupPublished {
  publicado: true;
  n_workers: number;
  n_shifts_determined: number;
  n_shifts_insufficient: number;
  median_dose_pct: number;
  shifts_over_limit: number;
  shifts_possibly_over: number;
  shifts_under_limit: number;
  shifts_over_half: number;
}

export interface GroupSuppressed {
  publicado: false;
  motivo: string;
  min_group_size: number;
}

export type GroupResult = GroupPublished | GroupSuppressed;

export interface Reporte {
  organizacion: string;
  codigo_invitacion: string;
  es_demo: boolean;
  criterio: string;
  aviso: string;
  aviso_demo: string | null;
  general: GroupResult;
  por_ocupacion: Record<string, GroupResult>;
  por_turno: Record<string, GroupResult>;
  trabajadores_registrados: number;
  /** `null` mientras la lista individual esté oculta (comparten menos personas que el mínimo del grupo). */
  trabajadores_que_comparten: number | null;
}

export interface Organizacion {
  id: number;
  nombre: string;
  tipo: 'sindicato' | 'empresa';
  codigo_invitacion: string;
  min_group_size: number;
  es_demo: boolean;
}

export type Riesgo = 'alto' | 'medio' | 'bajo' | 'sin_datos';

/** Una fila por trabajador que aceptó compartir sus datos con la organización. */
export interface TrabajadorFila {
  id: number;
  nombre: string;
  puesto: string;
  turno: string;
  riesgo: Riesgo;
  n_jornadas: number;
  n_insuficientes: number;
  dosis_mediana: number | null;
  dosis_baja: number | null;
  dosis_alta: number | null;
  jornadas_sobre_limite: number;
  /** Avisos del 50 % y del 100 % que la app le dio en el período (como mucho uno de cada uno por jornada). */
  alertas_50: number;
  alertas_100: number;
  ultima_jornada: string | null;
}

export interface ListaTrabajadores {
  organizacion: string;
  codigo_invitacion: string;
  es_demo: boolean;
  aviso: string;
  aviso_demo: string | null;
  criterio_riesgo: string;
  /** Si es true, la lista viene vacía a propósito: todavía no comparten al menos `min_group_size` personas. */
  lista_oculta: boolean;
  motivo_lista_oculta: string | null;
  min_group_size: number;
  /** `null` si la lista está oculta. */
  no_comparten: number | null;
  trabajadores: TrabajadorFila[];
}

export interface JornadaFila {
  inicio: string;
  fin: string;
  laeq_db: number | null;
  dosis: number;
  dosis_baja: number;
  dosis_alta: number;
  estado: 'determined' | 'insufficient_data';
  cobertura: number;
  segundos_en_bolsillo: number;
  sin_calibrar: boolean;
  alertas: { umbral: 50 | 100; hora: string }[];
}

export interface DetalleTrabajador {
  organizacion: string;
  es_demo: boolean;
  aviso: string;
  aviso_demo: string | null;
  trabajador: { id: number; nombre: string; puesto: string; turno: string };
  riesgo: Riesgo;
  dosis_mediana: number | null;
  dosis_baja: number | null;
  dosis_alta: number | null;
  jornadas_sobre_limite: number;
  alertas_50: number;
  alertas_100: number;
  jornadas: JornadaFila[];
}

export interface UsuarioOrg {
  id: number;
  email: string;
  debe_cambiar_password: boolean;
}

export interface Grupo {
  id: number;
  descripcion: string;
}

export interface Modelo {
  id: number;
  marca: string;
  modelo: string;
  grupo_id: number | null;
}

/** Una fila por modelo de teléfono: corrección vigente y error medido del perfil de su grupo (RF10). */
export interface ValidacionModelo {
  marca: string;
  modelo: string;
  grupo_id: number | null;
  grupo: string | null;
  calibrado: boolean;
  perfil_id: number | null;
  offset_db: number | null;
  uncertainty_db: number | null;
  saturation_db: number | null;
  /** `null` mientras no se haya cargado un error medido con sonómetro: no se estima. */
  error_medido_db: number | null;
  dentro_de_meta: boolean | null;
  fecha: string | null;
  perfiles_anteriores: number;
}

export interface Validacion {
  meta_error_db: number;
  modelos: ValidacionModelo[];
}

export interface AuditoriaItem {
  fecha: string;
  usuario_id: number;
  entidad: string;
  entidad_id: number;
  accion: string;
}
