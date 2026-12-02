import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import {
  HttpInterceptorFn,
  provideHttpClient,
  withFetch,
  withInterceptors,
} from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';
import { provideClientHydration } from '@angular/platform-browser';
import { csrfInterceptor } from './csrf.interceptor';
import { transientReadRetryInterceptor } from './transient-read-retry.interceptor';
import { multipartUploadInterceptor } from './multipart-upload.interceptor';
import { sessionRefreshInterceptor } from './session-refresh.interceptor';
import { provideServiceWorker } from '@angular/service-worker';
import { environment } from '../environments/environment';

const credentialsInterceptor: HttpInterceptorFn = (request, next) =>
  next(request.clone({ withCredentials: true }));

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(
      withFetch(),
      withInterceptors([
        credentialsInterceptor,
        sessionRefreshInterceptor,
        transientReadRetryInterceptor,
        csrfInterceptor,
        multipartUploadInterceptor,
      ]),
    ),
    provideRouter(routes),
    provideClientHydration(),
    provideServiceWorker('ngsw-worker.js', {
      enabled: environment.serviceWorkerEnabled,
      registrationStrategy: 'registerImmediately',
    }),
  ],
};
