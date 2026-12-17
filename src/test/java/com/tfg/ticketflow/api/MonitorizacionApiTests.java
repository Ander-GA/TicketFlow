package com.tfg.ticketflow.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

/** Prueba HTTP real con H2 aislada y puertos aleatorios, sin depender de Docker. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "management.endpoints.web.exposure.include=health,prometheus",
        "management.endpoint.health.access=read-only",
        "management.endpoint.prometheus.access=read-only",
        "management.endpoint.health.show-details=never",
        "management.health.mail.enabled=false",
        "management.endpoint.health.probes.enabled=true",
        "management.endpoint.health.probes.add-additional-paths=true",
        "management.endpoint.health.group.readiness.include=readinessState,db",
        "management.metrics.distribution.percentiles-histogram.http.server.requests=true"
})
@ActiveProfiles("test")
@TestPropertySource("classpath:application-test.properties")
class MonitorizacionApiTests {

    @LocalServerPort int puertoApi;
    @LocalManagementPort int puertoGestion;

    @Test
    void publicaMetricasSoloEnGestionYMantieneLaAutorizacionDeLaApi() throws Exception {
        assertThat(puertoGestion).isNotEqualTo(puertoApi);
        assertThat(get(puertoApi, "/readyz").statusCode()).isEqualTo(200);
        HttpResponse<String> salud = get(puertoGestion, "/actuator/health");
        assertThat(salud.statusCode()).isEqualTo(200);
        assertThat(salud.body()).contains("UP").doesNotContain("components");

        // Produce al menos una peticion real a un endpoint publico.
        assertThat(get(puertoApi, "/api/v1/eventos").statusCode()).isEqualTo(200);
        assertThat(get(puertoApi, "/api/v1/usuarios/perfil").statusCode()).isEqualTo(401);

        HttpResponse<String> metricas = get(puertoGestion, "/actuator/prometheus");
        assertThat(metricas.statusCode()).isEqualTo(200);
        assertThat(metricas.body()).contains("jvm_memory_used_bytes",
                "http_server_requests_seconds_count", "http_server_requests_seconds_bucket");
        assertThat(get(puertoApi, "/actuator/prometheus").statusCode()).isNotEqualTo(200);
        assertThat(get(puertoGestion, "/actuator/env").statusCode()).isNotEqualTo(200);
    }

    private HttpResponse<String> get(int puerto, String ruta) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .timeout(Duration.ofSeconds(10)).GET().build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
