import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { vi } from 'vitest';
import { csrfInterceptor } from './csrf.interceptor';
import { multipartUploadInterceptor } from './multipart-upload.interceptor';

describe('multipartUploadInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([csrfInterceptor, multipartUploadInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('copies file bytes while preserving multipart fields, filenames and CSRF', async () => {
    const form = new FormData();
    form.append('content', 'hello');
    form.append('image', new File(['first'], 'first.jpg', { type: 'image/jpeg' }));
    form.append('image', new File(['second'], 'second.png', { type: 'image/png' }));
    form.append('content', 'again');
    const response = firstValueFrom(http.post('/api/posts', form, { withCredentials: true }));
    controller.expectOne('/api/auth/csrf').flush({ token: 'test-token' });

    const upload = await vi.waitFor(() => controller.expectOne('/api/posts'));
    expect(upload.request.headers.get('X-XSRF-TOKEN')).toBe('test-token');
    expect(upload.request.withCredentials).toBe(true);
    expect(upload.request.headers.has('Content-Type')).toBe(false);
    const copied = upload.request.body as FormData;
    expect(copied).not.toBe(form);
    expect(Array.from(copied.keys())).toEqual(['content', 'image', 'image', 'content']);
    expect(copied.getAll('content')).toEqual(['hello', 'again']);
    const files = copied.getAll('image') as File[];
    expect(files.map((file) => [file.name, file.type])).toEqual([
      ['first.jpg', 'image/jpeg'],
      ['second.png', 'image/png'],
    ]);
    expect(await files[0].text()).toBe('first');
    expect(await files[1].text()).toBe('second');
    upload.flush({});
    await response;
  });

  it('leaves JSON and multipart requests without files unchanged', () => {
    const json = { content: 'hello' };
    const form = new FormData();
    form.append('content', 'hello');
    http.post('/api/json', json).subscribe();
    http.post('/api/text', form).subscribe();
    controller.expectOne('/api/auth/csrf').flush({ token: 'test-token' });
    const jsonRequest = controller.expectOne('/api/json');
    const textRequest = controller.expectOne('/api/text');
    expect(jsonRequest.request.body).toBe(json);
    expect(textRequest.request.body).toBe(form);
    jsonRequest.flush({});
    textRequest.flush({});
  });

  it('does not alter GET requests or multipart requests outside the API', () => {
    const form = new FormData();
    form.append('file', new File(['image'], 'photo.jpg'));
    http.get('/api/profile').subscribe();
    http.post('/other-upload', form).subscribe();
    controller.expectOne('/api/auth/csrf').flush({ token: 'test-token' });
    const read = controller.expectOne('/api/profile');
    const upload = controller.expectOne('/other-upload');
    expect(read.request.body).toBeNull();
    expect(upload.request.body).toBe(form);
    read.flush({});
    upload.flush({});
  });

  it('reports read failures without sending an incomplete upload', async () => {
    const form = new FormData();
    form.append('image', new File(['image'], 'photo.jpg', { type: 'image/jpeg' }));
    const file = form.get('image') as File;
    vi.spyOn(file, 'arrayBuffer').mockRejectedValue(new Error('read failed'));
    const response = firstValueFrom(http.post('/api/posts', form));
    const rejection = expect(response).rejects.toThrow(
      'Nie udało się odczytać pliku. Wybierz go ponownie.',
    );
    controller.expectOne('/api/auth/csrf').flush({ token: 'test-token' });
    await rejection;
    controller.expectNone('/api/posts');
  });
});
