import { DOCUMENT } from '@angular/common';
import { DestroyRef, Injectable, InjectionToken, afterNextRender, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SwUpdate } from '@angular/service-worker';

const UPDATE_CHECK_INTERVAL_MS = 15 * 60 * 1000;
const APP_VERSION_STORAGE_KEY = 'bebok.app-version';
export const APP_RELOAD = new InjectionToken<() => void>('bebok.app-reload', {
  providedIn: 'root',
  factory: () => {
    const document = inject(DOCUMENT);
    return () => document.location.reload();
  },
});

@Injectable({ providedIn: 'root' })
export class AppUpdateService {
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);
  private readonly swUpdate = inject(SwUpdate, { optional: true });
  private readonly reload = inject(APP_RELOAD);
  private started = false;
  private checkTimer?: ReturnType<typeof setInterval>;
  private pendingVersion: string | null = null;

  start(): void {
    if (this.started || !this.swUpdate?.isEnabled) {
      return;
    }
    this.started = true;

    this.swUpdate.versionUpdates.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (event) => {
        if (event.type === 'VERSION_READY') {
          void this.activateAndReload();
        } else if (event.type === 'VERSION_INSTALLATION_FAILED') {
          console.error('Nie udało się zainstalować nowej wersji Bebooka.', event.error);
        }
      },
      error: (error: unknown) =>
        console.error('Nie udało się obserwować aktualizacji Bebooka.', error),
    });

    afterNextRender(() => {
      void this.checkForUpdate();
      this.document.addEventListener('visibilitychange', this.checkWhenVisible);
      this.checkTimer = setInterval(() => void this.checkForUpdate(), UPDATE_CHECK_INTERVAL_MS);
      this.destroyRef.onDestroy(() => {
        this.document.removeEventListener('visibilitychange', this.checkWhenVisible);
        if (this.checkTimer) {
          clearInterval(this.checkTimer);
        }
      });
    });
  }

  private readonly checkWhenVisible = (): void => {
    if (this.document.visibilityState === 'visible') {
      void this.checkForUpdate();
    }
  };

  private async checkForUpdate(): Promise<void> {
    try {
      const serverVersion = await this.loadServerVersion();
      const storedVersion = this.readStoredVersion();
      if (storedVersion && serverVersion && storedVersion !== serverVersion) {
        this.pendingVersion = serverVersion;
      } else if (serverVersion && !storedVersion) {
        this.writeStoredVersion(serverVersion);
      }

      const updateAvailable = await this.swUpdate?.checkForUpdate();
      if (!updateAvailable && this.pendingVersion) {
        this.writeStoredVersion(this.pendingVersion);
        this.pendingVersion = null;
      }
    } catch (error: unknown) {
      console.warn('Nie udało się sprawdzić aktualizacji Bebooka.', error);
    }
  }

  private async activateAndReload(): Promise<void> {
    try {
      await this.swUpdate?.activateUpdate();
      if (this.pendingVersion) {
        this.writeStoredVersion(this.pendingVersion);
        this.pendingVersion = null;
      }
      this.reload();
    } catch (error: unknown) {
      console.error('Nie udało się aktywować nowej wersji Bebooka.', error);
    }
  }

  private async loadServerVersion(): Promise<string | null> {
    const response = await fetch('/app-version.json', { cache: 'no-store' });
    if (!response.ok) {
      return null;
    }
    const body: unknown = await response.json();
    if (
      typeof body === 'object' &&
      body !== null &&
      'version' in body &&
      typeof body.version === 'string' &&
      body.version.length
    ) {
      return body.version;
    }
    return null;
  }

  private readStoredVersion(): string | null {
    try {
      return localStorage.getItem(APP_VERSION_STORAGE_KEY);
    } catch (error: unknown) {
      console.warn('Nie udało się odczytać wersji Bebooka.', error);
      return null;
    }
  }

  private writeStoredVersion(version: string): void {
    try {
      localStorage.setItem(APP_VERSION_STORAGE_KEY, version);
    } catch (error: unknown) {
      console.warn('Nie udało się zapisać wersji Bebooka.', error);
    }
  }
}
