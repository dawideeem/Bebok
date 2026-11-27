import { HttpInterceptorFn } from '@angular/common/http';
import { retry, throwError, timeout, timer } from 'rxjs';
import { isTransientHttpError } from './transient-http-retry';

const READ_ATTEMPT_TIMEOUT_MS = 4_000;
const RETRY_DELAY_MS = 250;

export const transientReadRetryInterceptor: HttpInterceptorFn = (request, next) => {
  const requestPath = new URL(request.urlWithParams, 'http://bebok.local').pathname;
  if (
    !requestPath.startsWith('/api/') ||
    !['GET', 'HEAD'].includes(request.method) ||
    ['/api/auth/me', '/api/auth/csrf'].includes(requestPath)
  ) {
    return next(request);
  }

  return next(request).pipe(
    timeout({ each: READ_ATTEMPT_TIMEOUT_MS }),
    retry({
      count: 1,
      delay: (error: unknown) =>
        isTransientHttpError(error) ? timer(RETRY_DELAY_MS) : throwError(() => error),
    }),
  );
};
