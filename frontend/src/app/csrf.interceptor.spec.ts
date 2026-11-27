import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { csrfInterceptor } from './csrf.interceptor';
import { CsrfTokenService } from './csrf-token.service';

describe('csrfInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([csrfInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('shares a fresh CSRF token across concurrent unsafe requests', () => {
    const csrfTokens = TestBed.inject(CsrfTokenService);
    csrfTokens.token.set('stale-csrf-token');
    http.patch('/api/profile/status', {}).subscribe();
    http.post('/api/chats/6/read', {}).subscribe();

    const csrfRequest = controller.expectOne('/api/auth/csrf');
    expect(csrfRequest.request.method).toBe('GET');
    csrfRequest.flush({ token: 'fresh-csrf-token' });

    const request = controller.expectOne('/api/profile/status');
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('fresh-csrf-token');
    const readRequest = controller.expectOne('/api/chats/6/read');
    expect(readRequest.request.headers.get('X-XSRF-TOKEN')).toBe('fresh-csrf-token');
    expect(csrfTokens.token()).toBe('fresh-csrf-token');
    expect(document.cookie).toContain('XSRF-TOKEN=fresh-csrf-token');
    request.flush({});
    readRequest.flush([]);
  });
});
