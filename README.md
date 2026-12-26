# Reservation Platform

- [Reservation Platform](#reservation-platform)
    - [Tech stack](#tech-stack)
    - [Status](#status)
    - [Architecture](#architecture)
    - [Plan](#plan)
    - [Postman collection](#postman-collection)
    - [Limitations](#limitations)
    - [Getting started](#getting-started)
        - [Running with Docker](#running-with-docker)
            - [Requirements](#requirements)
            - [Configuration](#configuration)
            - [Start](#start)
            - [Checking that everything works](#checking-that-everything-works)
            - [Quick test](#quick-test)
            - [Stopping](#stopping)
            - [Running the services without Docker (development)](#running-the-services-without-docker-development)
            - [Troubleshooting](#troubleshooting)
    - [Services](#services)
        - [Resource](#resource)
        - [Booking](#booking)
    - [API](#api)
        - [Endpoints](#endpoints)
            - [GET /api/resources](#get-apiresources)
                - [Example Request](#example-request)
                - [Example Response](#example-response)
                - [Status Codes](#status-codes)
            - [POST /api/resources](#post-apiresources)
                - [Request Body](#request-body)
                - [Example Request](#example-request-1)
                - [Example Response](#example-response-1)
                - [Status Codes](#status-codes-1)
            - [GET /api/resources/{id}](#get-apiresourcesid)
                - [Example Request](#example-request-2)
                - [Example Response](#example-response-2)
                - [Status Codes](#status-codes-2)
            - [PUT /api/resources/{id}](#put-apiresourcesid)
                - [Example Request](#example-request-3)
                - [Example Response](#example-response-3)
                - [Status Codes](#status-codes-3)
            - [DELETE /api/resources/{id}](#delete-apiresourcesid)
                - [Example Request](#example-request-4)
                - [Status Codes](#status-codes-4)
            - [POST /api/bookings](#post-apibookings)
                - [Request Body](#request-body-1)
                - [Example Request](#example-request-5)
                - [Example Response](#example-response-4)
                - [Status Codes](#status-codes-5)
            - [GET /api/bookings](#get-apibookings)
                - [Example Request](#example-request-6)
                - [Example Response](#example-response-5)
                - [Status Codes](#status-codes-6)
            - [DELETE /api/bookings/{id}](#delete-apibookingsid)
                - [Example Request](#example-request-7)
                - [Status Codes](#status-codes-7)
            - [POST /api/bookings/{id}/confirm](#post-apibookingsidconfirm)
                - [Example Request](#example-request-8)
                - [Example Response](#example-response-6)
                - [Status Codes](#status-codes-8)
    - [Design decisions](#design-decisions)
    - [Tests](#tests)

[![CI](https://github.com/kamiliano1/reservation/actions/workflows/ci.yml/badge.svg)](https://github.com/kamiliano1/reservation/actions/workflows/ci.yml)

Reservation Platform is a microservice-based system for booking places such as courts, rooms and desks.
User can book an available resource.

## Tech stack

Java 21, Spring Boot 4, PostgreSQL, Spring Data JPA/Hibernate, Maven, Lombok, Flyway, Docker Compose, Testcontainers.

## Status

- Resource service is completed.
- Booking service is completed.
- Docker compose is completed.

## Architecture

```mermaid
flowchart TD
    Client[Postman / client]
    Resource[resource-service :8081]
    Booking[booking-service :8082]

    subgraph PG[Postgres :5432]
        RDB[(resource_db)]
        BDB[(booking_db)]
    end

    Client --> Resource
    Client --> Booking
    Booking -->|GET /api/resources/id| Resource
    Resource --> RDB
    Booking --> BDB
```

One Postgres instance with two databases is a simplification for this project. Each service owns its database and there
are no foreign keys between them.

## Plan

- [x] Postman collection for both `resource` and `booking` services
- [x] GitHub Actions
- [ ] Login using Keycloak, `userId` will be taken from the token, and only the owner will be able to cancel the
  reservation
- [ ] API gateway
- [ ] Availability endpoint `GET /api/bookings/availability`, returns the available time slots for the specified
  resource on
  the specified date
- [ ] Kafka with outbox:
    - Other services receive events regarding reservations.
    - The outbox: reservation status changes, and the event are recorded in a single transaction. In the event of an
      application failure, the event will not be lost.
    - The scheduled task sends any rows that were not sent and changes their status to `sent`. This guarantees that
      messages are sent at least once.
    - The recipient may receive duplicates.

## Postman collection

To test all endpoints, there is a Postman collection in the `docs/postman/collection.json` folder. It contains 11 items
that test both the `booking` and `resource` services. Simply import it and run it in Postman. Environment variables are
already implemented, so no additional configuration is required. For proper operation, both services must be running.

## Limitations

- Booking
    - UserId comes from Request, not Keycloak
    - Everyone can cancel other booking
    - Booking must end before 24:00 the same day
    - After TTL 15 minutes Pending booking is switching to EXPIRED and reservation is again available
    - Default values: `booking.pending-ttl: 15m`, `booking.expiration-interval: 60s`
    - When booking the same date multiple times, a delay may occur due to a detected deadlock
      `concurrencyBookingSameTerm` with `@RepeatedTest(10)`
    - `Resource` has no blocking, so two concurrent `PUT` calls may overwrite each other
    - Everyone can see other bookings, no authorization required
    - PUT changes the resource's hours and timezone without checking existing reservations
    - Default booking sort `startTime` and `id` only works when the customer does not specify a sort value

## Getting started

Requirements: Java 21, Docker, Maven.
Working Resource Service address: `RESOURCE_SERVICE_URL`

- Download or clone repository `git clone https://github.com/kamiliano1/reservation.git`

### Running with Docker

#### Requirements

- Docker Desktop is the only requirement (Java and Maven are not needed, the services are built inside Docker).

#### Configuration

- Copy `.env.example` to `.env`:
    - Windows: `copy .env.example .env`
    - Linux/Mac: `cp .env.example .env`
- Set `POSTGRES_USER` and `POSTGRES_PASSWORD`. The `.env` file is not committed to the repository because it holds
  sensitive data.

#### Start

- In the repository root (the directory with `docker-compose.yaml`) run:

```bash
docker compose up -d --build
```

- The first run takes longer because dependencies have to be downloaded. The `-d` flag runs the containers in the
  background.

#### Checking that everything works

- `resource-service` runs on port 8081, `booking-service` on 8082 and `Postgres` on 5432.
- `docker compose ps` should show the database as `healthy`.
- `docker compose logs -f booking` follows the logs of `booking-service`.

#### Quick test

Run the commands from the repository root. The request bodies are stored in `docs/requests/`. You can also send them
with Postman. In Windows PowerShell use `curl.exe` instead of `curl` (plain `curl` is an alias for a different command).

**1. Create a resource**

Postman: `POST http://localhost:8081/api/resources`

```json
{
  "name": "Conference Room",
  "type": "MEETING_ROOM",
  "hourlyPrice": 100.0,
  "openTime": "10:00",
  "closeTime": "15:00",
  "timezone": "UTC"
}
```

curl:

```bash
curl -X POST http://localhost:8081/api/resources -H "Content-Type: application/json" --data @docs/requests/create-resource.json
```

**2. Book the resource**

Use the `id` returned in the previous response as `resourceId` and a date in the future. The booking must fit in the
opening hours of the resource, in the resource's time zone.

Postman: `POST http://localhost:8082/api/bookings`

```json
{
  "userId": "John",
  "resourceId": 1,
  "startTime": "2029-01-01T11:00:00Z",
  "endTime": "2029-01-01T12:00:00Z"
}
```

curl:

```bash
curl -X POST http://localhost:8082/api/bookings -H "Content-Type: application/json" --data @docs/requests/create-booking.json
```

**3. Confirm the booking**

Replace `1` in the URL with the `id` of the booking returned in step 2. The request has no body.

Postman: `POST http://localhost:8082/api/bookings/1/confirm`

curl:

```bash
curl -X POST http://localhost:8082/api/bookings/1/confirm
```

#### Stopping

- `docker compose down` stops and removes the containers. The data is kept.
- `docker compose down -v` stops and removes the containers. **The data is DELETED.**

#### Running the services without Docker (development)

- Start only the database:

```bash
docker compose up -d postgres
```

- Set `POSTGRES_USER` and `POSTGRES_PASSWORD` to the same values that Postgres uses:
    - Windows (PowerShell): `$env:POSTGRES_USER="..."; $env:POSTGRES_PASSWORD="..."`
    - Linux/Mac: `export POSTGRES_USER=...` and `export POSTGRES_PASSWORD=...` (one per line)
- When you run the services from the IDE, set the same variables in the Run Configuration.
- `application.yaml` points to `localhost`. When the services run in Docker, this value is overridden by the
  `SPRING_DATASOURCE_URL` variable set for each service in `docker-compose.yaml`.

#### Troubleshooting

- Port 5432 is already in use: another Postgres is probably running on your computer.
- `init.sql` runs only on an empty volume. If `booking_db` or `resource_db` is missing, run `docker compose down -v`
  and start again (this deletes the data).
- After changing `docker-compose.yaml`, use `docker compose up -d` (a plain `restart` does not apply the changes).

## Services

### Resource

- Using service user can create resource for further booking

### Booking

- Booking must be in resource opening time included Resource timezone.

## API

Resource URL: http://localhost:8081
Booking URL: http://localhost:8082

### Endpoints

#### GET /api/resources

Get all resources

##### Example Request

```bash
curl -X GET http://localhost:8081/api/resources
```

##### Example Response

```json
[
  {
    "id": 62,
    "name": "Tennis Court 1",
    "type": "TENNIS_COURT",
    "hourlyPrice": 100,
    "openTime": "11:00:00",
    "closeTime": "15:00:00",
    "timezone": "Europe/Warsaw"
  }
]
```

##### Status Codes

| Status | Meaning         |
|--------|-----------------|
| 200    | Resources found |

#### POST /api/resources

Create a new resource.

##### Request Body

| Parameter   | Type      | Required | Description                                                            |
|-------------|-----------|----------|------------------------------------------------------------------------|
| name        | string    | Yes      | Full display name                                                      |
| type        | enum      | Yes      | `TENNIS_COURT`, `MEETING_ROOM`, `DESK`, `FITNESS_ROOM`                 |
| hourlyPrice | Decimal   | Yes      | Price for one hour                                                     |
| openTime    | LocalTime | Yes      | Opening time for resource                                              |
| closeTime   | LocalTime | Yes      | Closing time for resource                                              |
| timezone    | string    | Yes      | Timezone for resource, timezone name must be valid without time +01:00 |

##### Example Request

```bash
curl -X POST http://localhost:8081/api/resources \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Conference Room",
    "type": "MEETING_ROOM",
    "hourlyPrice": 100.0,
    "openTime": "10:00",
    "closeTime": "15:00",
    "timezone": "UTC"
}'
```

```bash
curl -X POST http://localhost:8081/api/resources -H "Content-Type: application/json" --data @docs/requests/create-resource.json
```

##### Example Response

```http
Location: http://localhost:8081/api/resources/1
```

```json
{
  "id": 1,
  "name": "Conference Room",
  "type": "MEETING_ROOM",
  "hourlyPrice": 100.0,
  "openTime": "10:00:00",
  "closeTime": "15:00:00",
  "timezone": "UTC"
}
```

##### Status Codes

| Status | Meaning             |
|--------|---------------------|
| 201    | Resource created    |
| 400    | Wrong data provided |

```json
{
  "detail": "Opening time must be before close time",
  "instance": "/api/resources",
  "status": 400,
  "title": "Bad Request"
}
```

```json
{
  "detail": "Validation failed",
  "instance": "/api/resources",
  "status": 400,
  "title": "Bad Request",
  "errors": {
    "name": "must not be blank"
  }
}
```

#### GET /api/resources/{id}

Get resource

##### Example Request

```bash
curl -X GET http://localhost:8081/api/resources/1
```

##### Example Response

```json
{
  "id": 4,
  "name": "Conference Room",
  "type": "MEETING_ROOM",
  "hourlyPrice": 100.0,
  "openTime": "10:00:00",
  "closeTime": "15:00:00",
  "timezone": "UTC"
}
```

##### Status Codes

| Status | Meaning            |
|--------|--------------------|
| 200    | Resource found     |
| 404    | Resource not found |

#### PUT /api/resources/{id}

Update an existing resource.

- [Reservation Platform](#reservation-platform)
    - [Tech stack](#tech-stack)
    - [Status](#status)
    - [Architecture](#architecture)
    - [Plan](#plan)
    - [Postman collection](#postman-collection)
    - [Limitations](#limitations)
    - [Getting started](#getting-started)
        - [Running with Docker](#running-with-docker)
            - [Requirements](#requirements)
            - [Configuration](#configuration)
            - [Start](#start)
            - [Checking that everything works](#checking-that-everything-works)
            - [Quick test](#quick-test)
            - [Stopping](#stopping)
            - [Running the services without Docker (development)](#running-the-services-without-docker-development)
            - [Troubleshooting](#troubleshooting)
    - [Services](#services)
        - [Resource](#resource)
        - [Booking](#booking)
    - [API](#api)
        - [Endpoints](#endpoints)
            - [GET /api/resources](#get-apiresources)
                - [Example Request](#example-request)
                - [Example Response](#example-response)
                - [Status Codes](#status-codes)
            - [POST /api/resources](#post-apiresources)
                - [Request Body](#request-body)
                - [Example Request](#example-request-1)
                - [Example Response](#example-response-1)
                - [Status Codes](#status-codes-1)
            - [GET /api/resources/{id}](#get-apiresourcesid)
                - [Example Request](#example-request-2)
                - [Example Response](#example-response-2)
                - [Status Codes](#status-codes-2)
            - [PUT /api/resources/{id}](#put-apiresourcesid)
                - [Example Request](#example-request-3)
                - [Example Response](#example-response-3)
                - [Status Codes](#status-codes-3)
            - [DELETE /api/resources/{id}](#delete-apiresourcesid)
                - [Example Request](#example-request-4)
                - [Status Codes](#status-codes-4)
            - [POST /api/bookings](#post-apibookings)
                - [Request Body](#request-body-1)
                - [Example Request](#example-request-5)
                - [Example Response](#example-response-4)
                - [Status Codes](#status-codes-5)
            - [GET /api/bookings](#get-apibookings)
                - [Example Request](#example-request-6)
                - [Example Response](#example-response-5)
                - [Status Codes](#status-codes-6)
            - [DELETE /api/bookings/{id}](#delete-apibookingsid)
                - [Example Request](#example-request-7)
                - [Status Codes](#status-codes-7)
            - [POST /api/bookings/{id}/confirm](#post-apibookingsidconfirm)
                - [Example Request](#example-request-8)
                - [Example Response](#example-response-6)
                - [Status Codes](#status-codes-8)
    - [Design decisions](#design-decisions)
    - [Tests](#tests)

| Parameter   | Type      | Required | Description                                                            |
|-------------|-----------|----------|------------------------------------------------------------------------|
| name        | string    | Yes      | Full display name                                                      |
| type        | enum      | Yes      | `TENNIS_COURT`, `MEETING_ROOM`, `DESK`, `FITNESS_ROOM`                 |
| hourlyPrice | Decimal   | Yes      | Price for one hour                                                     |
| openTime    | LocalTime | Yes      | Opening time for resource                                              |
| closeTime   | LocalTime | Yes      | Closing time for resource                                              |
| timezone    | string    | Yes      | Timezone for resource, timezone name must be valid without time +01:00 |

##### Example Request

```bash
curl -X PUT http://localhost:8081/api/resources/1 \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Conference Room Updated",
    "type": "MEETING_ROOM",
    "hourlyPrice": 120.0,
    "openTime": "11:00",
    "closeTime": "16:00",
    "timezone": "UTC"
}'
```

```bash
curl -X PUT http://localhost:8081/api/resources/1 -H "Content-Type: application/json" --data @docs/requests/update-resource.json
```

##### Example Response

```json
{
  "id": 1,
  "name": "Conference Room Updated",
  "type": "MEETING_ROOM",
  "hourlyPrice": 120.0,
  "openTime": "11:00:00",
  "closeTime": "16:00:00",
  "timezone": "UTC"
}
```

##### Status Codes

| Status | Meaning             |
|--------|---------------------|
| 200    | Resource updated    |
| 400    | Wrong data provided |
| 404    | Resource not found  |

#### DELETE /api/resources/{id}

Soft delete of existing resource

##### Example Request

```bash
curl -X DELETE http://localhost:8081/api/resources/1
```

##### Status Codes

| Status | Meaning            |
|--------|--------------------|
| 204    | Resource deleted   |
| 404    | Resource not found |

#### POST /api/bookings

Create a new booking.

##### Request Body

| Parameter  | Type    | Required | Description                                                 |
|------------|---------|----------|-------------------------------------------------------------|
| userId     | string  | Yes      | userId now is from Request, in future will be from Keycloak |
| resourceId | Long    | Yes      | ResourceId                                                  |
| startTime  | Instant | Yes      | Beginning of booking                                        |
| endTime    | Instant | Yes      | Ending of booking                                           |

##### Example Request

```bash
curl -X POST http://localhost:8082/api/bookings \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "John",
    "resourceId": 1,
    "startTime": "2029-01-01T11:00:00Z",
    "endTime": "2029-01-01T12:00:00Z"
}'
```

```bash
curl -X POST http://localhost:8082/api/bookings -H "Content-Type: application/json" --data @docs/requests/create-booking.json
```

##### Example Response

```http
Location: http://localhost:8082/api/bookings/1
```

```json
{
  "id": 2,
  "resourceId": 1,
  "userId": "John",
  "startTime": "2029-01-01T11:00:00Z",
  "endTime": "2029-01-01T12:00:00Z",
  "status": "PENDING"
}
```

##### Status Codes

| Status | Meaning                           |
|--------|-----------------------------------|
| 201    | Booking created                   |
| 400    | Wrong data provided               |
| 404    | Resource not found                |
| 409    | Already booked in this time range |
| 503    | Resource service is unavailable   |

```json
{
  "detail": "Resource is already booked in this time range",
  "instance": "/api/bookings",
  "status": 409,
  "title": "Conflict"
}
```

```json
{
  "detail": "Validation failed",
  "instance": "/api/bookings",
  "status": 400,
  "title": "Bad Request",
  "errors": {
    "resourceId": "must not be null"
  }
}
```

```json
{
  "detail": "Booked reservation must start and end at the same day",
  "instance": "/api/bookings",
  "status": 400,
  "title": "Bad Request"
}
```

#### GET /api/bookings

Search for existing reservations based on the specified parameters. If no parameters are provided, all reservations are
displayed.
Reservations are displayed in `content`. Invalid values specified for `page` and `size` are automatically corrected to
their default values without displaying a message.

| Parameters | Meaning                                                                                                        |
|------------|----------------------------------------------------------------------------------------------------------------|
| status     | Allowed values: `PENDING`, `CONFIRMED`, `CANCELLED`, `EXPIRED`                                                 |
| resourceId | ResourceId                                                                                                     |
| userId     | userId                                                                                                         |
| page       | active page, `0` is default                                                                                    |
| size       | size of current response, `20` is default                                                                      |
| sort       | Response can be sorted `id`, `startTime`, `endTime`, `status`. Default sorting is by `startTime` and next `id` |

##### Example Request

```bash
curl -X GET http://localhost:8082/api/bookings
```

```bash
curl -X GET -G http://localhost:8082/api/bookings -d userId=John -d resourceId=1 -d status=CONFIRMED -d page=0 -d size=2 -d sort=id
```

##### Example Response

```json
{
  "content": [
    {
      "id": 1,
      "resourceId": 1,
      "userId": "John",
      "startTime": "2029-01-01T11:00:00Z",
      "endTime": "2029-01-01T12:00:00Z",
      "status": "CONFIRMED"
    }
  ],
  "page": {
    "size": 20,
    "number": 0,
    "totalElements": 1,
    "totalPages": 1
  }
}
```

##### Status Codes

| Status | Meaning                                                      |
|--------|--------------------------------------------------------------|
| 200    | Request successful                                           |
| 400    | Provided wrong value for field. Check detail for information |

```json
{
  "detail": "Provided wrong value 'APPROVED' for field: 'status'. Allowed values: PENDING, CONFIRMED, CANCELLED, EXPIRED.",
  "instance": "/api/bookings",
  "status": 400,
  "title": "Bad Request"
}
```

```json
{
  "detail": "Provided wrong 'sort' field: 'bookingName'. Allowed sort fields: startTime, endTime, status, id.",
  "instance": "/api/bookings",
  "status": 400,
  "title": "Bad Request"
}
```

#### DELETE /api/bookings/{id}

Cancels a booking.
The row is not deleted: its status changes to CANCELLED and the time slot becomes free

##### Example Request

```bash
curl -X DELETE http://localhost:8082/api/bookings/1
```

##### Status Codes

| Status | Meaning                                                       |
|--------|---------------------------------------------------------------|
| 204    | Booking cancelled                                             |
| 404    | Booking not found                                             |
| 409    | Booking can't be Cancelled if has Cancelled or Expired status |

#### POST /api/bookings/{id}/confirm

Confirms a booking. Only bookings in PENDING status can be confirmed.
POST is used because this is a named action with its own business rule, not a general edit of the resource

##### Example Request

```bash
curl -X POST http://localhost:8082/api/bookings/1/confirm
```

##### Example Response

```json
{
  "id": 1,
  "resourceId": 1,
  "userId": "John",
  "startTime": "2029-01-01T11:00:00Z",
  "endTime": "2029-01-01T12:00:00Z",
  "status": "CONFIRMED"
}
```

##### Status Codes

| Status | Meaning                       |
|--------|-------------------------------|
| 200    | Booking confirmed             |
| 404    | Booking not found             |
| 409    | Booking is not Pending status |

```json
{
  "detail": "Booking cannot be confirmed in status: CONFIRMED",
  "instance": "/api/bookings/27/confirm",
  "status": 409,
  "title": "Conflict"
}
```

```json
{
  "detail": "Booking with id: 77 not found",
  "instance": "/api/bookings/77/confirm",
  "status": 404,
  "title": "Not Found"
}
```

## Design decisions

- **Database-level protection.** Data is protected in the database as well, not only in the API. Required columns are
  `NOT NULL`, and `hourly_price` must be greater than or equal to 0 (a price of 0 is allowed, for example for promotions
  or events). The constraint `CONSTRAINT chk_hours CHECK (close_time > open_time)` rejects invalid opening hours. The
  test `throwWhenResourceSaveUsingRepositoryWithWrongHours` confirms that the database itself rejects such data, even
  when the API is bypassed.
- **Soft delete.** A deleted resource is not removed from the database. Its `active` column is changed from `true` to
  `false`. Data related to the resource, such as historical reservations, is kept.
- **The client cannot set the id.** `ResourceRequest` has no `id` field, so the client cannot choose it. The database
  generates it. This prevents overwriting an existing record. The `createdAt` and `updatedAt` timestamps are also
  generated automatically.
- **Tests use a real PostgreSQL database.** Testcontainers starts a PostgreSQL container, and the database is cleaned
  before each test. This gives more confidence that the code behaves the same way on a real database.
- **`spring.jpa.hibernate.ddl-auto=validate`.** At every startup Hibernate checks that table and column names and types
  match the entities. If they do not, the application does not start, so the problem is visible immediately and not
  later, when data is being saved. Hibernate only validates the schema, while Flyway changes it through migrations.
- **No overlapping bookings**. Using `EXCLUDE USING gist` it rejects overlapping `PENDING` and `CONFIRMED` bookings
  for the same resource. With `[)`, the 10:00–11:00 and 11:00–12:00 bookings do not overlap. If a violation occurs,
  the client receives a `409` error message.
- **Optimistic lock** using `@Version`. We assume that conflicts happens rarely, hence the name `optimistic`; the
  records are not locked. A conflict occurs, for example, when two requests confirm the same booking at the same time.
  The client receives `409` error.
- **Bulk expiration update**. Expiring `PENDING` bookings is a bulk update that bypasses Hibernate, so the query
  increments version itself.
- **Deadlock**. Concurrent booking creation for the same resource and same time, may cause deadlock and service return
  exception with error code `409`.
- **Own exceptions**. A violation of business rules—such as providing incorrect opening hours—has its own exception with
  a message for the customer and code `400` instead of an `IllegalArgumentException`.
- **Timezone**. Requests are received as `Instant`; the resource has a time zone identifier, e.g., `Europe/Warsaw`, and
  opening hours specified as `LocalTime`. The service converts `Instant` to the time in the resource's time zone, and a
  comparison with the opening hours is then performed.
- **Automatic expiration**. After `TTL`, default `15m`, bookings with `PENDING` status are switched to `EXPIRED`
- **Stable sorting**. Search always adds `id` as the last sort element. The records are not duplicated and do not
  disappear between pages.

## Tests

To run the tests, execute `mvn test` in the `resource` directory.
To start booking test run `mvn test` in the `booking` directory.
Docker must be running, because Testcontainers starts a PostgreSQL container for the tests. No environment variables or
`.env` file are needed to run the tests

Test groups in `resource`:

- **Create and read:** a resource is created and can be found by its id.
- **Hours validation:** invalid opening hours return an error, both when creating and when updating a resource.
- **Soft delete:** a deleted resource is not returned by `findById` and does not appear in the list of resources.
- **Update:** the data of an existing resource is updated, and updating a missing or deleted resource returns an error.
- **Database constraints:** saving invalid data directly through the repository (bypassing the service) is rejected by
  the database.
- **Timezone validation:** validate timezone for given resource
- **Http:** The tests verify the correct response code whether the data entered is correct or incorrect. Additionally,
  the response is verified to ensure it is correct based on the data provided. When creating a resource, the contents of
  the “Location” field are also verified.

Test groups in `booking`:

- **Create:** a booking is created.
- **Time validation:** Check for time compatibility based on the assigned resource and whether the reservation falls
  within a single day.
- **Status validation:** Check if booking status is correct for further booking.
- **Timezone validation:** Check whether the booking date, including the time zone, is included in the resource opening
  hours.
- **Booking expiration:** Check if booking with status `PENDING` expired after `TTL`, 15 minutes.
- **Concurrent case:** Check if only 1 booking is confirmed with 20 threads. Delay might occur with booking the same
  request `concurrencyBookingSameTerm` with `RepeatTest()` more than 1
- When confirming multiple reservations simultaneously, one reservation is marked as `CONFIRMED`, and the same
  reservation date is created multiple times, one reservation will be successful and the rest will return a `409` error.
- **Booking search:** Check booking search with given parameters and validate pagination.
- **Optimistic Locking:** Check the optimistic locking
- **Http:** The tests verify the correct response code whether the data entered is correct or incorrect. Additionally,
  the response is verified to ensure it is correct based on the data provided. When creating a reservation,
  the contents of the “Location” field are also verified. Reservations are sorted by `startTime` and then by `id`.
