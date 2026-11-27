import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { switchMap } from 'rxjs';
import { CsrfTokenService } from './csrf-token.service';

export const csrfInterceptor: HttpInterceptorFn = (request, next) => {
  if (['GET', 'HEAD', 'OPTIONS'].includes(request.method)) {
    return next(request);
  }

  const csrfTokens = inject(CsrfTokenService);
  return csrfTokens.refresh().pipe(
    switchMap((token) => {
      if (typeof document !== 'undefined') {
        const secure = location.protocol === 'https:' ? '; Secure' : '';
        document.cookie = `XSRF-TOKEN=${token}; Path=/; SameSite=Strict${secure}`;
      }

      return next(request.clone({ setHeaders: { 'X-XSRF-TOKEN': token } }));
    }),
  );
};
