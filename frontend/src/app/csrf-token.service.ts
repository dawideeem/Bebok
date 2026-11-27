import { HttpClient } from '@angular/common/http';
import { Injectable, signal } from '@angular/core';
import { inject } from '@angular/core';
import { Observable, finalize, map, retry, shareReplay, tap, timeout } from 'rxjs';
import { transientHttpRetryDelay } from './transient-http-retry';

const CSRF_REFRESH_TIMEOUT_MS = 4_000;
const CSRF_ATTEMPT_TIMEOUT_MS = 1_500;

@Injectable({ providedIn: 'root' })
export class CsrfTokenService {
  private readonly http = inject(HttpClient);
  private refreshRequest?: Observable<string>;

  readonly token = signal('');

  refresh(): Observable<string> {
    if (!this.refreshRequest) {
      this.refreshRequest = this.http.get<unknown>('/api/auth/csrf').pipe(
        timeout({ first: CSRF_ATTEMPT_TIMEOUT_MS }),
        retry({ count: 1, delay: transientHttpRetryDelay }),
        timeout({ first: CSRF_REFRESH_TIMEOUT_MS }),
        map((response) => {
          if (
            !response ||
            typeof response !== 'object' ||
            !('token' in response) ||
            typeof response.token !== 'string' ||
            !response.token
          ) {
            throw new Error('Serwer nie zwrócił tokenu CSRF.');
          }
          return response.token;
        }),
        tap((token) => this.token.set(token)),
        finalize(() => {
          this.refreshRequest = undefined;
        }),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }

    return this.refreshRequest;
  }
}
