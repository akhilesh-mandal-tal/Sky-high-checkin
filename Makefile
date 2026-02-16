.PHONY: run test test-verbose test-concurrent test-report test-coverage package docker-up docker-down clean

run:
	./mvnw spring-boot:run

test:
	./mvnw test

test-verbose:
	./mvnw test -Dspring.test.logging.level=DEBUG -Dlogging.level.org.testcontainers=INFO

test-concurrent:
	@echo "Running concurrent and load tests with Testcontainers PostgreSQL."
	./mvnw test -Dtest="*Concurrent*" -Dtest="*Load*"

test-report:
	./mvnw surefire-report:report

test-coverage:
	./mvnw jacoco:prepare-agent test jacoco:report

package:
	./mvnw -DskipTests package

docker-up:
	docker compose up --build

docker-down:
	docker compose down

clean:
	./mvnw clean
