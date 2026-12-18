# User Service (FastAPI)

Standalone Python user-profile service for SoukTn. Keycloak remains responsible
for authentication and credentials; this service stores profile data only.

## Run locally

From `Backend/user-service`:

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
Copy-Item .env.example .env
uvicorn app.main:app --host 0.0.0.0 --port 8081
```

Set `DB_PASSWORD` in `.env` to the local MySQL password. The service uses the
existing `microservice.user_profiles` table and creates the configured
database/table only if they do not exist. Configuration defaults match
`Backend/config-repo/user.yml` and the shared `marketplace` Keycloak realm.
Set `KEYCLOAK_ISSUER_URL`, `EUREKA_SERVER_URL`, and `EUREKA_ENABLED` to
override local integration settings.

After a profile is committed, the service publishes a durable `USER_REGISTERED`
event with routing key `user.registered` to the `marketplace.events` RabbitMQ
exchange. Configure `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, and
`RABBITMQ_PASSWORD` when RabbitMQ is not available at the local defaults.

## Eureka discovery

Start the Eureka server from `Backend/eurekaServer` before starting this
service. The user service registers as `USER` at `http://localhost:8761/eureka`
by default, sends periodic heartbeats, and retries registration if Eureka is
temporarily unavailable. Check the Eureka dashboard at
`http://localhost:8761` and look for the `USER` application. The registered
health URL is `http://localhost:8081/actuator/health`.

## API

- Swagger UI: `http://localhost:8081/docs`
- OpenAPI JSON: `http://localhost:8081/openapi.json`
- Health: `http://localhost:8081/actuator/health`
- `POST /api/users/signup` and `POST /api/users/login` (also `/signin`) are
  public authentication endpoints. Signup provisions the Keycloak account and
  assigns the `CLIENT` realm role.
- `POST /api/users` is an administrator-only profile endpoint; public signup
  should use `/api/users/signup`.
- `GET /api/users/{user_id}`, `PUT /api/users/{user_id}`, and
  `DELETE /api/users/{user_id}` are available to the profile owner or an
  account with the Keycloak realm role `ADMIN`.
- `GET /api/users` is restricted to the Keycloak realm role `ADMIN`.

Use **Authorize** in Swagger with a Keycloak access token for the protected
profile operations. Through the API Gateway, signup and login are public;
profile operations require a token and are limited to the owner or an `ADMIN`.

## Tests

```powershell
python -m pytest
```

Tests use in-memory SQLite and do not require MySQL, Keycloak, or Eureka.
