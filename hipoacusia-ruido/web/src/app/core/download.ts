import { HttpClient } from '@angular/common/http';

/**
 * Descarga un archivo de la API. Se hace con una llamada normal (que lleva el token) y no con un enlace
 * directo, porque un enlace no puede mandar la cabecera de autenticación.
 */
export function descargar(http: HttpClient, url: string, params: Record<string, string>, fallback: string, onError: () => void): void {
  http.get(url, { params, observe: 'response', responseType: 'blob' }).subscribe({
    next: (resp) => {
      const cd = resp.headers.get('Content-Disposition') ?? '';
      const nombre = /filename="?([^";]+)"?/.exec(cd)?.[1] ?? fallback;
      const enlace = document.createElement('a');
      const objeto = URL.createObjectURL(resp.body as Blob);
      enlace.href = objeto;
      enlace.download = nombre;
      enlace.click();
      URL.revokeObjectURL(objeto);
    },
    error: onError,
  });
}
