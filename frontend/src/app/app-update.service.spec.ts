import { Component, inject } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SwUpdate } from '@angular/service-worker';
import { Subject } from 'rxjs';
import { vi } from 'vitest';
import { APP_RELOAD, AppUpdateService } from './app-update.service';

@Component({
  template: '',
})
class UpdateHost {
  private readonly updates = inject(AppUpdateService);

  constructor() {
    this.updates.start();
  }
}

describe('AppUpdateService', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('activates and reloads when the published application version changes', async () => {
    const versionUpdates = new Subject();
    const activateUpdate = vi.fn().mockResolvedValue(true);
    const checkForUpdate = vi.fn().mockResolvedValue(true);
    const reload = vi.fn();
    localStorage.setItem('bebok.app-version', '0.1.0');
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(JSON.stringify({ version: '0.2.0' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      ),
    );

    await TestBed.configureTestingModule({
      imports: [UpdateHost],
      providers: [
        {
          provide: SwUpdate,
          useValue: {
            isEnabled: true,
            versionUpdates,
            checkForUpdate,
            activateUpdate,
          },
        },
        { provide: APP_RELOAD, useValue: reload },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(UpdateHost);
    fixture.detectChanges();
    await fixture.whenStable();
    await vi.waitFor(() => expect(checkForUpdate).toHaveBeenCalledOnce());

    versionUpdates.next({ type: 'VERSION_READY' });
    await vi.waitFor(() => expect(reload).toHaveBeenCalledOnce());

    expect(activateUpdate).toHaveBeenCalledOnce();
    expect(localStorage.getItem('bebok.app-version')).toBe('0.2.0');
  });
});
