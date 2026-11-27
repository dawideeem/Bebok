import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

export const MAX_IMAGE_SOURCE_BYTES = 20 * 1024 * 1024;

const MAX_IMAGE_UPLOAD_BYTES = 5 * 1024 * 1024;
const MAX_IMAGE_DIMENSION = 1600;
const JPEG_QUALITY = 0.82;

@Injectable({ providedIn: 'root' })
export class ImageCompressionService {
  private readonly document = inject(DOCUMENT);

  async compress(file: File): Promise<File> {
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      throw new Error('Dozwolone formaty zdjęć to JPG i PNG.');
    }
    if (file.size === 0 || file.size > MAX_IMAGE_SOURCE_BYTES) {
      throw new Error('Zdjęcie źródłowe może mieć maksymalnie 20 MB.');
    }
    if (typeof createImageBitmap !== 'function') {
      throw new Error('Ta przeglądarka nie obsługuje kompresji zdjęć.');
    }

    const bitmap = await createImageBitmap(file);
    try {
      const scale = Math.min(1, MAX_IMAGE_DIMENSION / Math.max(bitmap.width, bitmap.height));
      const width = Math.max(1, Math.round(bitmap.width * scale));
      const height = Math.max(1, Math.round(bitmap.height * scale));
      const canvas = this.document.createElement('canvas');
      canvas.width = width;
      canvas.height = height;

      const context = canvas.getContext('2d', { willReadFrequently: true });
      if (!context) {
        throw new Error('Nie udało się przygotować zdjęcia do kompresji.');
      }

      context.imageSmoothingEnabled = true;
      context.imageSmoothingQuality = 'high';
      context.drawImage(bitmap, 0, 0, width, height);

      const keepTransparency =
        file.type === 'image/png' && this.hasTransparency(context, width, height);
      let mimeType = file.type === 'image/png' ? 'image/png' : 'image/jpeg';
      let blob = await this.encode(
        canvas,
        mimeType,
        mimeType === 'image/jpeg' ? JPEG_QUALITY : undefined,
      );

      const originalCanBeUploaded =
        file.size <= MAX_IMAGE_UPLOAD_BYTES && bitmap.width <= 4096 && bitmap.height <= 4096;
      if (blob.size >= file.size && originalCanBeUploaded) {
        return file;
      }

      if (mimeType === 'image/png' && !keepTransparency && blob.size > MAX_IMAGE_UPLOAD_BYTES) {
        mimeType = 'image/jpeg';
        blob = await this.encode(canvas, mimeType, JPEG_QUALITY);
      }
      if (mimeType === 'image/jpeg' && blob.size > MAX_IMAGE_UPLOAD_BYTES) {
        blob = await this.encode(canvas, mimeType, 0.68);
      }

      if (blob.size > MAX_IMAGE_UPLOAD_BYTES || blob.size >= file.size) {
        throw new Error('Nie udało się zmniejszyć zdjęcia poniżej 5 MB. Wybierz mniejsze zdjęcie.');
      }

      const extension = mimeType === 'image/png' ? '.png' : '.jpg';
      const baseName = file.name.replace(/\.[^.]+$/, '') || 'zdjecie';
      return new File([blob], `${baseName}${extension}`, {
        type: mimeType,
        lastModified: file.lastModified,
      });
    } finally {
      bitmap.close();
    }
  }

  private hasTransparency(
    context: CanvasRenderingContext2D,
    width: number,
    height: number,
  ): boolean {
    const pixels = context.getImageData(0, 0, width, height).data;
    for (let index = 3; index < pixels.length; index += 4) {
      if (pixels[index] !== 255) {
        return true;
      }
    }
    return false;
  }

  private encode(canvas: HTMLCanvasElement, mimeType: string, quality?: number): Promise<Blob> {
    return new Promise((resolve, reject) => {
      canvas.toBlob(
        (blob) => {
          if (blob) {
            resolve(blob);
          } else {
            reject(new Error('Nie udało się skompresować zdjęcia.'));
          }
        },
        mimeType,
        quality,
      );
    });
  }
}
