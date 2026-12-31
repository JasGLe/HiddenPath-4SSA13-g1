# HiddenPath domain events (`hiddenpath.events`)

Asynchronous, platform-wide **facts** ("a booking was completed", "a user was suspended") published by
each service on one shared RabbitMQ exchange. Any service may react; the publisher does not know who
listens. This complements the sync OpenFeign calls and the command channels
(`hiddenpath.notifications`, `hiddenpath.mail`), which stay unchanged.

Status: **user-reputation-service publishes and consumes**. booking-service and experience-service do
not publish yet; their events below are the agreed contract (they can be published by hand from the
RabbitMQ UI or Postman for tests).

## 1. Exchange, routing keys, queues

| Item | Value |
|---|---|
| Exchange | `hiddenpath.events` (topic, durable) |
| Dead letters | `hiddenpath.events.dlx` (topic, durable) |
| Routing key | `<aggregate>.<event>.v<major>`, e.g. `booking.completed.v1` (= `type` + `.v` + `version`) |
| Queue | one per consuming service **and purpose**: `<service>.<purpose>`, + `<queue>.dlq` |

- Every service declares the exchange itself (idempotent): start order does not matter.
- Consumers bind to **exact** keys (never `#`), so a new event or a `v2` never surprises them.
- All instances of a service listen on the same queue → RabbitMQ shares the messages between them
  (**competing consumers**). Different services have different queues → each gets its own copy.
- Additive change (new optional field) = same version. Breaking change = `v2`, published **next to** `v1`
  until every consumer moved.

## 2. Envelope (JSON, UTF-8)

```json
{
  "eventId": "3f0c2a8e-…",              // unique, idempotency key
  "type": "booking.completed",
  "version": 1,
  "occurredAt": "2026-12-14T10:00:00Z", // ISO-8601 UTC
  "source": "booking-service",
  "aggregateId": "b1d4…",               // optional: bookingId, userId…
  "payload": { }                        // event specific, ids + few fields, no emails/names
}
```

AMQP properties: `content_type=application/json`, `delivery_mode=2` (persistent), `message_id=eventId`,
`type=<routing key>`. Consumers ignore unknown fields.

## 3. Delivery rules

- **At-least-once.** Publishers should not lose events: user-reputation uses a **transactional outbox**
  (event row written in the same DB transaction as the change, sent by a relay with publisher confirms,
  `FOR UPDATE SKIP LOCKED` so several instances never send the same row).
- **Idempotent consumers.** A consumer records `(eventId, consumer)` in the same transaction as its side
  effect (`processed_event` table, `INSERT … ON CONFLICT DO NOTHING`): a duplicate is skipped.
- **No global ordering.** Consumers compare `occurredAt` with the last applied event and never leave a
  final state (e.g. COMPLETED booking).
- **Failures.** Technical errors: 3 retries (1 s, 2 s, 4 s) then DLQ. Invalid messages (bad JSON, missing
  ids, unknown version): DLQ at once.

## 4. Events

### Published by user-reputation-service

| Routing key | When | Payload |
|---|---|---|
| `user.created.v1` | profile created | `userId` |
| `user.status-changed.v1` | admin change or auto-suspension | `userId`, `previousStatus`, `newStatus` (ACTIVE/SUSPENDED/BANNED), `trigger` (ADMIN/AUTO_REPORT_THRESHOLD), `confirmedReports` (auto-suspension: number of different reporters) |
| `guide.suspended.v1` | a guide is suspended or banned (admin or auto-suspension), with `user.status-changed.v1` | `guideId` (**Keycloak id**), `userId` (`User.id`), `reason` |
| `guide.trust-level-changed.v1` | trust level recomputed and changed | `guideId`, `previousLevel`, `newLevel`, `direction` (UPGRADE/DOWNGRADE), `totalReviews`, `averageRating`, `publishedExperiences` |
| `guide.application-decided.v1` | admin approves/rejects a guide application | `applicationId`, `userId`, `approved`, `guideId` (Keycloak id) |
| `review.created.v1` | review saved | `reviewId`, `experienceId`, `guideId`, `authorId`, `rating` |
| `review.deleted.v1` | review deleted by its author or an admin | `reviewId`, `experienceId`, `guideId`, `authorId` |
| `review.hidden.v1` | an admin confirmed a report on the review: no longer shown or counted | same as `review.deleted.v1` |
| `review.restored.v1` | that confirmation was withdrawn: the review is shown and counted again | same as `review.deleted.v1` |

`userId`/`guideId` = user-reputation `User.id` (same id as `booking.userId`), except in `guide.suspended.v1`:
its `guideId` is the Keycloak id, which is what experience-service stores as `Experience.guideId`.
A guide = approved guide application, or at least one experience known from `experience.*` events.
experience-service consumes `guide.suspended.v1` (`experience.guide-suspended.queue`) and archives the
guide's PUBLISHED experiences. There is no event for the way back: reactivating a guide does not
republish them.

### Consumed by user-reputation-service (contract for booking/experience owners)

| Routing key | Producer | Payload | user-reputation reaction |
|---|---|---|---|
| `booking.confirmed.v1` | booking-service, `confirmBooking` | `bookingId`, `userId`, `experienceId`, `bookingDate`, `numberOfParticipants` | local booking snapshot = CONFIRMED |
| `booking.completed.v1` | booking-service, `validateAttendance` | same | snapshot = COMPLETED → reviewable experiences, traveler profile |
| `booking.cancelled.v1` | booking-service, `cancelBooking` | same + `previousStatus` | snapshot = CANCELLED → traveler reliability |
| `experience.published.v1` | experience-service, status → PUBLISHED | `experienceId`, `guideId`, `title`, `city` | experience snapshot = PUBLISHED, trust level recompute |
| `experience.unpublished.v1` | experience-service, status leaves PUBLISHED | `experienceId`, `guideId` | snapshot = UNPUBLISHED, trust level recompute |
| `experience.deleted.v1` | experience-service, `delete` | `experienceId`, `guideId` | snapshot = DELETED (final), trust level recompute |

user-reputation queues: `user-reputation.booking-events`, `user-reputation.experience-events`,
`user-reputation.review-events` (internal trust recompute), each with `.dlq`.
Until a producer publishes, user-reputation falls back to OpenFeign for users/experiences it has no
snapshot for.

## 5. Suggestions for other services (not implemented, owners decide)

- booking-service: on `user.status-changed.v1` with `newStatus=BANNED`, cancel the traveler's future
  PENDING/CONFIRMED bookings.
- experience-service: on `guide.trust-level-changed.v1` keep a local trust badge for listings; on
  `guide.application-decided.v1` keep the list of approved guides.
- Publishing from a Spring service: `spring-boot-starter-amqp`, declare `hiddenpath.events`, send the
  envelope after commit (`@TransactionalEventListener(AFTER_COMMIT)`) or through an outbox.

## 6. Publish an event by hand (tests)

RabbitMQ UI → Exchanges → `hiddenpath.events` → Publish message: routing key `booking.completed.v1`,
property `content_type = application/json`, payload = an envelope as in §2. Or Postman folder
"12. Async business events (hiddenpath.events)".
