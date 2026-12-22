# Recordbook

I'm missing some feature, there is a nasty bug and/or looks ugly?
Yeah i probably work on the fix for that, just check here [Roadmap](https://github.com/users/DasShorty/projects/7) ⬅️📃

## Configuration

The backend refuses to start without these environment variables (no defaults, so no known passwords or JWT secret ship with the app):
`JWT_SECRET` (min. 32 characters), `ADMINISTRATOR_PASSWORD`, `DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD`, `FRONTEND_DOMAIN`.
Optional: `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `HTTP_COOKIE_SECURE` (default `true`).

For local development create `backend/src/main/resources/application-dev.properties` (git-ignored) and start with `SPRING_PROFILES_ACTIVE=dev`:

```properties
administrator.password=test
jwt.secret=<at least 32 characters>
spring.datasource.url=jdbc:postgresql://localhost:5432/postgres
spring.datasource.username=root
spring.datasource.password=mysecretpassword
frontend.domain=http://localhost:4200
http.cookie.secure=false
spring.mail.host=localhost
spring.mail.port=1025
```

For `docker-compose-deploy.yml` set `POSTGRES_PASSWORD`, `JWT_SECRET`, `ADMINISTRATOR_PASSWORD`, `FRONTEND_DOMAIN` and `MAIL_HOST` in the environment or an `.env` file.

## Database migrations

The schema is managed by Flyway (`backend/src/main/resources/db/migration`); Hibernate only validates it (`ddl-auto=validate`).
Change the schema by adding a new `V<next>__description.sql`, never by editing an existing one.

An existing production database that was created by the old `ddl-auto=update` is adopted automatically on the first start:
Flyway records it at version 0 and runs `V1__baseline.sql`, which only creates what is missing and never touches existing rows.
Before the first deploy with Flyway, take a backup (`pg_dump -Fc recordbook > recordbook.dump`).

## TODOs
- [ ] Add a way to export the data as CSV
- [ ] Add a way to import data from CSV
- [ ] Add functionality to create new weeks for trainee
- [ ] Set time and categories per day for trainee
- [ ] Fix review page of trainer
