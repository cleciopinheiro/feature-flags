import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { Session } from './models';

const session = (overrides: Partial<Session> = {}): Session => ({
  token: 'jwt-token',
  expiresAt: new Date(Date.now() + 60_000).toISOString(),
  username: 'admin',
  roles: ['ADMIN'],
  ...overrides,
});

describe('AuthService and authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  function setup(): AuthService {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    return TestBed.inject(AuthService);
  }

  beforeEach(() => localStorage.clear());
  afterEach(() => backend.verify());

  it('stores the session on login and exposes the role', () => {
    const auth = setup();
    auth.login('admin', 'admin').subscribe();

    const req = backend.expectOne('/api/auth/login');
    expect(req.request.body).toEqual({ username: 'admin', password: 'admin' });
    req.flush(session());

    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.isAdmin()).toBe(true);
    expect(JSON.parse(localStorage.getItem('ff.session')!).token).toBe('jwt-token');
  });

  it('ignores an expired stored session', () => {
    localStorage.setItem(
      'ff.session',
      JSON.stringify(session({ expiresAt: new Date(Date.now() - 1000).toISOString() })),
    );
    const auth = setup();

    expect(auth.isAuthenticated()).toBe(false);
    expect(localStorage.getItem('ff.session')).toBeNull();
  });

  it('adds the bearer token to admin API calls only', () => {
    localStorage.setItem('ff.session', JSON.stringify(session({ roles: ['VIEWER'] })));
    const auth = setup();
    expect(auth.isAdmin()).toBe(false);

    http.get('/api/admin/flags').subscribe();
    http.post('/api/auth/login', {}).subscribe();

    expect(backend.expectOne('/api/admin/flags').request.headers.get('Authorization')).toBe(
      'Bearer jwt-token',
    );
    expect(backend.expectOne('/api/auth/login').request.headers.has('Authorization')).toBe(false);
  });

  it('logs out and goes to the login page when the token is rejected', () => {
    localStorage.setItem('ff.session', JSON.stringify(session()));
    const auth = setup();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    http.get('/api/admin/flags').subscribe({ error: () => undefined });
    backend.expectOne('/api/admin/flags').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(auth.isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});
