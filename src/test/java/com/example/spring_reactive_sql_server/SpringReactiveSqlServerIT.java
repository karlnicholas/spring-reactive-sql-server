package com.example.spring_reactive_sql_server;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * End-to-end WebFlux + R2DBC integration test backed by the SQL Server 2025 Testcontainer
 * from {@link TestcontainersConfiguration}. Flyway creates {@code dbo.demoreactive} before
 * the first HTTP request.
 *
 * <p>Named {@code *IT} so default {@code mvn package} / {@code mvn test} stays free of Docker.
 * Run with {@code mvn verify -Pit} or directly from IntelliJ.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class SpringReactiveSqlServerIT {

	@Autowired
	private WebTestClient client;

	@Test
	void createsReadsUpdatesAndDeletesARow() {
		DemoReactiveRow created = client.post()
			.uri("/demoreactive")
			.bodyValue(new DemoReactiveRow(null, "hello"))
			.exchange()
			.expectStatus().isCreated()
			.expectHeader().valueMatches("Location", ".*/demoreactive/\\d+")
			.expectBody(DemoReactiveRow.class)
			.returnResult()
			.getResponseBody();

		client.get()
			.uri("/demoreactive/{id}", created.id())
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.id").isEqualTo(created.id())
			.jsonPath("$.note").isEqualTo("hello");

		client.put()
			.uri("/demoreactive/{id}", created.id())
			.bodyValue(new DemoReactiveRow(null, "updated"))
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.note").isEqualTo("updated");

		client.delete()
			.uri("/demoreactive/{id}", created.id())
			.exchange()
			.expectStatus().isNoContent();

		client.get()
			.uri("/demoreactive/{id}", created.id())
			.exchange()
			.expectStatus().isNotFound();
	}

	@Test
	void rejectsAMissingNote() {
		client.post()
			.uri("/demoreactive")
			.bodyValue(new DemoReactiveRow(null, null))
			.exchange()
			.expectStatus().isBadRequest();
	}

	@Test
	void missingRowIsNotFound() {
		client.get().uri("/demoreactive/{id}", -1).exchange().expectStatus().isNotFound();
		client.delete().uri("/demoreactive/{id}", -1).exchange().expectStatus().isNotFound();
	}

	@Test
	void exposesActuatorHealthAndDiagnostics() {
		client.get()
			.uri("/actuator/health")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.status").isEqualTo("UP");

		client.get()
			.uri("/diagnostics/db")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.authMode").isEqualTo("SqlPassword")
			.jsonPath("$.principal").isNotEmpty()
			.jsonPath("$.databaseName").isNotEmpty()
			.jsonPath("$.spid").isNumber();

		client.get()
			.uri("/diagnostics/pool")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.pooled").isEqualTo(true)
			.jsonPath("$.maxAllocatedSize").isEqualTo(4);

		client.get()
			.uri("/diagnostics/performance")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.enabled").isEqualTo(true)
			.jsonPath("$.activities.STATEMENT_EXECUTE.count").isNumber();

		client.get()
			.uri("/actuator/metrics/r2dbc.mssql.statement.execute")
			.exchange()
			.expectStatus().isOk();
	}

}
