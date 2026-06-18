# Abandoned Cart Recovery System — Solution Design

**Author:** Rushikesh Potdar
**Role / Round:** Staff Engineer — Backend (Case Study)
**Status:** Draft for review

---

## 1. Executive Summary

This document proposes an **event-driven Abandoned Cart Recovery platform** that detects cart abandonment, schedules multi-stage personalized recovery notifications (email / SMS / push) at configurable time offsets, supports rigorous experimentation, and scales to millions of carts per day.

The **goal is recovery (conversion), not the reduction of abandonment**. Abandonment is a natural part of shopping behavior; our job is to bring high-intent users back to complete a purchase, and — critically — to prove that the communication *itself* drove incremental conversions rather than taking credit for purchases that would have happened anyway.

The design deliberately separates **platform concerns** (event ingestion, scheduling, dispatching) from **business concerns** (personalization, experimentation, suppression), so recovery strategies can evolve without touching core infrastructure.

---

## 2. Problem Framing & Assumptions

### 2.1 What "abandoned" means (explicit definition)

A cart is **abandoned** when **all** of the following hold:

1. The user **added or edited** items recently.
2. There has been **no meaningful activity for X minutes** (debounced).
3. **No checkout/purchase** occurred after the last activity.

> **Abandonment is *derived* state, not a stored `cart.status`.** It is computed from *(last meaningful activity, inactivity threshold X, absence of purchase)*. This avoids synchronization races, stale flags, and reconciliation jobs.

### 2.2 Key assumptions (explicit & tunable)

| Area | Assumption | Notes |
|------|-----------|-------|
| Abandonment window **X** | **30 min** | Configurable; tuned via "% notifications canceled" metric |
| Journey offsets | **T1=30 min, T2=1 hr, T3=24 hr** after abandonment | Configurable per experiment |
| Debounce window | **~10 min** | Prevents timer reset on every keystroke/update |
| Channels | Email, SMS, Push | Pluggable via Strategy Pattern |
| Scale | ~10M carts/day, peak 5–10x | Sale days |
| Contact requirement | Email, phone, or push token must exist | Else journey is not scheduled |
| Consistency | **Strong read at dispatch** (cart/purchase state); eventual for analytics | |

### 2.3 External systems named early (out of our ownership)

- **OMS / Payment** — source of truth for purchase completion.
- **Cart Service** — source of truth for cart contents.
- **Identity Service** — guest→user resolution / merge events.
- **Notification providers (ESP/SMS gateway)** — Twilio, SendGrid, FCM, etc.

---

## 3. Requirements

### 3.1 Functional Requirements

| # | Requirement |
|---|-------------|
| FR1 | Detect cart abandonment from cart activity events |
| FR2 | Schedule multi-step recovery notifications at configurable offsets |
| FR3 | Personalize message content from cart context |
| FR4 | Support email / SMS / push channels |
| FR5 | Support **logged-in and guest** users |
| FR6 | Run experiments on timing, content, and channel |
| FR7 | Cancel/suppress notifications on purchase, resumed activity, or opt-out |
| FR8 | Enforce frequency caps, cooldowns, and quiet hours |
| FR9 | Measure recovery outcomes (incremental, attributable) |

### 3.2 Non-Functional Requirements

| Category | Target |
|----------|--------|
| Availability | High availability; no single point of failure |
| Scalability | Millions of carts/day; horizontal, stateless services |
| Latency | Time-to-first-notification within target after fire_at |
| Reliability | Idempotent processing, retries, DLQ + replay |
| Cost | Cost-aware (notification cost per recovered cart) |
| Observability | Metrics, logs, alerts, tracing |
| Resilience | Graceful degradation under spikes & provider outages |
| Extensibility | New channels/experiments without core changes |

---

## 4. Metrics (the highest-signal section)

> Engineering metrics alone are not enough. We separate **success metrics**, **guardrail metrics**, and **operational/system-health metrics** — and we never substitute one for another.

### 4.1 The single most important metric

**Incremental Recovery Rate** =
`Recovery Rate (notified group) − Recovery Rate (holdout group)`

A **holdout group receives no notifications**. The delta is the *only* number proving the system **created value**, rather than claiming carts the user would have recovered organically. **If asked "the one metric that matters," this is the answer** — not raw recovery rate, revenue, or spam rate.

### 4.2 North-star

**Recovery Conversion Rate** = `Recovered Carts / Eligible Abandoned Carts`

> Denominator is **eligible abandoned carts**, *not* total carts. Wrong denominator is a classic miss.

### 4.3 Success metrics
- Notification delivery success rate
- Open / click-through rates
- Time-to-first-notification latency

### 4.4 Guardrail (check) metrics — most missed, critical
- **Unsubscribe / opt-out rate** ← *1st-order check is the unsubscribe event itself*
- Spam complaint rate
- Bounce rate
- Engagement degradation from over-notification
- Conversion cannibalization (discount given to users who'd buy anyway)
- Notification cost

> We do **not** fall back to 2nd-order proxies (orders placed, new carts created) to judge spam harm — the unsubscribe event is the direct signal.

### 4.5 Operational metrics (additive, not a substitute)
- **% notifications canceled after scheduling** → used to **tune X** (the abandonment window)
- Queue lag, worker error rate, DLQ depth, dispatch latency

---

## 5. High-Level Architecture

Event-driven, stream-first, each service single-responsibility.

```mermaid
graph TD
    classDef svc fill:#ebf8ff,stroke:#2b6cb0,stroke-width:2px;
    classDef infra fill:#f7fafc,stroke:#4a5568,stroke-width:2px,stroke-dasharray: 5 5;
    classDef ext fill:#fff5f5,stroke:#c53030,stroke-width:2px;

    User[User / App] -->|cart actions| Cart[Cart Service]
    Cart -->|outbox publish| Bus[(Event Bus - Kafka)]

    Bus -->|cart events| Detector[Abandonment Detector]
    Detector -->|CartAbandoned| Bus

    Bus -->|CartAbandoned| Exp[Experimentation Service]
    Exp -->|assignment| Sched[Notification Scheduler]
    Sched <-->|time-bucketed jobs| JobDB[(Scheduler Job Store)]

    Sched -->|due job| Disp[Notification Dispatcher]
    Disp <-->|should fire? state read| Supp[Suppression Engine]
    Disp <-->|render content| Pers[Personalization Engine]
    Disp -->|resolve variant @ trigger| Exp

    Disp -->|publish send-intent| Channels{Channel Strategy}
    Channels -->|email| ESP[ESP - SendGrid]
    Channels -->|sms| SMS[SMS - Twilio]
    Channels -->|push| Push[Push - FCM]

    Purchase[OMS / Payment] -->|PurchaseCompleted| Bus

    class Cart,Detector,Exp,Sched,Disp,Supp,Pers svc;
    class Bus,JobDB infra;
    class ESP,SMS,Push,Purchase ext;
```

### How components communicate

| From → To | Mechanism | Payload |
|-----------|-----------|---------|
| Cart Service → Bus | **Outbox pattern** → Kafka | `ItemAdded/Updated/Removed`, `CheckoutStarted`, `PurchaseCompleted` |
| Bus → Detector | Kafka consume (partition by cart_id for ordering) | Cart events |
| Detector → Bus | Kafka produce | `CartAbandoned` |
| Exp → Scheduler | sync call / event | variant assignment (timing/content/channel) |
| Scheduler → Dispatcher | **time-indexed queue + poller** (SKIP LOCKED) | due `NotificationJob` |
| Dispatcher ↔ Suppression | strong read | "should this still fire?" |
| Dispatcher ↔ Personalization | sync render | rendered content |
| Dispatcher → Channels | Strategy interface | send-intent (mock in exercise) |

---

## 6. Core Components (Single Responsibility)

### 6.1 Cart Service
Source of truth for cart state. Publishes activity events via outbox. Exposes a **consistent read** API used at dispatch time. Does **not** know about notifications.

### 6.2 Abandonment Detector
Consumes cart events, **debounces (~10 min)** rapid edits, tracks last meaningful activity, detects inactivity > X, emits `CartAbandoned`. Owns abandonment semantics (derived state). Retains journey progress to handle **re-abandonment** (don't restart at Stage 1).

### 6.3 Notification Scheduler (core platform component)
Accepts "notify at T1, T2, T3." Persists one **job per journey step**. **Time-indexed / timestamp-bucketed**, poller-worker with `SKIP LOCKED`. **No DB scans, no cron sweeps.** Supports cancellation and retries. Built as a **reusable scheduling platform** (not cart-specific).

### 6.4 Notification Dispatcher
Picks due jobs, owns the **"should this still fire?"** decision (purchase/cart state, suppression), **resolves experiment variant at trigger time**, calls personalization, publishes send-intent. **Marks job FIRED only after successful publish.** Ensures idempotency. Keeps business logic out of the platform.

### 6.5 Personalization Engine
Builds cart summary, recommendations, multi-language templates. **Versioned, data-driven templates.** Falls back to cart summary only when enrichment is unavailable.

### 6.6 Experimentation Service
Deterministic, stable variant assignment on a **randomized split of the same population**. Manages holdouts. Logs exposure at dispatch. **Never rebuckets after journey start.**

### 6.7 Suppression / Guardrail Engine
Stops notifications on purchase, resumed activity, opt-out, frequency-cap breach, cooldown violation, or quiet hours. Evaluated **at dispatch time** (trigger-time validation).

---

## 7. Key Flows (Sequence Diagrams)

### 7.1 Abandonment detection (with debounce)

```mermaid
sequenceDiagram
    participant U as User
    participant C as Cart Service
    participant B as Kafka
    participant D as Detector
    U->>C: add/update item (multiple rapid edits)
    C->>B: cart events (outbox)
    B->>D: consume events
    Note over D: Debounce ~10 min<br/>reset "last activity", do NOT start timer per event
    Note over D: No activity for X=30 min AND no purchase
    D->>B: CartAbandoned (last_activity_ts, version)
```

### 7.2 Scheduling (multi-step)

```mermaid
sequenceDiagram
    participant B as Kafka
    participant E as Experimentation
    participant S as Scheduler
    B->>E: CartAbandoned
    E->>S: assignment (offsets T1,T2,T3 - variant ids)
    Note over S: Account for detection delay!<br/>fire_at = abandoned_at + offset (not detected_at + offset)
    S->>S: persist Job(step1@T1), Job(step2@T2), Job(step3@T3)
```

### 7.3 Dispatch + suppression + personalization

```mermaid
sequenceDiagram
    participant S as Scheduler
    participant Dp as Dispatcher
    participant Su as Suppression
    participant Pe as Personalization
    participant E as Experimentation
    participant Ch as Channel (mock)
    S->>Dp: due job (idempotency_key)
    Dp->>Su: should fire? (purchase? active? opted-out? cap?)
    alt suppressed
        Dp->>S: mark CANCELED (reason)
    else allowed
        Dp->>E: resolve variant @ trigger time
        Dp->>Pe: render(template_version, cart_summary)
        Dp->>Ch: publish send-intent
        Ch-->>Dp: published OK
        Dp->>S: mark FIRED (only after publish success)
    end
```

### 7.4 Guest user path

```mermaid
sequenceDiagram
    participant G as Guest (session/device id)
    participant C as Cart Service
    participant ID as Identity Service
    participant S as Scheduler
    G->>C: add to cart (no login)
    C->>C: capture email at add-to-cart (if provided)
    Note over C,S: If contact exists -> schedule journey keyed by session/guest id
    G->>ID: later logs in
    ID->>S: identity.merged (guest_cart -> user)
    Note over S: Link guest cart to user,<br/>merge journeys, dedupe, handle multiple carts per user
```

### 7.5 Purchase-time race

```mermaid
sequenceDiagram
    participant Dp as Dispatcher
    participant C as Cart/OMS (consistent read)
    Note over Dp: Job fires at exactly the moment user checks out
    Dp->>C: read cart/purchase state (version)
    alt purchased OR version changed
        Dp->>Dp: suppress (optimistic concurrency / versioning)
    else still abandoned
        Dp->>Dp: proceed to send
    end
```

### 7.6 Cancellation lifecycle

```mermaid
sequenceDiagram
    participant B as Kafka
    participant Su as Suppression
    participant S as Scheduler
    B->>Su: PurchaseCompleted / ResumedActivity / OptOut
    Su->>S: cancel future jobs (cart_id, journey_id)
    Note over S: Chosen model: proactive delete of future-timestamp rows<br/>+ trigger-time re-validation as safety net
```

---

## 8. Edge Cases (raised proactively)

| Edge case | Handling |
|-----------|----------|
| **Detection delay compounding** | Abandon detected at T+30 with notify offset +30 = user hears at T+60. Compute `fire_at = abandoned_at + offset`, *not* `detected_at + offset`. Surface latency budget explicitly. |
| **Per-step cancellation** | Each of T1/T2/T3 individually suppressible. **Chosen:** delete future-timestamp rows on cancel **+** trigger-time state check as safety net. Defended below. |
| **Re-abandonment spam** | User returns & re-abandons → resume journey state; do **not** replay Stage 1. Customer-first. |
| **Cooldown / caps** | Min gap between messages; daily/weekly caps; quiet hours. |
| **Stale cart data** | Strong/consistent read at dispatch; never trade cart correctness for read speed. |
| **Purchase-time race** | Optimistic locking (versioning) + consistent read before send. |
| **Event bombardment** | Debounce ~10 min; don't reset timer per cart update. |
| **Guest / logged-out** | Session/device id, email capture at add-to-cart, delay until identity resolved, link guest→user on login, multiple carts per user. |
| **Idempotency / duplicate / out-of-order** | Idempotency key `(cart_id, journey_id, step)`; version/timestamp checks; trigger-time validation. |

---

## 9. Experimentation (valid + extensible)

- **Validity first:** variants run on a **randomized split of the same population** (e.g., 50/50), never tied to different cohorts/segments — that breaks comparison.
- **Control vs treatment + holdout**, randomization, **exposure logging at dispatch**, attribution.
- **No rebucketing** after journey start.
- **Variant applied at trigger time:** dispatcher reads assignment → resolves versioned template → dispatches. Variant is **not baked into the scheduled job**, so we can flip variants without rescheduling.
- **Extensible:** asked to experiment on **reminder frequency**, plug the experiment module into the **frequency-decider** — no redesign.
- **Examples:** timing (30 vs 60 min), content (discount vs none), channel (email vs push vs SMS), multi-bucket combos.

---

## 10. Scaling & Spikes

### 10.1 Scheduling at scale

**Do:**
- **Time-indexed queues / timestamp-bucketing** + poller-worker, index-backed with `SKIP LOCKED`. **No scans.**
- **Partition the scheduler/job table by time bucket — NOT by `cart_id`.** A `cart_id` shard key forces scatter-gather across all shards for `fire_at` time-range queries. (User/cart sharding is fine for *other* tables.)
- **Size before sharding** — don't reach for it reflexively.
- **Outbox pattern** for reliable publishing.
- Stateless, horizontally scalable services; scheduler as a reusable platform.
- Backpressure, retries, DLQs.

**Avoid:**
- Full-table DB scans; hourly cron scanning millions of rows.
- **Redis TTL/key-expiry for triggers** — no delivery guarantee, and TTL doesn't fit configurable multi-stage journeys.
- Coupling personalization/experiment logic into the core workflow.
- Overusing queues where not needed.

**Queue choice:** Kafka (durable, replayable, per-cart ordering via partitioning). SQS/Pulsar viable; Kafka chosen for replay + ordering + ecosystem.

### 10.2 Spikes & operational failure modes

| Scenario | Response |
|----------|----------|
| Traffic spike (sale day) | Durable Kafka buffer absorbs back-pressure; consumers scale horizontally; queue decouples producer/consumer. |
| Provider 429 / rate limits | Per-provider token-bucket rate limits, backoff with jitter. |
| Provider outage | Circuit breakers; DLQ + replay; alternate-channel fallback. |
| **Kafka downtime** | Real fallback: producers retain via outbox table; consumers resume on recovery. If polling DB as fallback, it's **index-backed, not a scan**. |
| **Cart Service outage / false abandonment** | System-level: degrade gracefully, source-of-truth checks before send, suppression bias toward not-spamming — *not* a manual BCP script. |
| **Backlog** | Diagnostic structure: identify bottleneck → classify failure mode → defined recovery path (scale workers, drain DLQ, throttle intake). |

---

## 11. Design Decisions & Rejected Alternatives

| Decision | Chosen | Rejected | Why |
|----------|--------|----------|-----|
| Abandonment state | **Derived** | Stored `cart.status=ABANDONED` | Avoids sync races, stale flags, reconciliation |
| Scheduling | **Time-indexed bucket + poller + SKIP LOCKED** | Cron table scans | No I/O thrashing; scales |
| Trigger store | **Durable job table** | **Redis TTL** | TTL = no delivery guarantee, no multi-stage fit |
| Job table shard key | **Time bucket** | `cart_id` | Avoids scatter-gather on time queries |
| Cancellation | **Delete future rows + trigger-time check** | Create-all-upfront, no teardown | Correct under races & out-of-order |
| Variant resolution | **At trigger time** | Baked into scheduled job | Flip variants without rescheduling |
| Publish reliability | **Outbox pattern** | Dual-write | No lost/duplicated events |
| FIRED semantics | **Mark FIRED only after publish success** | Mark before send | Correctness; no false positives |

> **Trade-off note:** the *create-all-jobs-upfront* approach is simplest, but it silently breaks cancellation correctness — so we add trigger-time validation as the safety net even though proactive deletion is the primary mechanism.

---

## 12. Milestones, Sequencing & Task Breakdown

| Phase | Goal | Key tasks |
|-------|------|-----------|
| **Phase 0 — Foundations** | Contracts & plumbing | Event schemas, outbox, Kafka topics, observability baseline |
| **Phase 1 — Recovery core** | Detect + schedule | Abandonment Detector (debounce+inactivity), Notification Scheduler, **fake-clock verifier**, time-bucketed job execution |
| **Phase 2 — Recovery experience** | Dispatch + safety | Dispatcher, Suppression Engine, Personalization Engine, **mock channels (Strategy Pattern)** |
| **Phase 3 — Experimentation & measurement** | Prove value | Assignment service, holdouts, exposure logging, attribution, **incremental recovery reporting** |
| **Phase 4 — Production hardening** | Resilience | DLQs, retries, circuit breakers, load/peak testing |

**Critical path:** Phase 0 → 1 (Detector + Scheduler are the backbone). Experimentation (Phase 3) can develop in parallel once event contracts (Phase 0) land.

---

## 13. Code Exercise Scope

> Per the brief: build **detection + scheduling of triggers** only. **Do NOT implement the actual send.** Provide a minimal way to verify jobs would fire.

**In scope:**
- Determine when a cart is abandoned (debounce + inactivity X).
- Schedule persisted notification jobs at **configurable offsets** (30 min / 1 hr / 24 hr).
- Personalization payload attached to each job (cart summary).
- Idempotency keys.
- **Fake-clock verifier** that fast-forwards time and confirms which jobs fire / are canceled.
- **Mark FIRED only after (mock) publish succeeds** — treated as correctness.
- **Strategy Pattern** for channel interface (email/SMS/push) — mock implementations.

**Out of scope:**
- Real provider integration (no actual send).
- Full identity resolution, payment, inventory.

**Modular skeleton (Java):**

```
Cart                  // cart + items + last activity
CartEvent             // add/update/remove/checkout/purchase
AbandonmentDetector   // debounce + inactivity -> CartAbandoned
NotificationJob       // step, fire_at, status, idempotency_key
NotificationScheduler // writes jobs at offsets
JobStore              // in-memory store
JobRunner             // verifier picks up due jobs, suppression, FIRED-after-publish
NotificationChannel   // Strategy interface (Email/Sms/Push mock)
FakeClock             // fast-forward time for verification
```

---

## 14. Future Enhancements

- Additional recovery channels (WhatsApp, in-app).
- Send-time optimization (per-user best send hour).
- Frequency experimentation via the frequency-decider hook.
- Cross-device journey unification.
- Expanded reusable scheduling platform for other delayed-job use cases.

---

## 15. Code Context & Structure

This section maps the design above to the actual implementation. The code exercise scope (§13) is
implemented in **plain Java 21 + JUnit 5** — no frameworks — so the focus stays on design. It covers
**detection + scheduling + a fake-clock verifier**; there is **no real provider send**.

### 15.1 Build & run

| Task | Make target | Maven equivalent |
|------|-------------|------------------|
| Run the test suite | `make test` | `mvn test` |
| Clean build + tests | `make ci` | `mvn -B clean test` |
| Compile only | `make compile` | `mvn compile` |
| List all targets | `make help` | — |

Requirements: JDK 21+ and Maven 3.9+. Everything is verified via the test suite (the verifier in
§15.5 is the closest thing to a "demo").

### 15.2 Package layout

Each package is a single responsibility; dependencies point inward (business logic never depends on
infrastructure details).

```
com.rushikesh.cartrecovery
├── time            Clock abstraction + FakeClock (single source of "now")
├── cart            Cart aggregate, CartEvent (sealed), CartItem/CartSummary,
│                   CartState + InMemoryCartRepository (Cart Service stand-in)
├── detection       AbandonmentDetector, AbandonmentPolicy, CartAbandoned
├── scheduling      NotificationScheduler, NotificationJob, JobStore/InMemoryJobStore,
│                   JourneyConfig, IdempotencyKey, JobStatus
├── suppression     SuppressionEngine + rules/ (purchased, empty, resumed, opt-out)
├── experiment      Variant + VariantResolver (resolved at trigger time)
├── personalization Personalizer -> RenderedMessage
├── channel         NotificationChannel (Strategy) + Email/Sms/Push mocks
├── dispatch        Dispatcher (the "JobRunner") + DispatchReport
├── pipeline        RecoveryPipeline (wires everything; the verifier entry point)
└── common          Preconditions (shared validation)
```

### 15.3 Skeleton (§13) → implementation mapping

| Design skeleton | Implemented as |
|-----------------|----------------|
| `Cart`, `CartEvent` | `cart.Cart`, `cart.CartEvent` (sealed: `ItemAdded/Updated/Removed`, `CheckoutStarted`, `PurchaseCompleted`) |
| `AbandonmentDetector` | `detection.AbandonmentDetector` (+ `AbandonmentPolicy`, emits `CartAbandoned`) |
| `NotificationJob` | `scheduling.NotificationJob` (+ `IdempotencyKey`, `JobStatus`) |
| `NotificationScheduler` | `scheduling.NotificationScheduler` (+ `JourneyConfig`) |
| `JobStore` | `scheduling.JobStore` / `InMemoryJobStore` (time-bucketed) |
| `JobRunner` | `dispatch.Dispatcher` (+ `suppression`, `experiment`, `personalization`) |
| `NotificationChannel` | `channel.NotificationChannel` + `Email/Sms/PushChannel` mocks |
| `FakeClock` | `time.FakeClock` |

### 15.4 Code flow

1. **Ingest** — `RecoveryPipeline.feed(CartEvent)` applies each event to both the Cart Service
   stand-in (`InMemoryCartRepository`) and the `AbandonmentDetector`.
2. **Detect** — `AbandonmentDetector.detect()` finds carts that *have items, are not purchased, and
   have been inactive ≥ X*, emitting `CartAbandoned` with `abandonedAt = lastActivityAt`.
3. **Schedule** — `NotificationScheduler.schedule()` writes one `NotificationJob` per journey step at
   `fireAt = abandonedAt + offset`, keyed by `IdempotencyKey (cartId, journeyId, step)`.
4. **Dispatch** — `Dispatcher.dispatchDue()` pulls due jobs from the time-bucketed `JobStore`, does a
   strong cart-state read, runs the `SuppressionEngine`, resolves the `Variant` and renders content,
   publishes via the channel `Strategy`, and marks the job **FIRED only after a successful publish**
   (publish failure leaves it `SCHEDULED` for retry).

### 15.5 Where the invariants live

| Invariant (from this doc) | Enforced in |
|---------------------------|-------------|
| `fire_at = abandoned_at + offset` (no compounded delay) | `NotificationScheduler.schedule` + `CartAbandoned.abandonedAt` |
| Debounce (coalesce rapid edits) | `Cart` monotonic `lastActivityAt` |
| Idempotency / no replay | `IdempotencyKey` + `JobStore.save` no-op on existing key |
| Time-indexed, no scans | `InMemoryJobStore` fire-time bucket index |
| Variant flipped without rescheduling | `VariantResolver` invoked at dispatch, not stored on the job |
| FIRED only after publish success | `Dispatcher.dispatchDue` |
| Cancellation (delete + trigger-time check) | `JobStore.deleteFutureJobs` + `SuppressionEngine` |
| Deterministic time | `Clock` / `FakeClock` injected throughout |

### 15.6 Tests

Tests live under `src/test/java/...` mirroring the package layout. The end-to-end
`pipeline.RecoveryPipelineVerifierTest` is the **fake-clock verifier**: each test reads as a
scenario — feed events, fast-forward the clock, and assert which steps fire or are suppressed
(full journey, late detection, purchase mid-journey, resumed activity, opt-out, proactive
cancellation).

---

## 16. Metrics Instrumentation & Observability

§4 defines *which* metrics matter. This section defines *how* they are produced and observed, and
how the business metrics (not just system health) are made first-class. Principle: **business
guardrails are instrumented as deliberately as latency/error metrics — never inferred from them.**

### 16.1 Emission seam (where signals come from)

Every stage emits a structured event/metric at a single, well-defined point, so instrumentation is
not scattered through business logic:

| Stage | Emission point | Signals produced |
|-------|----------------|------------------|
| Detection | `AbandonmentDetector.detect()` | `cart_abandoned_total`, detection latency (`detectedAt − abandonedAt`) |
| Scheduling | `NotificationScheduler.schedule()` | `jobs_scheduled_total{step}` |
| Dispatch | `Dispatcher.dispatchDue()` → `DispatchReport` | `notifications_fired_total`, `notifications_canceled_total{reason}`, `publish_failed_total` |

`DispatchReport(fired, canceled, failed)` is the natural metrics source: its three lists map 1:1 to
delivery success, guardrail suppression (by reason), and operational error rate. The dispatcher
would wrap each outcome in a counter increment plus a structured log line.

### 16.2 Outcome → metric-tier mapping

| Pipeline outcome | Metric (tier from §4) |
|------------------|------------------------|
| `fired` + channel ack | Delivery success rate (success) |
| `canceled{reason=OPTED_OUT}` | Opt-out suppression (feeds guardrail unsubscribe view) |
| `canceled{reason=PURCHASED / RESUMED_ACTIVITY}` | % canceled after scheduling → **tune X** (operational) |
| `canceled{reason=CART_EMPTY / STATE_UNAVAILABLE}` | Data-quality / safety-bias signal (operational) |
| `failed` | Worker error rate, retry/DLQ depth (operational) |

### 16.3 Attribution & the incremental metric

The headline metric (incremental recovery rate) needs explicit plumbing, not just a definition:

- **Exposure log** at dispatch — append `(cart_id, journey_id, step, variant_id, exposed_at,
  holdout_flag)`. This is the join key for attribution and the source of truth for "who was actually
  notified vs. held out."
- **Holdout** — a deterministic % of eligible abandoned carts are bucketed to *no notification*;
  they are still logged as exposed-to-holdout so the denominator is correct.
- **Attribution window** — a purchase counts as recovered if it occurs within a defined window
  (e.g. 24–72h, configurable) after the *first* exposure for that cart/journey; de-duplicated per
  cart so one recovery is never double-counted.
- **Incremental recovery rate** is then computed offline: `recovery_rate(notified) −
  recovery_rate(holdout)` over the same eligible population and window.

### 16.4 Tracing & correlation

A correlation id minted at detection (and the `idempotency_key`) propagate through
schedule → dispatch → channel, so a single journey/notification can be traced end-to-end across the
asynchronous hops, and logs/metrics can be sliced by `cart_id` / `journey_id` / `step` / `variant_id`.

### 16.5 SLOs & alerting (thresholds, not just dashboards)

| Signal | Type | Example alert condition |
|--------|------|-------------------------|
| Incremental recovery rate | Business | Sustained ≤ 0 (system not creating value) → review |
| Unsubscribe / spam-complaint rate | Guardrail | Above baseline + threshold → auto-throttle / hold campaign |
| Time-to-first-notification | Success/SLO | p95 beyond latency budget |
| Queue lag / DLQ depth / publish-failure rate | Operational | Rising trend or threshold breach → scale workers / drain DLQ |
| % canceled after scheduling | Operational | Out-of-band value → re-tune X |

> Guardrail breaches act, not just alert: a spike in unsubscribe/spam can trip the same suppression
> path (frequency-cap / hold) the dispatcher already consults, keeping the system **customer-first**.
