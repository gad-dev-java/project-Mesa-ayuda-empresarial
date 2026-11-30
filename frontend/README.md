# Frontend de mesa de ayuda

Angular 21 y `keycloak-js` implementan HU-01. El navegador usa Authorization Code con PKCE; el token se conserva en memoria. La aplicación consulta `GET /api/v1/session` para mostrar la navegación por rol. La autorización final está en Spring Security.

Consulta [`docs/hu-01-local.md`](../docs/hu-01-local.md) para iniciar Keycloak, gateway y servicios. Desde esta carpeta:

```powershell
npm ci
npm start
npm test -- --watch=false
npm run build
npm run format:check
```

El entorno local usa `http://localhost:8081` para Keycloak y `http://localhost:8080` para el gateway. Al expirar el JWT, se descarta y se solicita un nuevo inicio de sesión.
