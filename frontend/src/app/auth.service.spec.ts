import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TimeoutError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from './auth.service';
import { Profile } from './social.models';

describe('AuthService', () => {
  let auth: AuthService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    auth = TestBed.inject(AuthService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
    controller.verify();
  });

  it('restores the current session', () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    auth.initialize().subscribe();

    controller.expectOne('/api/auth/me').flush(profile);
    expect(auth.currentUser()).toEqual(profile);
  });

  it('retries a stalled session check once and still times out quickly', async () => {
    vi.useFakeTimers();
    const onError = vi.fn();
    auth.initialize().subscribe({ error: onError });
    const firstRequest = controller.expectOne('/api/auth/me');

    await vi.advanceTimersByTimeAsync(1_700);
    expect(onError).not.toHaveBeenCalled();
    expect(firstRequest.cancelled).toBe(true);
    await vi.advanceTimersByTimeAsync(200);
    const retryRequest = controller.expectOne('/api/auth/me');
    await vi.advanceTimersByTimeAsync(1_500);

    expect(onError).toHaveBeenCalledOnce();
    expect(onError.mock.calls[0][0]).toBeInstanceOf(TimeoutError);
    expect(retryRequest.cancelled).toBe(true);
  });

  it('restores the session when the retry responds', async () => {
    vi.useFakeTimers();
    auth.initialize().subscribe();
    const firstRequest = controller.expectOne('/api/auth/me');

    await vi.advanceTimersByTimeAsync(1_700);
    expect(firstRequest.cancelled).toBe(true);
    await vi.advanceTimersByTimeAsync(200);

    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    controller.expectOne('/api/auth/me').flush(profile);
    expect(auth.currentUser()).toEqual(profile);
  });
});
