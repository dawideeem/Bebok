import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { transientReadRetryInterceptor } from './transient-read-retry.interceptor';

describe('transientReadRetryInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([transientReadRetryInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
    controller.verify();
  });

  it('retries a timed-out GET once and returns the retry response', async () => {
    vi.useFakeTimers();
    const responses: unknown[] = [];
    http.get('/api/posts').subscribe((response) => responses.push(response));
    const firstRequest = controller.expectOne('/api/posts');

    await vi.advanceTimersByTimeAsync(4_000);
    expect(firstRequest.cancelled).toBe(true);
    await vi.advanceTimersByTimeAsync(250);

    controller.expectOne('/api/posts').flush([{ id: 1 }]);
    expect(responses).toEqual([[{ id: 1 }]]);
  });

  it('retries a gateway timeout response for a GET', async () => {
    vi.useFakeTimers();
    const responses: unknown[] = [];
    http.get('/api/posts').subscribe((response) => responses.push(response));
    controller
      .expectOne('/api/posts')
      .flush('Gateway Timeout', { status: 504, statusText: 'Gateway Timeout' });

    await vi.advanceTimersByTimeAsync(250);
    controller.expectOne('/api/posts').flush([{ id: 2 }]);

    expect(responses).toEqual([[{ id: 2 }]]);
  });

  it('does not retry a write request after a gateway failure', () => {
    const errors: unknown[] = [];
    http.post('/api/posts', {}).subscribe({ error: (error: unknown) => errors.push(error) });
    controller
      .expectOne('/api/posts')
      .flush('Gateway Timeout', { status: 504, statusText: 'Gateway Timeout' });

    expect(errors).toHaveLength(1);
    expect(controller.match('/api/posts')).toHaveLength(0);
  });
});
