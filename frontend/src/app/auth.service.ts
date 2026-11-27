import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, retry, tap, timeout } from 'rxjs';
import { transientHttpRetryDelay } from './transient-http-retry';
import { AccountSettings, Profile } from './social.models';

const SESSION_ATTEMPT_TIMEOUT_MS = 1_500;
const SESSION_CHECK_TIMEOUT_MS = 4_000;

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  readonly currentUser = signal<Profile | null>(null);

  initialize(): Observable<Profile> {
    return this.http
      .get<Profile>('/api/auth/me')
      .pipe(
        timeout({ first: SESSION_ATTEMPT_TIMEOUT_MS }),
        retry({ count: 1, delay: transientHttpRetryDelay }),
        timeout({ first: SESSION_CHECK_TIMEOUT_MS }),
        tap((user) => this.currentUser.set(user)),
      );
  }

  login(username: string, password: string): Observable<Profile> {
    return this.http
      .post<Profile>('/api/auth/login', { username, password })
      .pipe(tap((user) => this.currentUser.set(user)));
  }

  register(
    username: string,
    email: string,
    password: string,
    displayName: string,
  ): Observable<Profile> {
    return this.http
      .post<Profile>('/api/auth/register', { username, email, password, displayName })
      .pipe(tap((user) => this.currentUser.set(user)));
  }

  getAccountSettings(): Observable<AccountSettings> {
    return this.http.get<AccountSettings>('/api/auth/account');
  }

  updateAccountSettings(
    username: string,
    email: string,
    currentPassword: string,
  ): Observable<AccountSettings> {
    return this.http.put<AccountSettings>('/api/auth/account', { username, email, currentPassword });
  }

  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return this.http.put<void>('/api/auth/password', { currentPassword, newPassword });
  }

  logout(): Observable<void> {
    return this.http.post<void>('/api/auth/logout', {}).pipe(tap(() => this.currentUser.set(null)));
  }
}
