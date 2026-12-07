# TicketFlow · Frontend Angular
1   `1
El catálogo público permite buscar eventos por título o ubicación y consultar el detalle, las modalidades, los precios y la disponibilidad de entradas.

Las cuentas permiten registrarse, verificar el correo, iniciar sesión, editar el perfil y cambiar la contraseña.

Los compradores pueden solicitar el rol de organizador y consultar el historial. Los administradores pueden revisar las solicitudes pendientes. Los organizadores pueden gestionar sus validadores, que activan su cuenta con un código de un solo uso. Tras una aprobación, el comprador debe iniciar sesión de nuevo para utilizar los permisos de organizador.

En `/organizador/eventos` se gestionan los eventos, las imágenes, los tipos de entrada y el equipo asignado. Los validadores consultan sus eventos publicados desde `/validador/eventos`. Desde «Mi equipo» se pueden suspender, reactivar, archivar y recuperar cuentas.

## Desarrollo local

Usa Node.js 26 y npm 11. Para el perfil local de Spring Boot, configura MySQL y el secreto JWT en tu copia de `src/main/resources/application-local.properties`.

Antes del primer arranque de la Fase 4 con una base MySQL existente, haz una copia de seguridad. Hibernate incorpora la tabla `asignaciones_validadores` y las columnas `estado_validador` y `version_sesion` de `usuarios` con `ddl-auto=update`.

Arranca Spring Boot en el puerto 8080 desde la raíz. En PowerShell, configura la URL de Angular para que los enlaces de verificación abran la pantalla correcta.

```powershell
$env:TICKETFLOW_FRONTEND_URL = 'http://localhost:4200'
.\mvnw.cmd spring-boot:run
```
ng serve --proxy-config src/proxy.conf.json --open

En Bash puedes usar `TICKETFLOW_FRONTEND_URL=http://localhost:4200 ./mvnw spring-boot:run`. En el modo de correo `consola`, Spring Boot escribe el enlace de verificación en el registro local.

Instala las dependencias y arranca Angular desde `frontend/`.

```sh
npm ci
npm start
```

Abre `http://localhost:4200/eventos`. El servidor de desarrollo reenvía `/api/**` a Spring Boot en `http://127.0.0.1:8080`.

## Compilación y pruebas

```sh
npm run build
npm test -- --watch=false
```

La compilación se genera en `dist/`. Para servirla, configura el alojamiento para reenviar `/api/**` a Spring Boot y devolver `index.html` para las rutas de Angular.
