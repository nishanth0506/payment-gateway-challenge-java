# Payment Gateway

Spring Boot implementation of the Checkout.com payment gateway challenge. Merchants can process a
card payment through the (simulated) acquiring bank and look it up again later.

## Running it

You need Docker, and JDK 17+ if you want to run from source.

```bash
docker compose up                              # bank simulator only
./gradlew bootRun                              # gateway on :8090, talks to the simulator on :8080

docker compose --profile gateway up --build    # or run both in containers

./gradlew build                                # compile + all tests (the e2e test needs Docker)
```

Swagger UI: http://localhost:8090/swagger-ui/index.html

```bash
curl -i -X POST localhost:8090/payments -H 'Content-Type: application/json' -d '{
  "card_number": "2222405343248877", "expiry_month": 4, "expiry_year": 2030,
  "currency": "GBP", "amount": 1050, "cvv": "123" }'
```

## API

`POST /payments`

```json
{
  "card_number": "2222405343248877",
  "expiry_month": 4,
  "expiry_year": 2030,
  "currency": "GBP",
  "amount": 1050,
  "cvv": "123"
}
```

- Authorized / Declined: `201 Created` with a `Location` header and the payment below.
- Rejected (failed validation, bank is not called): `400` with `status: Rejected` and a list of
  errors, one per invalid field.
- Bank unavailable: `502` with a `message`. Nothing is stored.

`GET /payments/{id}` returns `200` with the payment, or `404` if it doesn't exist.

```json
{
  "id": "829c83dc-399a-43de-8561-59a3bab4c503",
  "status": "Authorized",
  "card_number_last_four": "8877",
  "expiry_month": 4,
  "expiry_year": 2030,
  "currency": "GBP",
  "amount": 1050
}
```

## Design

The request flows `controller -> service -> AcquiringBank`, then the result is saved via
`PaymentsRepository`. Both of those are interfaces, with `BankSimulatorClient` and
`InMemoryPaymentsRepository` as the implementations, so swapping in a real bank or database
doesn't touch the service.

Some decisions worth calling out:

- Validation is done with Bean Validation annotations on `PostPaymentRequest`, plus one custom
  constraint for the expiry date since it needs both fields. All errors are returned together.
- A declined payment still returns 201. The payment was created, it just wasn't authorised; the
  outcome is in `status`.
- If the bank fails (503, timeout, etc.) we return 502 and don't retry. Retrying an
  authorisation without idempotency could charge someone twice.
- The full card number and CVV are never stored or returned, and `toString()` on the request
  objects leaves them out so they can't end up in logs.
- `Payment` is used both as the stored record and the response body. The template had two
  identical response classes so I merged them.
- JSON is snake_case everywhere to match the bank API.
- The bank client has a 2s connect / 10s read timeout.
- Current time comes from an injected `Clock` so the expiry tests are deterministic.

## Assumptions

- A card is valid until the end of its expiry month, so e.g. 12/2026 is accepted during
  December 2026.
- Only USD, GBP and EUR are supported.
- Amount is in minor units (`1050` = 10.50) and is passed to the bank and returned unchanged.
  All three supported currencies have 2 decimal places, so no per-currency conversion is needed.
- Amount must be a JSON integer greater than 0. `10.5`, `10.0` and `"1050"` are rejected rather
  than truncated or converted. The maximum is 2,147,483,647 (about 21.4 million in major units).
- `card_number_last_four` is a string so leading zeros aren't lost.
- No Luhn check, since it wasn't asked for and the bank validates the card anyway.
- No auth or per-merchant separation of payments.
- In-memory storage is fine (as stated in the brief), so data is lost on restart.

## Observability

- Logs include `traceId`/`spanId` on every line. In the Docker image they're JSON (ECS format)
  so they can go straight into a log aggregator.
- Tracing uses Micrometer with the OpenTelemetry bridge, so the trace is propagated to the bank
  call. Nothing is exported yet; that needs an OTLP exporter added.
- `/actuator/prometheus` exposes `gateway_payments_total` by status (Authorized / Declined /
  Rejected), along with Spring's `http_server_requests` and `http_client_requests` metrics for
  latency and errors on our API and on the bank.
- `/actuator/health/liveness` and `/actuator/health/readiness` for probes. I deliberately didn't
  tie readiness to the bank, so a bank outage doesn't stop us serving GETs.

## Tests

- `FutureExpiryDateValidatorTest`, `PaymentGatewayServiceTest`, `InMemoryPaymentsRepositoryTest`:
  plain unit tests.
- `BankSimulatorClientTest`: checks the exact JSON we send the bank (e.g. `expiry_date` as
  `04/2030`) and how bank errors are handled, using `MockRestServiceServer`.
- `PaymentGatewayControllerTest`: `@WebMvcTest` covering status codes, response shape and each
  validation rule.
- `PaymentGatewayEndToEndTest`: starts the real Mountebank simulator with Testcontainers and runs
  the full flow against it, for every card ending (odd = Authorized, even = Declined, 0 = bank
  error -> 502). Skipped if Docker isn't running.
