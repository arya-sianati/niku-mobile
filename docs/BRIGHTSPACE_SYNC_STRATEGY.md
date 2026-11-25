# Niku — Brightspace Synchronization, Caching & Offline Strategy

**Production Protocol Specification for University of Central Missouri (UCM)**  
*Document Version: 1.0.0 — Target Architecture: iOS (Swift 6) & Android (Kotlin Compose)*

---

## 1. Architectural Overview: Multi-Tier Synchronization Model

Niku implements a strict **offline-first, multi-tier cache architecture** designed to provide instant response times (zero perceived latency) while maintaining high fidelity with D2L Brightspace. Students must never be blocked by high-latency campus Wi-Fi or transient cellular dead zones.

```
┌────────────────────────────────────────────────────────────────────────┐
│                        Layer 1: Reactive State                         │
│       NikuStore (SwiftUI @Observable) / NikuStateHolder (Compose)      │
│     • In-memory active snapshot     • Instant UI rendering (0ms)       │
└───────────────────────────────────▲────────────────────────────────────┘
                                    │ Memory Sync
┌───────────────────────────────────▼────────────────────────────────────┐
│                   Layer 2: Local Persistent Storage                    │
│    Application Support JSON / SQLite (iOS) & Encrypted Room (Android)  │
│     • Snapshot persistence          • Personal tasks & draft state     │
│     • Read/unread flags             • Offline document/media cache     │
└───────────────────────────────────▲────────────────────────────────────┘
                                    │ HTTPS (SWR Protocol)
┌───────────────────────────────────▼────────────────────────────────────┐
│                    Layer 3: Remote Brightspace LMS                     │
│                  D2L Valence REST APIs (LP / LE / BAS)                 │
│     • Source of Truth               • ETag / Conditional HTTP GET      │
│     • Rate limit (HTTP 429) backoff • Push/Sync reconciliation         │
└────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Stale-While-Revalidate (SWR) Protocol

Niku adopts the **Stale-While-Revalidate (RFC 5861)** pattern across all remote data surfaces. When a user navigates to any screen:

1. **Stale Delivery (Immediate):** The screen instantly mounts using the most recent locally cached data from Layer 2. The user can immediately read notes, check upcoming deadlines, or review grades without an empty loading state.
2. **Freshness Assessment:** The system inspects the cache entry's metadata:
   $$\Delta t = t_{\text{current}} - t_{\text{last\_fetch}}$$
   If $\Delta t < \text{FreshnessWindow}$, the cached state is considered fresh, and no network request is dispatched.
3. **Background Revalidation:** If $\Delta t \ge \text{FreshnessWindow}$, a background task initiates an asynchronous conditional request:
   * **Conditional Headers:** Requests include `If-None-Match: <ETag>` or `If-Modified-Since: <Timestamp>`.
   * **304 Not Modified:** If the LMS confirms data has not changed, the server returns HTTP 304 with an empty body; Niku simply updates $t_{\text{last\_fetch}}$ to the current time, consuming negligible bandwidth and battery.
   * **200 OK (Payload):** If changes exist, the server returns the updated JSON payload. Niku merges the diff into Layer 2, broadcasts the update to Layer 1 reactive state, and the UI smoothly updates in place without layout jumps.

```mermaid
sequenceDiagram
    autonumber
    actor Student as Student
    participant UI as Niku Screen (UI)
    participant Store as NikuStore (L1/L2)
    participant LMS as D2L Brightspace (L3)

    Student->>UI: Opens Screen (e.g., Task Detail)
    UI->>Store: Request Data
    Store-->>UI: Return Cached Snapshot (0ms)
    Note over UI: UI displays cached state immediately

    Store->>Store: Check Freshness (now - lastFetch >= TTL?)
    alt Cache is within Freshness Window
        Note over Store: Data fresh: Skip network call
    else Cache is Stale
        Store->>LMS: Conditional GET (If-None-Match / ETag)
        alt Server returns HTTP 304 Not Modified
            LMS-->>Store: 304 Not Modified
            Store->>Store: Update lastFetch timestamp
        else Server returns HTTP 200 OK (New Data)
            LMS-->>Store: 200 OK + Updated JSON Payload
            Store->>Store: Merge changes into Layer 2
            Store-->>UI: Emit Reactive State Diff
            Note over UI: UI updates seamlessly
        end
    end
```

---

## 3. Freshness Windows by Data Tier

Data volatility varies substantially across LMS entities. Assigning a uniform refresh interval leads to either stale deadlines or excessive server load. Niku defines four distinct freshness tiers:

| Tier | Volatility Level | Data Entities | Freshness Window (TTL) | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| **Tier 1** | **Critical / Active** | Task Detail, Assignment Due Dates, Planner To-Do, Updates Feed, Submission Status | **1 – 2 minutes** | Critical for tracking last-minute deadline changes, emergency announcements, and immediate post-submission confirmation. |
| **Tier 2** | **Dynamic** | Course Activities, Grades, Category Progress, Discussion Threads & Posts | **5 – 15 minutes** | Active during study sessions; timely updates required for faculty grading and peer discussion replies. |
| **Tier 3** | **Structured Content**| Content Table of Contents, Module Structures, Topic File Metadata, Syllabus | **1 – 4 hours** | Course structure and module hierarchies rarely mutate during active student sessions. |
| **Tier 4** | **Static / Institutional**| Enrolled Courses, Academic Terms, Course Metadata, Department Info | **24 hours** | Semester registration and course definitions are semi-permanent institutional records. |

---

## 4. Comprehensive Refresh Triggers

Synchronization is initiated by five distinct system and user-initiated events:

```
                  ┌─────────────────────────────────────┐
                  │          Refresh Triggers           │
                  └──────────────────┬──────────────────┘
                                     │
     ┌──────────────┬────────────────┼────────────────┬──────────────┐
     ▼              ▼                ▼                ▼              ▼
[Cold Launch] [App Foreground] [Screen Nav]    [Pull-to-Refresh] [Post-Submit]
 Full session   Throttled 60s    Active screen   Forced network    Optimistic +
 reconciliation freshness check  TTL check       (bypasses TTL)    revalidation
```

1. **Cold Launch (`onLaunch`):**  
   Dispatched on fresh application boot. Validates OAuth token validity, inspects enrollment terms, initializes local databases, and schedules background sync tasks.
2. **Foreground / Resume (`onForeground`):**  
   Triggered when the app transitions from background to active foreground state. Throttled by an institution-wide **60-second cooldown** so switching between apps does not spam the campus LMS.
3. **Screen Navigation (`onNavigate`):**  
   Dispatched when the student opens Course Detail, Task Detail, Planner, Course Content, or Updates. Evaluates the screen's specific tier TTL; only executes network revalidation if the screen's cached data is stale.
4. **Manual Pull-to-Refresh (`onUserPull`):**  
   Triggered by explicit downward swipe gesture on scrollable screens. **Bypasses all freshness windows**, forcing an unconditional network roundtrip to ensure the student can always verify real-time status.
5. **Post-Submission Trigger (`onSubmissionSuccess`):**  
   Dispatched immediately upon successful upload of an assignment or submission of a discussion reply. 
   * **Phase A:** Instant local optimistic update (e.g., marks activity as `submitted` in L1/L2).
   * **Phase B:** Dispatches a delayed background sync (3–5 seconds) to fetch the server-generated submission receipt ID and verify LMS ledger persistence.

---

## 5. Deadline Change Propagation & Cross-Screen Consistency

A due date modification made by an instructor on Brightspace must propagate across all dependent views synchronously without requiring an application restart.

### The Cascade of Truth

When an updated due date is received (via SWR revalidation or pull-to-refresh), Niku executes a deterministic cascade across seven application surfaces:

```
                    ┌───────────────────────────────────┐
                    │    D2L Brightspace Due Date Move   │
                    │   e.g., Nov 18, 23:59 -> Nov 20   │
                    └─────────────────┬─────────────────┘
                                      │ SWR Revalidation (200 OK)
                                      ▼
                    ┌───────────────────────────────────┐
                    │  NikuStore / Repository Update    │
                    │   Activity.dueDate updated        │
                    └─────────────────┬─────────────────┘
                                      │ Reactive State Diffusion
         ┌──────────────┬─────────────┼─────────────┬──────────────┐
         ▼              ▼             ▼             ▼              ▼
  [Task Detail]   [Home Metrics]   [Planner]    [Calendar]   [Notifications]
  • Due badge     • Today counts   • Chrono-    • Relocates   • Cancels old OS
  • Countdown     • Urgent task      logical      event chip    notification
  • Status pill     re-eval          re-sort    • Week agenda • Re-schedules
```

1. **Task Detail View:** Updates the due date badge, calculates remaining time countdown, and refreshes the submission urgency pill.
2. **Home Screen Summary & Deadlines:** Recomputes the **Today Summary** metric cards (`Overdue`, `Due Today`, `Completed Today`) and reorders the **Upcoming Deadlines** list.
3. **Planner Screen (To-Do Tab):** Dynamically shifts the assignment card within chronological date sections (`Today`, `Tomorrow`, `This Week`, `Later`).
4. **Calendar Screen:** Relocates the event dot/chip to the newly assigned day cell. If the user is inspecting the old date, the event disappears; inspecting the new date reveals it.
5. **Course Activities Tab:** Updates the course-specific activity timeline and sorts items by closest upcoming deadline.
6. **Overdue Status Resolution:** If an assignment was previously flagged `isOverdue`, moving the deadline into the future immediately clears the overdue warning pill.
7. **Operating System Notification Engine (`ReminderScheduler`):**
   * Automatically queries pending local notification requests by identifier (`niku-reminder-activity-{id}`).
   * Cancels scheduled alerts.
   * Schedules a new notification matching the student's configured lead time (e.g., 2 hours before the new deadline).

### Unobtrusive Freshness Indicators

Niku avoids jarring full-screen blocking spinners during background revalidation. Instead, it provides subtle, clear visual indicators:

* **Top App Bar Status:** A subtle animated circular sync pulse appears in the top trailing navigation bar while network sync is in flight.
* **Timestamp Badges:** Sub-headers display friendly relative freshness strings:
  * *"Updated just now"* (within 60 seconds)
  * *"Updated 3m ago"*
  * *"Offline — showing cached data"* (when device has no connectivity)
* **Pull-to-Refresh Indicator:** Standard native system pull indicators reflect active network progress.

### Demo Mode Due Date Simulator

To enable rigorous automated verification of deadline propagation without relying on live LMS faculty privileges, Niku includes a built-in **Deterministic Due Date Simulator**:

* **Trigger:** Invoked programmatically in automated unit tests via `store.simulateDueDateChange(activityId: ..., newDate: ...)` on iOS and `state.simulateDueDateChange(taskId = ..., newDueAtMillis = ...)` on Android (not exposed as a visible toggle in the Demo Settings UI).
* **Behavior:** Directly mutates the activity's due date in the active state store, immediately firing the entire reactive diffusion cascade. Automated tests verify that Home, Planner, Calendar, Task Detail, and Reminders update simultaneously.

---

## 6. Conflict Resolution & State Ownership Matrix

Niku defines explicit ownership boundaries between campus LMS authority and student-created device state:

```
┌───────────────────────────────────┬───────────────────────────────────┐
│     Server-Authoritative Data     │      Client-Authoritative Data    │
├───────────────────────────────────┼───────────────────────────────────┤
│ • Assignment Deadlines & Points   │ • Personal To-Do Tasks            │
│ • Official Course Content & Files │ • Custom Reminder Lead Times      │
│ • Instructor Announcements        │ • Local Discussion Drafts         │
│ • Published Grade Values          │ • Course Custom Color Tokens      │
│ • Rubric Definitions              │ • Pinned / Favorite Course Flags  │
└───────────────────────────────────┴───────────────────────────────────┘
```

### Resolution Rules

1. **Server-Authoritative Entities:**  
   LMS updates unconditionally overwrite local cache entries. Local modifications to official course content are impossible by design.
2. **Client-Authoritative Entities:**  
   Maintained solely on device. Remote sync cycles never mutate, overwrite, or delete personal to-dos, local notes, or custom notification offsets.
3. **Hybrid Entities (e.g., Discussion Drafts, Checklist Items):**
   * **Discussion Replies:** Unsent text remains in `discussionDrafts` keyed by topic ID. Once sent, if the remote post succeeds, the draft is cleared. If the network call fails, the draft is preserved and marked with an error badge.
   * **Checklist Checkmarks:** Checked locally immediately (optimistic UI). A background request attempts to update D2L (`PUT .../checklists/{id}/items/{id}`). If the call fails after retries, the local checkbox remains checked with an "offline pending" indicator.

---

## 7. Rate Limiting (HTTP 429), Error Handling & Exponential Backoff

To prevent mobile clients from overwhelming campus LMS infrastructure during high-traffic events (e.g., finals week or campus-wide grade releases), Niku incorporates a production-grade resilience engine.

### D2L Rate-Limit Headers

Niku monitors HTTP response headers on every API response:
* `X-RateLimit-Limit`: Maximum requests permitted within the time window.
* `X-RateLimit-Remaining`: Remaining request quota in the current window.
* `X-RateLimit-Reset`: UTC epoch timestamp when the current window resets.
* `Retry-After`: Number of seconds to wait before retrying (sent with HTTP 429).

### Exponential Backoff with Decorrelated Full Jitter

When an HTTP 429 (Too Many Requests) or transient HTTP 5xx error is encountered, the client enters an exponential backoff state with **Full Jitter** to avoid the "thundering herd" problem across thousands of student devices:

$$t_{\text{wait}} = \text{random}(0, \; \min(t_{\text{max}}, \; t_{\text{base}} \times 2^{\text{attempt}}))$$

Where:
* $t_{\text{base}} = 1.5\text{ seconds}$
* $t_{\text{max}} = 60.0\text{ seconds}$
* $\text{attempt} \in \{0, 1, 2, 3\}$

```mermaid
flowchart TD
    Req[Send API Request] --> Resp{Response Code?}
    Resp -->|200 OK / 304 Not Modified| Success[Update Cache & Reset Retry Count]
    Resp -->|429 Too Many Requests| RateLimit[Read Retry-After Header]
    Resp -->|500 / 503 Server Error| ServerErr[Calculate Exponential Backoff]
    
    RateLimit --> Jitter[Apply Random Jitter Buffer]
    ServerErr --> Jitter
    
    Jitter --> CheckRetry{Attempt < Max Retries?}
    CheckRetry -->|Yes| Sleep[Sleep t_wait in Background]
    Sleep --> Req
    CheckRetry -->|No| Circuit[Open Circuit Breaker for 60s]
    Circuit --> OfflineMode[Serve Cached Data + Show Stale Banner]
```

### Circuit Breaker Pattern

If a specific endpoint fails **3 consecutive times** (or returns HTTP 429 repeatedly), Niku trips a circuit breaker:
1. **State: Open (60 Seconds):** All network calls to that endpoint are paused for 60 seconds. Requests immediately return locally cached data without hitting the network.
2. **State: Half-Open:** After 60 seconds, a single probe request is permitted. If successful, the circuit breaker resets to **Closed** (normal operation); if it fails, the timeout doubles (120 seconds).

---

## 8. Operating System Background Refresh Constraints

Mobile operating systems enforce strict energy, memory, and execution time constraints on background processing. Niku adheres strictly to platform guidelines and **never maintains persistent background polling or daemon sockets**.

### iOS BackgroundTasks Framework

* **API:** Uses `BGAppRefreshTaskRequest` registered under identifier `com.niku.app.background-sync`.
* **Execution Window:** iOS dynamically schedules background tasks based on device charging status, Wi-Fi availability, and user app-usage habits (typically 1–3 times per day).
* **Budget:** Maximum **30 seconds** of execution time.
* **Execution Flow:**
  1. Requests lightweight `/whoami` and `/myenrollments/` conditional checks.
  2. If new grades or urgent announcements are detected, updates local SQLite cache and schedules a local notification.
  3. Immediately invokes `setTaskCompleted(success: true)` to preserve battery reputation.

### Android WorkManager Framework

* **API:** Uses `PeriodicWorkRequestBuilder<AcademicSyncWorker>` with a recommended 2-hour interval.
* **Constraints:** Configured with strict execution conditions:
  * `setRequiredNetworkType(NetworkType.CONNECTED)`
  * `setRequiresBatteryNotLow(true)`
* **Doze Mode Compliance:** Operates seamlessly with Android's Doze Mode and App Standby buckets, deferring sync jobs until maintenance windows to maximize device battery longevity.

---

## 9. Account Sandboxing & Hardware-Backed Security

Niku guarantees complete isolation between user sessions and multi-account deployments:

### Cache Path Namespacing

All persistent storage directories are sandboxed by institution ID and user ID:

* **iOS Directory:**  
  `~/Library/Application Support/Niku/tenants/{tenantId}/users/{uniqueUserId}/`
* **Android Directory:**  
  `/data/user/0/com.niku.app/files/tenants/{tenantId}/users/{uniqueUserId}/`

Media files (downloaded PDFs, video chunks, rubric attachments) are stored in an encrypted subdirectory:
`.../users/{uniqueUserId}/media_cache/`

### Secure Sign-Out & Account Switching

When a student signs out or switches accounts:
1. **Credential Purge:** OAuth 2.0 access and refresh tokens are immediately deleted from the iOS Keychain / Android Keystore.
2. **Cache Wipe:** The entire user-specific sandboxed directory (`.../users/{uniqueUserId}/`) is recursively deleted from disk.
3. **Memory Flush:** The active `AcademicSnapshot` in `NikuStore` is replaced with an unauthenticated empty state. Zero student records or cached assessment files remain on the physical device.
