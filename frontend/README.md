# TicketFlow · Frontend Angular

El catálogo público permite buscar eventos por título o ubicación y consultar el detalle, las modalidades, los precios y la disponibilidad de entradas.

## Desarrollo local

Usa Node.js 26 y npm 11. Arranca Spring Boot en el puerto 8080 desde la raíz del repositorio con `mvnw.cmd spring-boot:run` (Windows) o `./mvnw spring-boot:run` (Linux y macOS). Para el perfil local, configura MySQL y el secreto JWT en tu copia de `src/main/resources/application-local.properties`.

Desde `frontend/`, ejecuta:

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
