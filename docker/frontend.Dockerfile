# Node solo se usa para compilar Angular.
FROM node:24-bookworm-slim AS build
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# El frontend compilado son archivos estaticos; no necesita Node en ejecucion.
FROM nginx:1.28-alpine
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /frontend/dist/frontend/browser/ /usr/share/nginx/html/
EXPOSE 443
