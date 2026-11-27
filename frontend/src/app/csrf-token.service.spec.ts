import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TimeoutError } from 'rxjs';
import { vi } from 'vitest';
import { CsrfTokenService } from './csrf-token.service';

describe('CsrfTokenService', () => {
  let csrfTokens: CsrfTokenService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    csrfTokens = TestBed.inject(CsrfTokenService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
    controller.verify();
  });

  it('retries a stalled refresh once, then allows a later retry', async () => {
    vi.useFakeTimers();
    const errors: unknown[] = [];
    csrfTokens.refresh().subscribe({ error: (error: unknown) => errors.push(error) });
    const firstRequest = controller.expectOne('/api/auth/csrf');

    await vi.advanceTimersByTimeAsync(1_700);
    expect(errors).toEqual([]);
    expect(firstRequest.cancelled).toBe(true);
    await vi.advanceTimersByTimeAsync(200);
    const retryRequest = controller.expectOne('/api/auth/csrf');
    await vi.advanceTimersByTimeAsync(1_500);

    expect(errors[0]).toBeInstanceOf(TimeoutError);
    expect(retryRequest.cancelled).toBe(true);

    const tokens: string[] = [];
    csrfTokens.refresh().subscribe({ next: (token) => tokens.push(token) });
    controller.expectOne('/api/auth/csrf').flush({ token: 'fresh-token' });
    expect(tokens).toEqual(['fresh-token']);
  });

  it('uses the retry response when a stalled refresh recovers', async () => {
    vi.useFakeTimers();
    const tokens: string[] = [];
    csrfTokens.refresh().subscribe({ next: (token) => tokens.push(token) });
    const firstRequest = controller.expectOne('/api/auth/csrf');

    await vi.advanceTimersByTimeAsync(1_700);
    expect(firstRequest.cancelled).toBe(true);
    await vi.advanceTimersByTimeAsync(200);

    controller.expectOne('/api/auth/csrf').flush({ token: 'recovered-token' });
    expect(tokens).toEqual(['recovered-token']);
  });
});
