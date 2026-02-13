.PHONY: run test package docker-up docker-down clean

run:
	./mvnw spring-boot:run

test:
	./mvnw test

package:
	./mvnw -DskipTests package

docker-up:
	docker compose up --build

docker-down:
	docker compose down

clean:
	./mvnw clean
