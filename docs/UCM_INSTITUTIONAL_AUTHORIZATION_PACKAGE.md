# Niku — Institutional Authorization & Technical Requirements Package
## University of Central Missouri (UCM) IT & Brightspace Administration

**Document Version:** 1.0.0  
**Prepared For:** Office of Technology / Academic Technology, University of Central Missouri  
**Subject:** Application for D2L Brightspace Valence API Client Registration & Developer Sandbox Provisioning  
**Author:** Niku Mobile Engineering Team  
**Date:** November 2026  

---

## Executive Summary

**Niku** is a student-built, native mobile academic companion designed specifically for university students. Its mission is to transform the mobile learning experience by offering an offline-first, high-performance interface to course workloads, upcoming deadlines, academic resources, and communication.

Currently operating in a self-contained, synthetic **Demo Mode** configured with UCM course fixtures (starring fictional student *Jordan Patel*), Niku has reached architectural maturity across both native **iOS** (SwiftUI) and **Android** (Jetpack Compose) platforms. 

We are submitting this document to UCM Academic Technology and IT leadership to:
1. Formally introduce Niku’s technical and privacy architecture.
2. Detail the exact, least-privilege D2L Brightspace OAuth 2.0 application scopes required for live institutional integration.
3. Request access to a UCM Brightspace Developer Sandbox or non-production test tenant.
4. Establish clear operational boundaries regarding academic integrity, proctoring, and student privacy.

---

## 1. Product Purpose & Value Proposition for UCM

### The Academic Challenge:
Modern learning management mobile experiences often rely on generic hybrid web-views that struggle with high latency, intermittent campus Wi-Fi, and fragmented navigation across disparate course tools. Students frequently miss critical deadlines or lose study momentum when attempting to review lecture materials on the go.

### The Niku Solution:
* **Zero-Latency Offline-First Architecture:** Instant access to syllabus documents, assignments, lecture slides, and course outlines with zero spin-wait time.
* **Unified Academic Planner:** Merges Brightspace assignment due dates, quiz milestones, and personal study tasks into an integrated daily agenda and weekly strip view.
* **Focused Academic Hygiene:** Eliminates clutter by emphasizing actionable items—deadlines due today, upcoming exams, and unread course updates.
* **Respect for Academic Boundaries:** Avoids unauthorized scraping, automated bot actions, or reverse engineering by adhering exclusively to D2L's official, sanctioned Valence REST APIs.

---

## 2. Supported Student-Facing Feature Matrix

| Functional Module | Native Implementation | Brightspace Integration Scope |
| :--- | :--- | :--- |
| **Home (Today View)** | Aggregates today's deadlines, overdue items, remaining class meetings, and course cards. | Consumes student enrollments and upcoming calendar milestones. |
| **Courses & Content** | Hierarchical document browser (Modules, Submodules, Topic files) with offline caching. | Reads course table of contents via Valence LE Content APIs. |
| **Academic Planner** | Split-view To-Do list and horizontal week-strip calendar. Distinguishes LMS submissions from manual completion. | Synchronizes assignment due dates and personal task checkpoints. |
| **Grades & Feedback** | 4-part vertical gradebook displaying published scores, weights, category breakdowns, and permitted statistics. | Consumes official published grades; respects instructor restriction flags. |
| **Discussions** | High-performance discussion reader supporting nested replies, author roles, and persistent offline drafts. | Reads thread topics and posts student replies via Valence LE Forums API. |
| **Assignments & Submissions** | Assignment overview, rubric view, due date tracking, file upload preview, and submission confirmation. | Submits student deliverables via Valence LE Dropbox multipart/mixed endpoints. |
| **Updates & Announcements** | Intelligent notification feed with unread filters, duplicate content grouping, and deep-link routing. | Polls course announcements and notification feeds via Valence LP News APIs. |
| **Telegram-Style Dock** | Minimized floating viewer tray supporting simultaneous document reading and app navigation. | Secure sandboxed display of PDF, media, and external web resources. |

---

## 3. Technical Architecture: 100% Native Dual-Platform

Niku avoids cross-platform wrapper overhead (such as React Native, Flutter, or Cordova). Instead, it implements two independent, native codebases that mirror each other in business logic, data contracts, and visual design:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        Niku Client Architecture                        │
├───────────────────────────────────┬────────────────────────────────────┤
│             Apple iOS             │              Android               │
│  • Swift 6.4 (Strict Concurrency) │  • Kotlin 2.0 & Coroutines         │
│  • SwiftUI & Observation          │  • Jetpack Compose & StateFlow     │
│  • URLSession + Keychain Services │  • OkHttp / Retrofit + Keystore    │
│  • Application Support JSON Cache │  • Android Encrypted Room / Disk   │
└───────────────────────────────────┴────────────────────────────────────┘
                                    │
                                    ▼
       ┌────────────────────────────────────────────────────────┐
       │             Layer 3: Network & Security                │
       │  • Direct TLS 1.3 to UCM Brightspace Tenant            │
       │  • RFC 7636 OAuth 2.0 PKCE Authorization               │
       │  • NO INTERMEDIARY CLOUD SERVERS                       │
       │  • ZERO ANALYTICS / TELEMETRY SERVICES                 │
       └────────────────────────────────────────────────────────┘
```

---

## 4. Current Offline Demo vs. Proposed Future Live Integration

To ensure security while developing the user interface, Niku has operated under a strict **Demo Boundary**:

| Architectural Area | Current Offline Demo Mode | Proposed Live Institutional Integration |
| :--- | :--- | :--- |
| **Data Provider** | `DemoAcademicRepository` (Local in-memory fixtures) | `BrightspaceSyncRepository` (Valence REST client + SWR cache) |
| **Student Identity** | Synthetic student *Jordan Patel* (`700654321`) | Authenticated UCM student profile via OAuth `/users/whoami` |
| **Network Traffic** | Zero outbound LMS network requests | TLS 1.3 requests directly between device and `ucmo.brightspace.com` |
| **Credentials** | None used; direct entry without login wall | Temporary OAuth 2.0 access tokens refreshed via secure refresh tokens |
| **Persistence** | Local demo file storage | Encrypted local SQLite/Room database with entity-level TTL |
| **Fallback Mode** | N/A (Always Demo) | Unauthenticated users or offline devices retain safe Demo fallback |

---

## 5. Student Data Privacy, Security & Handling Governance

Student privacy is paramount. Niku is engineered with a **zero-cloud, client-only security footprint**:

### 5.1 No Intermediary Servers (Direct-to-Institution Model)
Niku employs **no third-party proxy servers, middleware, scraping relays, or proprietary cloud backends**. Every network transaction originates on the student’s physical smartphone and terminates directly at UCM’s D2L Brightspace servers (`ucmo.brightspace.com`). No student data is ever relayed through developer-owned infrastructure.

### 5.2 Zero Analytics and Zero Tracking
The application contains **zero commercial advertising SDKs, zero behavioral analytics trackers (e.g., Firebase, Google Analytics), and zero crash-reporting telemetry tools that capture user identifiers**. Diagnostic logs are strictly local to the device console.

### 5.3 Hardware-Backed Credential Storage
* **iOS:** OAuth refresh tokens, session identifiers, and user tokens are stored exclusively in the **Apple Keychain Services** utilizing `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`.
* **Android:** Tokens are encrypted using the **Android Keystore System** via AES-256-GCM through `EncryptedSharedPreferences`.

### 5.4 Institutional FERPA Alignment
While Niku’s technical architecture minimizes data exposure by eliminating intermediary servers and external data collection, **we recognize that formal FERPA compliance requires institutional review and governance by UCM**. Niku will not connect to production student accounts until UCM IT and the Registrar's Office have reviewed and approved our data practices.

---

## 6. Requested Brightspace OAuth 2.0 Application Registration

We request that UCM Brightspace administrators register a developer client application in the UCM Brightspace instance:

### Registration Parameters:
* **Application Name:** `Niku Academic Companion`
* **Application Type:** Native / Public Client (Mobile)
* **Grant Types:** `authorization_code` with **PKCE (Proof Key for Code Exchange, RFC 7636)** and `refresh_token`
* **Redirect URIs:**
  * iOS Custom Scheme: `com.niku.app.ios://oauth-callback`
  * Android Custom Scheme: `com.niku.app.android://oauth-callback`
  * Universal/App Links (Optional): `https://niku.app/auth/callback`
* **Token Lifetime:** Standard D2L defaults (Access Token: 30 minutes; Refresh Token: 30 days rolling).

---

## 7. Requested Student-Scoped Valence API Permissions (Least Privilege)

Niku requests **strictly read-mostly, student-scoped permissions**. No instructor-level, administrative, course-editing, or grade-altering scopes are requested:

| Scope | API Domain | Valence Endpoint Reference | Justification |
| :--- | :--- | :--- | :--- |
| `users:userdata:read` | LP User Profile | `GET /d2l/api/lp/1.45/users/whoami` | Retrieves student name and avatar for personalized greeting. |
| `enrollment:orgunit:read` | LP Enrollments | `GET /d2l/api/lp/1.45/enrollments/myenrollments/` | Retrieves student's active and archived course enrollments. |
| `content:toc:read` | LE Content | `GET /d2l/api/le/1.74/{orgUnitId}/content/toc` | Reads course structure, syllabus, lecture notes, and file metadata. |
| `content:file:read` | LE Content Files | `GET /d2l/api/le/1.74/{orgUnitId}/content/topics/{id}/file` | Downloads lecture PDFs and study attachments to local disk cache. |
| `dropbox:assignments:read` | LE Dropbox | `GET /d2l/api/le/1.74/{orgUnitId}/dropbox/folders/` | Reads assignment instructions, due dates, point values, and rubrics. |
| `dropbox:assignments:submit` | LE Dropbox | `POST /d2l/api/le/1.74/{orgUnitId}/dropbox/folders/{id}/submissions` | Allows student to submit assignment files from their device. |
| `grades:grades:read` | LE Grades | `GET /d2l/api/le/1.74/{orgUnitId}/grades/values/myGradeValues/` | Reads student's own earned grades, weights, and feedback. |
| `discussions:forums:read` | LE Forums | `GET /d2l/api/le/1.74/{orgUnitId}/discussions/forums/` | Reads course discussion topics, instructions, and reply threads. |
| `discussions:posts:create` | LE Posts | `POST /d2l/api/le/1.74/{orgUnitId}/discussions/topics/{id}/posts/` | Allows student to post replies to active course discussion prompts. |
| `news:announcements:read` | LP News | `GET /d2l/api/lp/1.45/{orgUnitId}/news/` | Populates the Updates feed with course announcements. |

---

## 8. Sandbox & Non-Production Testing Requirements

To ensure complete verification prior to production rollout, we request:

1. **Test Environment Access:** Access to a UCM Brightspace staging, test, or sandbox instance (e.g., `ucmo-test.brightspace.com`).
2. **Dedicated Test Course Shells:** 2–3 populated sample course shells containing:
   * Multi-level content modules with PDF attachments.
   * Active assignments with upcoming due dates.
   * Discussion forums with nested reply threads.
   * Published gradebook items with category weights.
3. **Synthetic Test Student Credentials:** A test student user account (unaffiliated with real institutional PII) to validate the end-to-end OAuth flow, token refresh, and SWR sync engine.

---

## 9. Academic Integrity, Proctoring & Quiz Governance

Niku is intentionally designed to protect academic integrity and respect instructor autonomy:

### 9.1 Proctored Assessments (Respondus LockDown Browser)
* **Policy:** Niku **never attempts to bypass, embed, or emulate Respondus LockDown Browser or proctored assessments**.
* **Enforcement:** If an exam or quiz specifies `requiresLockDownBrowser = true`, Niku immediately locks out mobile taking, displays a conspicuous academic integrity advisory notice, and instructs the student to use an official university lab workstation or authorized desktop computer.

### 9.2 High-Stakes Quizzes & Forms
* **Policy:** Unproctored web quizzes are opened in a sandboxed, authenticated web view.
* **Eviction Guard:** Active quiz sessions are permanently protected against background cache eviction and accidental window closure, preventing answer loss while upholding testing boundaries.

### 9.3 Instructor-Restricted Grade Statistics
* **Policy:** Instructors frequently withhold class grade statistics (mean, median, standard deviation) for pedagogical or privacy reasons.
* **Enforcement:** Niku strictly honors Brightspace's `classStatsPermitted` boolean flag. If an instructor disables class statistics, Niku displays a locked indicator with an explanation and **never fabricates or guesses class distributions**.

---

## 10. Key Questions for UCM IT & LMS Administrators

To assist our engineering team in finalizing the live integration architecture, we welcome guidance on the following institutional questions:

1. **OAuth Registration Process:** Does UCM manage Brightspace OAuth client credentials locally within the Brightspace Admin Tools, or must application registration be routed through the central D2L Developer Portal?
2. **Single Sign-On (SSO) Integration:** Does UCM utilize SAML 2.0 / Central Authentication Service (CAS) for Brightspace web authentication, and does the standard D2L OAuth authorization endpoint smoothly redirect through UCM's identity provider (e.g., Microsoft Entra ID)?
3. **API Rate Limiting:** What specific API rate limiting or throttling policies (requests per minute/hour) are configured on UCM's Brightspace instance?
4. **Content Delivery Caching:** Are course content topic files served directly from Brightspace Valence endpoints or redirected to Amazon S3 / Akamai CDN signed URLs?
5. **Student Governance & Pilot Timeline:** What committee, security review board, or student affairs review is required before conducting an opt-in beta pilot with a cohort of UCM Computer Science students?

---

## 11. Conclusion & Next Steps

Niku represents a modern, student-centric advancement in higher education technology, engineered with rigorous native engineering standards and deep respect for student privacy and institutional security.

We look forward to meeting with UCM Academic Technology leadership to demonstrate Niku in action, review the code, and establish a collaborative path forward.

**Contact:**  
Niku Mobile Project Team  
Email: `engineering@niku.app` / `jordan.patel@ucmo.edu` (Demo Reference)  
Repository: `https://github.com/arya-sianati/niku-mobile`
