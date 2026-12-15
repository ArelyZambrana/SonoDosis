import { describe, expect, it } from 'vitest';
import { MOTIVOS, pct } from './group-card';

describe('group-card', () => {
  it('calcula porcentajes y no divide por cero', () => {
    expect(pct(1, 4)).toBe(25);
    expect(pct(0, 0)).toBe(0);
  });

  it('tiene texto en español para cada motivo de supresión que envía el servidor', () => {
    expect(Object.keys(MOTIVOS)).toEqual(['grupo_demasiado_pequeno', 'sin_jornadas_con_datos_suficientes']);
  });
});
