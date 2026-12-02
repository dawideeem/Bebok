import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { csrfInterceptor } from './csrf.interceptor';
import { sessionRefreshInterceptor } from './session-refresh.interceptor';

describe('sessionRefreshInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sessionRefreshInterceptor, csrfInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('shares a refresh for concurrent expired requests and retries them', () => {
    const first = vi.fn();
    const second = vi.fn();
    http.get('/api/auth/me').subscribe(first);
    http.get('/api/friends').subscribe(second);
    controller.expectOne('/api/auth/me').flush({}, { status: 401, statusText: 'Unauthorized' });
    controller.expectOne('/api/friends').flush({}, { status: 401, statusText: 'Unauthorized' });
    controller.expectOne('/api/auth/csrf').flush({ token: 'csrf' });
    const refresh = controller.expectOne('/api/auth/refresh');
    expect(refresh.request.headers.get('X-XSRF-TOKEN')).toBe('csrf');
    refresh.flush(null);
    controller.expectOne('/api/auth/me').flush({ username: 'ada' });
    controller.expectOne('/api/friends').flush([]);
    expect(first).toHaveBeenCalledWith({ username: 'ada' });
    expect(second).toHaveBeenCalledWith([]);
  });

  it('reports a failed refresh without repeatedly retrying', () => {
    const failed = vi.fn();
    http.get('/api/auth/me').subscribe({ error: failed });
    controller.expectOne('/api/auth/me').flush({}, { status: 401, statusText: 'Unauthorized' });
    controller.expectOne('/api/auth/csrf').flush({ token: 'csrf' });
    controller.expectOne('/api/auth/refresh').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(failed.mock.calls[0][0]).toBeInstanceOf(HttpErrorResponse);
    expect(failed.mock.calls[0][0].status).toBe(401);
    controller.expectNone('/api/auth/me');
  });

  it('does not refresh on failed login or transient server errors', () => {
    http.post('/api/auth/login', {}).subscribe({ error: () => undefined });
    controller.expectOne('/api/auth/csrf').flush({ token: 'csrf' });
    controller.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });
    http.get('/api/friends').subscribe({ error: () => undefined });
    controller.expectOne('/api/friends').flush({}, { status: 503, statusText: 'Unavailable' });
    controller.expectNone('/api/auth/refresh');
  });

  it('renews CSRF before retrying a rejected write', () => {
    const received = vi.fn();
    http.post('/api/posts', { content: 'hello' }).subscribe(received);
    controller.expectOne('/api/auth/csrf').flush({ token: 'first' });
    controller.expectOne('/api/posts').flush({}, { status: 401, statusText: 'Unauthorized' });
    controller.expectOne('/api/auth/csrf').flush({ token: 'second' });
    controller.expectOne('/api/auth/refresh').flush(null);
    controller.expectOne('/api/auth/csrf').flush({ token: 'third' });
    const retried = controller.expectOne('/api/posts');
    expect(retried.request.headers.get('X-XSRF-TOKEN')).toBe('third');
    retried.flush({ id: 1 });
    expect(received).toHaveBeenCalledWith({ id: 1 });
  });
});
