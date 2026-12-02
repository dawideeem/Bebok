import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, catchError, finalize, shareReplay, switchMap, throwError } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class SessionRefreshService {
  private readonly http = inject(HttpClient);
  private pending?: Observable<void>;

  refresh(): Observable<void> {
    if (!this.pending) {
      this.pending = this.http.post<void>('/api/auth/refresh', {}).pipe(
        finalize(() => { this.pending = undefined; }),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.pending;
  }
}

export const sessionRefreshInterceptor: HttpInterceptorFn = (request, next) => {
  const path = new URL(request.urlWithParams, 'http://bebok.local').pathname;
  if (
    !path.startsWith('/api/') ||
    ['/api/auth/login', '/api/auth/register', '/api/auth/logout', '/api/auth/refresh',
      '/api/auth/csrf'].includes(path)
  ) {
    return next(request);
  }
  const sessions = inject(SessionRefreshService);
  return next(request).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }
      return sessions.refresh().pipe(switchMap(() => next(request)));
    }),
  );
};
