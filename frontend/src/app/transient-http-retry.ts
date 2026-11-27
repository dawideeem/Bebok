import { HttpErrorResponse } from '@angular/common/http';
import { TimeoutError, throwError, timer } from 'rxjs';

const RETRY_DELAY_MS = 250;

export function isTransientHttpError(error: unknown): boolean {
  return (
    error instanceof TimeoutError ||
    (error instanceof HttpErrorResponse && [0, 502, 503, 504].includes(error.status))
  );
}

export function transientHttpRetryDelay(error: unknown) {
  return isTransientHttpError(error) ? timer(RETRY_DELAY_MS) : throwError(() => error);
}
