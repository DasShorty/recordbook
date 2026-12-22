import {HttpEvent, HttpHandlerFn, HttpRequest} from '@angular/common/http';
import {catchError, Observable, switchMap, take, throwError} from 'rxjs';
import {inject} from '@angular/core';
import {AuthenticationService} from '@core/auth/authentication.service';
import {Router} from '@angular/router';
import {UserStore} from '@core/users/state/user.store';

export function validateAuthenticationInterceptor(req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<unknown>> {

  const authenticationService = inject(AuthenticationService);
  const router = inject(Router);
  const userStore = inject(UserStore);

  const handleLogoutAndFlow = (error: any) => {
    userStore.clearActiveUser();
    authenticationService.logout().then();
    router.navigateByUrl('/login').then();
    return throwError(() => error);
  }

  return next(req).pipe(
    catchError(error => {

      // 401 = missing/expired token. 403 means "not allowed" and must not log the user out.
      // The auth endpoints answer 401 themselves (e.g. wrong password), so they are never retried.
      if (!error || error.status !== 401 || /\/authentication\/(login|logout|refresh)$/.test(req.url)) {
        return throwError(() => error);
      }

      return authenticationService.refreshToken().pipe(
        take(1),
        catchError(() => handleLogoutAndFlow(error)),
        switchMap(refreshRes => {

          if (refreshRes?.ok) {
            return next(req);
          }

          return handleLogoutAndFlow(error);
        })
      )

    })
  );

}
