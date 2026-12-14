/**
 * Fotos de comidas: captura con @capacitor/camera en nativo y un input de
 * archivos en web. La imagen se guarda como data URL dentro del registro de
 * comidas existente (clave `diabetes-app-food-log`).
 */
import type { FoodLogEntry } from '../types';

/** Extensión local: el tipo base no incluye el campo opcional `photo`. */
export type FoodLogEntryWithPhoto = FoodLogEntry & { photo?: string };

/** Actualización parcial que añade/quita la foto de un registro existente. */
export function photoUpdate(photo?: string): Partial<FoodLogEntry> & { photo?: string } {
  return { photo };
}

function fileToDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result ?? ''));
    reader.onerror = () => reject(new Error('No se pudo leer la imagen'));
    reader.readAsDataURL(file);
  });
}

/** Reduce el tamaño para no agotar el cuota de localStorage (JPEG ≤ 1280 px). */
async function resizeForStorage(dataUrl: string, maxSize = 1280): Promise<string> {
  try {
    const image = new Image();
    await new Promise<void>((resolve, reject) => {
      image.onload = () => resolve();
      image.onerror = () => reject(new Error('Imagen inválida'));
      image.src = dataUrl;
    });
    const scale = Math.min(1, maxSize / Math.max(image.width, image.height));
    if (scale >= 1 && dataUrl.length < 400_000) return dataUrl;
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round(image.width * scale));
    canvas.height = Math.max(1, Math.round(image.height * scale));
    const ctx = canvas.getContext('2d');
    if (!ctx) return dataUrl;
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
    return canvas.toDataURL('image/jpeg', 0.7);
  } catch {
    return dataUrl;
  }
}

/** Selección de archivo para navegador / PWA escritorio. */
export function pickMealPhotoFile(): Promise<string | null> {
  return new Promise(resolve => {
    try {
      const input = document.createElement('input');
      input.type = 'file';
      input.accept = 'image/*';
      input.addEventListener('change', async () => {
        const file = input.files?.[0];
        if (!file) return resolve(null);
        try {
          resolve(await resizeForStorage(await fileToDataUrl(file)));
        } catch {
          resolve(null);
        }
      });
      input.addEventListener('cancel', () => resolve(null));
      input.click();
    } catch {
      resolve(null);
    }
  });
}

/**
 * Devuelve un data URL o `null` si el usuario cancela, no hay permiso o no
 * hay cámara. Nunca lanza: la app sigue funcionando sin foto.
 */
export async function captureMealPhoto(): Promise<string | null> {
  try {
    const [{ Camera, CameraResultType, CameraSource }, { Capacitor }] = await Promise.all([
      import('@capacitor/camera'),
      import('@capacitor/core'),
    ]);

    if (!Capacitor.isNativePlatform()) return pickMealPhotoFile();

    const photo = await Camera.getPhoto({
      quality: 70,
      allowEditing: false,
      resultType: CameraResultType.DataUrl,
      source: CameraSource.Camera,
      saveToGallery: false,
      width: 1280,
      height: 1280,
    });

    return photo.dataUrl ? await resizeForStorage(photo.dataUrl) : null;
  } catch {
    // Permiso denegado, cámara ausente o cancelación: fallo silencioso.
    return null;
  }
}
