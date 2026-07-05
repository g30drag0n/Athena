import { HttpInterceptorFn } from '@angular/common/http';
import { environment } from '../../environments/environment';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const creds = environment.basicAuth;
  if (!creds) return next(req);

  const encoded = btoa(`${creds.username}:${creds.password}`);
  return next(req.clone({
    setHeaders: { Authorization: `Basic ${encoded}` }
  }));
};
