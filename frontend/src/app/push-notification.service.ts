import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { PLATFORM_ID } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface PushConfiguration {
  enabled: boolean;
  publicKey: string | null;
}

export function describePushError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const responseMessage =
      typeof error.error === 'object' &&
      error.error !== null &&
      'message' in error.error &&
      typeof error.error.message === 'string'
        ? error.error.message
        : null;
    if (responseMessage) {
      return responseMessage;
    }
    if (error.status === 0) {
      return 'Nie można połączyć się z serwerem powiadomień.';
    }
  }

  let name: string | null = null;
  let message: string | null = null;
  if (error instanceof Error) {
    name = error.name;
    message = error.message;
  } else if (typeof error === 'object' && error !== null) {
    name = 'name' in error && typeof error.name === 'string' ? error.name : null;
    message = 'message' in error && typeof error.message === 'string' ? error.message : null;
  } else if (typeof error === 'string') {
    message = error;
  }

  if (message) {
    const errorName = name && name !== 'Error' ? `${name}: ` : '';
    return `Nie udało się skonfigurować powiadomień: ${errorName}${message}`;
  }
  if (name && name !== 'Error') {
    return `Nie udało się skonfigurować powiadomień: ${name}`;
  }
  return 'Nie udało się skonfigurować powiadomień push.';
}

@Injectable({ providedIn: 'root' })
export class PushNotificationService {
  private readonly http = inject(HttpClient);
  private readonly platformId = inject(PLATFORM_ID);
  private publicKey: string | null = null;
  private readonly isBrowser = isPlatformBrowser(this.platformId);

  readonly supported = signal(false);
  readonly configured = signal(false);
  readonly serviceWorkerAvailable = signal(false);
  readonly enabled = signal(false);
  readonly permission = signal<NotificationPermission>('default');
  readonly busy = signal(false);
  readonly status = signal('');

  private readonly refreshPermissionOnFocus = (): void => {
    if (!this.isBrowser || !('Notification' in window)) {
      return;
    }
    const permission = window.Notification.permission;
    if (permission !== this.permission()) {
      this.permission.set(permission);
      void this.syncForCurrentUser();
    }
  };

  constructor() {
    if (!this.isBrowser) {
      return;
    }

    this.supported.set(
      window.isSecureContext &&
        'Notification' in window &&
        'PushManager' in window &&
        'serviceWorker' in navigator,
    );
    if ('Notification' in window) {
      this.permission.set(window.Notification.permission);
    }
    window.addEventListener('focus', this.refreshPermissionOnFocus);
  }

  async syncForCurrentUser(): Promise<void> {
    this.enabled.set(false);
    this.configured.set(false);
    this.serviceWorkerAvailable.set(false);
    if (!this.supported()) {
      this.status.set('Ta przeglądarka nie obsługuje powiadomień push.');
      return;
    }

    this.busy.set(true);
    this.status.set('Sprawdzam dostępność powiadomień push…');
    try {
      const configuration = await firstValueFrom(
        this.http.get<PushConfiguration>('/api/push/config'),
      );
      this.configured.set(configuration.enabled);
      this.publicKey = configuration.publicKey;
      if (!configuration.enabled || !this.publicKey) {
        this.status.set('Powiadomienia push wymagają konfiguracji kluczy VAPID na serwerze.');
        return;
      }

      const registration = await this.getRegistration();
      this.serviceWorkerAvailable.set(registration !== null);
      if (!registration) {
        this.status.set('Powiadomienia push będą dostępne po wdrożeniu aplikacji PWA.');
        return;
      }

      const subscription = await registration.pushManager.getSubscription();
      this.enabled.set(subscription !== null);
      if (subscription) {
        await this.saveSubscription(subscription);
        this.status.set('Powiadomienia push są włączone na tym urządzeniu.');
      } else if (this.permission() === 'denied') {
        this.status.set('Zezwól na powiadomienia Bebooka w ustawieniach przeglądarki.');
      } else {
        this.status.set('Powiadomienia push są wyłączone na tym urządzeniu.');
      }
    } catch (error: unknown) {
      this.status.set(describePushError(error));
    } finally {
      this.busy.set(false);
    }
  }

  async enable(): Promise<void> {
    if (!this.supported() || !this.configured() || !this.publicKey) {
      this.status.set('Powiadomienia push nie są obecnie dostępne.');
      return;
    }

    this.busy.set(true);
    try {
      const permission =
        window.Notification.permission === 'default'
          ? await window.Notification.requestPermission()
          : window.Notification.permission;
      this.permission.set(permission);
      if (permission !== 'granted') {
        this.status.set(
          permission === 'denied'
            ? 'Zezwól na powiadomienia Bebooka w ustawieniach przeglądarki.'
            : 'Nie udzielono zgody na powiadomienia.',
        );
        return;
      }

      const registration = await this.getRegistration();
      this.serviceWorkerAvailable.set(registration !== null);
      if (!registration) {
        this.status.set('Zainstaluj aplikację PWA i spróbuj ponownie.');
        return;
      }

      const applicationServerKey = this.decodePublicKey(this.publicKey);
      const subscription =
        (await registration.pushManager.getSubscription()) ??
        (await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey,
        }));
      await this.saveSubscription(subscription);
      this.enabled.set(true);
      this.status.set('Powiadomienia push są włączone na tym urządzeniu.');
    } catch (error: unknown) {
      this.status.set(describePushError(error));
    } finally {
      this.busy.set(false);
    }
  }

  async disable(): Promise<void> {
    this.busy.set(true);
    try {
      const registration = await this.getRegistration();
      const subscription = await registration?.pushManager.getSubscription();
      if (subscription) {
        await firstValueFrom(
          this.http.delete<void>('/api/push/subscriptions/current', {
            body: { endpoint: subscription.endpoint },
          }),
        );
        await subscription.unsubscribe();
      }
      this.enabled.set(false);
      this.status.set('Powiadomienia push są wyłączone na tym urządzeniu.');
    } catch (error: unknown) {
      this.status.set(describePushError(error));
    } finally {
      this.busy.set(false);
    }
  }

  async detachFromAccount(): Promise<void> {
    if (!this.isBrowser || !this.supported()) {
      return;
    }
    const registration = await this.getRegistration();
    const subscription = await registration?.pushManager.getSubscription();
    if (subscription) {
      await firstValueFrom(
        this.http.delete<void>('/api/push/subscriptions/current', {
          body: { endpoint: subscription.endpoint },
        }),
      );
    }
  }

  private async getRegistration(): Promise<ServiceWorkerRegistration | null> {
    const registration = await navigator.serviceWorker.getRegistration();
    if (registration?.active) {
      return registration;
    }

    let timeout: ReturnType<typeof setTimeout> | undefined;
    try {
      const readyRegistration = await Promise.race([
        navigator.serviceWorker.ready,
        new Promise<null>((resolve) => {
          timeout = setTimeout(() => resolve(null), 10_000);
        }),
      ]);
      return readyRegistration?.active ? readyRegistration : null;
    } finally {
      if (timeout) {
        clearTimeout(timeout);
      }
    }
  }

  private async saveSubscription(subscription: PushSubscription): Promise<void> {
    const data = subscription.toJSON();
    if (!data.endpoint || !data.keys?.['p256dh'] || !data.keys['auth']) {
      throw new Error('Przeglądarka zwróciła niekompletną subskrypcję powiadomień.');
    }
    await firstValueFrom(this.http.put<void>('/api/push/subscriptions', data));
    this.enabled.set(true);
  }

  private decodePublicKey(key: string): Uint8Array<ArrayBuffer> {
    const padding = '='.repeat((4 - (key.length % 4)) % 4);
    const decoded = window.atob(key.replace(/-/g, '+').replace(/_/g, '/') + padding);
    const bytes = new Uint8Array(new ArrayBuffer(decoded.length));
    for (let index = 0; index < decoded.length; index += 1) {
      bytes[index] = decoded.charCodeAt(index);
    }
    return bytes;
  }

}
