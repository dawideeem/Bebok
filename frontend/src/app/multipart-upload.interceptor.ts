import { HttpInterceptorFn } from '@angular/common/http';
import { from, switchMap } from 'rxjs';

export const multipartUploadInterceptor: HttpInterceptorFn = (request, next) => {
  if (
    !request.url.startsWith('/api/') ||
    typeof FormData === 'undefined' ||
    !(request.body instanceof FormData)
  ) {
    return next(request);
  }

  const entries = Array.from(request.body.entries());
  if (!entries.some(([, value]) => typeof value !== 'string')) {
    return next(request);
  }

  return from(copyMultipartFiles(entries)).pipe(
    switchMap((body) => next(request.clone({ body }))),
  );
};

async function copyMultipartFiles(entries: [string, FormDataEntryValue][]): Promise<FormData> {
  const copy = new FormData();
  for (const [name, value] of entries) {
    if (typeof value === 'string') {
      copy.append(name, value);
    } else {
      let bytes: ArrayBuffer;
      try {
        bytes = await value.arrayBuffer();
      } catch (error) {
        throw new Error('Nie udało się odczytać pliku. Wybierz go ponownie.', { cause: error });
      }
      // WebKit can send an empty multipart body for disk-backed files.
      copy.append(name, new Blob([bytes], { type: value.type }), value.name);
    }
  }
  return copy;
}
