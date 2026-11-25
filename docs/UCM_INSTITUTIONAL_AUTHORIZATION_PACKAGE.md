# Niku — Institutional Authorization & Technical Requirements Package
## University of Central Missouri (UCM) IT & Brightspace Administration

**Document Version:** 1.2.0 (Stage Closure Baseline — `v0.1.0-demo`)  
**Status:** Internal Demo Baseline Complete (`main` @ `ec5b5ae`, `v0.1.0-demo`) — Pending Formal Institutional Submission  
**Prepared For:** Office of Technology / Academic Technology, University of Central Missouri  
**Subject:** Proposal for D2L Brightspace Valence API Client Registration & Developer Sandbox Provisioning  
**Author:** Niku Mobile Engineering Team  
**Date:** November 2026  

---

## Executive Summary

**Niku** is a student-built, native mobile academic companion designed specifically for university students. Its mission is to enhance the mobile academic experience by offering an offline-first, high-performance interface to course workloads, upcoming deadlines, academic resources, and communication.

Currently operating in a self-contained, synthetic **Demo Mode** configured with UCM course fixtures (featuring fictional student *Jordan Patel*), Niku has reached architectural maturity across both native **iOS** (SwiftUI) and **Android** (Jetpack Compose) platforms. 

This document is prepared as a comprehensive technical proposal for UCM Academic Technology and IT leadership to:
1. Introduce Niku’s client-only technical and privacy architecture.
2. Clearly distinguish between **currently implemented offline demo capabilities** and **proposed live integration architecture**.
3. Propose the least-privilege D2L Brightspace OAuth 2.0 application scopes required for live institutional integration.
4. Request access to a UCM Brightspace Developer Sandbox or non-production staging environment.
5. Establish operational boundaries regarding academic integrity, proctoring, and student privacy.

---

## 1. Product Purpose & Value Proposition for UCM

### The Academic Challenge:
Modern learning management mobile experiences often rely on generic hybrid web-views that struggle with high latency, intermittent campus Wi-Fi, and fragmented navigation across disparate course tools. Students frequently miss critical deadlines or lose study momentum when attempting to review lecture materials on the go.

### The Niku Solution:
* **Offline-First Client Architecture:** Instant access to syllabus documents, assignments, lecture slides, and course outlines with zero spin-wait time.
* **Unified Academic Planner:** Merges Brightspace assignment due dates, quiz milestones, and personal study tasks into an integrated daily agenda and weekly strip view.
* **Focused Academic Hygiene:** Eliminates clutter by emphasizing actionable items—deadlines due today, upcoming exams, and unread course updates.
* **Respect for Academic Boundaries:** Avoids unauthorized scraping, automated bot actions, or reverse engineering by adhering exclusively to D2L's official, sanctioned Valence REST APIs.

---

## 2. Supported Student-Facing Feature Matrix

| Functional Module | Native Implementation | Brightspace Integration Scope (Proposed) |
| :--- | :--- | :--- |
| **Home (Today View)** | Aggregates today's deadlines, overdue items, completed-today count, and favorited course shortcuts. | Consumes student enrollments and upcoming calendar milestones. |
| **Courses & Content** | Hierarchical document browser (Modules, Submodules, Topic files) with offline caching. | Reads course table of contents via Valence LE Content APIs. |
| **Academic Planner** | Split-view To-Do list and horizontal week-strip calendar. Distinguishes LMS submissions from manual completion. | Synchronizes assignment due dates and personal task checkpoints. |
| **Grades & Feedback** | 4-part vertical gradebook displaying published scores, weights, category breakdowns, and permitted statistics. | Consumes official published grades; respects instructor restriction flags. |
| **Discussions** | High-performance discussion reader supporting nested replies, author roles, and persistent offline drafts. | Reads thread topics and posts student replies via Valence LE Forums API. |
| **Assignments & Submissions** | Assignment overview, rubric view, due date tracking, file upload preview, and submission confirmation. | Submits student deliverables via Valence LE Dropbox multipart/mixed endpoints. |
| **Updates & Announcements** | Intelligent notification feed with unread filters, duplicate content grouping, and deep-link routing. | Polls course announcements and notification feeds via Valence LP News APIs. |
| **Telegram-Style Dock** | Minimized floating viewer tray supporting simultaneous document reading and app navigation. | Sandboxed display of PDF, media, and external web resources. |

---

## 3. Technical Architecture: Implemented vs. Proposed Live Integration

Niku avoids cross-platform wrapper overhead (such as React Native, Flutter, or Cordova). Instead, it implements two independent, native codebases that mirror each other in business logic, data contracts, and visual design.

To provide absolute institutional clarity, the architecture is divided into what is **currently running in Demo Mode** versus what is **proposed for future live integration upon UCM approval**:

```
┌────────────────────────────────────────────────────────────────────────┐
│                   Niku Architecture Comparison                         │
├───────────────────────────────────┬────────────────────────────────────┤
│   Currently Implemented (Demo)   │     Proposed Live Integration      │
│  • 100% Native Dual-Platform      │  • Direct TLS 1.3 to UCM LMS       │
│  • Synthetic Jordan Patel Profile │  • RFC 7636 OAuth 2.0 PKCE Auth    │
│  • Offline Local Persistence      │  • Hardware Keychain / Keystore    │
│    (Application Support JSON /     │  • Stale-While-Revalidate (SWR)   │
│     SharedPreferences)            │  • Encrypted SQLite / Room Cache   │
│  • Zero Outbound Network LMS Calls│  • ZERO Intermediary Cloud Servers │
│  • Simulated Submissions & Posts  │  • ZERO Analytics / Telemetry SDKs │
│  • Proctoring & Integrity Guards  │  • Least-Privilege Scopes Only     │
└───────────────────────────────────┴────────────────────────────────────┘
```

### Architectural Comparison Matrix

| Architectural Area | Currently Implemented (Offline Demo) | Proposed Live Institutional Integration (Post-Approval) |
| :--- | :--- | :--- |
| **Data Layer** | `DemoAcademicRepository` / `AcademicDataProvider` (Local synthetic fixtures) | `BrightspaceSyncRepository` (Direct Valence REST client + SWR multi-tier cache) |
| **Student Identity** | Fictional persona *Jordan Patel* (`B.S. Computer Science & Mathematics`, Senior) | Authenticated UCM student profile via OAuth `/d2l/api/lp/{version}/users/whoami` |
| **Network Traffic** | **Zero outbound network calls** to UCM or external LMS endpoints | TLS 1.3 direct between student device and UCM Brightspace servers |
| **Middleman Servers** | **None.** No backend servers exist or are utilized | **None.** Client-to-institution direct communication model |
| **Authentication** | None required; direct launch into Demo Mode | OAuth 2.0 Authorization Code with PKCE (RFC 7636) |
| **Token Storage** | N/A (No live tokens generated or stored) | Hardware-backed: Apple Keychain Services (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) & Android Keystore (`EncryptedSharedPreferences`) |
| **Local Storage** | Unencrypted local JSON / SharedPreferences for demo drafts and preferences | Encrypted SQLite (iOS) / Encrypted Room (Android) for real student records |
| **Fallback Mode** | Always active (default) | Transparent fallback to Demo Mode if unauthenticated or offline |

---

## 4. Student Data Privacy, Security & Handling Governance

Student privacy is paramount. Niku is designed with a **client-only security footprint**:

### 4.1 No Intermediary Servers (Direct-to-Institution Model)
Niku employs **no third-party proxy servers, middleware, scraping relays, or proprietary cloud backends**. Every network transaction in the proposed live integration originates on the student’s physical smartphone and terminates directly at UCM’s D2L Brightspace servers. No student data is ever relayed through or stored on developer-owned servers.

### 4.2 Zero Analytics and Zero Tracking
The application contains **zero commercial advertising SDKs, zero behavioral analytics trackers (e.g., Firebase, Google Analytics), and zero crash-reporting telemetry tools that capture user identifiers**. Diagnostic logs are strictly local to the device developer console.

### 4.3 Proposed Hardware-Backed Credential Storage
In the live integration build:
* **iOS:** OAuth refresh tokens and session tokens will be stored exclusively in the **Apple Keychain Services** utilizing `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`.
* **Android:** Tokens will be encrypted using the **Android Keystore System** via AES-256-GCM through `EncryptedSharedPreferences`.

### 4.4 Institutional FERPA Governance
While Niku’s proposed technical architecture minimizes data exposure by eliminating intermediary servers and third-party analytics, **formal FERPA compliance requires institutional review and governance by UCM**. Niku will not connect to live institutional data until UCM IT, Academic Technology, and the Registrar's Office have evaluated and approved our data practices.

---

## 5. Proposed Brightspace OAuth 2.0 Application Registration

We propose that UCM Brightspace administrators evaluate the following developer client registration parameters:

### Proposed Registration Parameters:
* **Application Name:** `Niku Academic Companion`
* **Application Type:** Native / Public Client (Mobile)
* **Grant Types:** `authorization_code` with **PKCE (Proof Key for Code Exchange, RFC 7636)** and `refresh_token`
* **Proposed Redirect URIs (Subject to Institutional Standard):**
  * Primary Mobile Custom Scheme: `com.niku.app://oauth/callback` (matching `com.niku.app` bundle/application ID; or platform-specific schemes if preferred by UCM IT)
  * Universal / App Link (Optional Production Link): `https://niku.ucmo.edu/auth/callback`
* **Token Lifetime:** D2L default rolling tokens (Access Token: 30 minutes; Refresh Token: 30 days rolling, revocable at any time by UCM administrators).

---

## 6. Proposed Student-Scoped Valence API Permissions (Least Privilege)

Niku requests **strictly read-mostly, student-scoped permissions**. No instructor-level, administrative, course-editing, or grade-altering scopes are requested:

| Scope (Proposed) | API Domain | Valence Endpoint Reference | Justification |
| :--- | :--- | :--- | :--- |
| `users:userdata:read` | LP User Profile | `GET /d2l/api/lp/1.45/users/whoami` | Retrieves student name and profile badge for in-app greeting. |
| `enrollment:orgunit:read` | LP Enrollments | `GET /d2l/api/lp/1.45/enrollments/myenrollments/` | Retrieves student's active and archived course enrollments. |
| `content:toc:read` | LE Content | `GET /d2l/api/le/1.74/{orgUnitId}/content/toc` | Reads course structure, syllabus, lecture notes, and file metadata. |
| `content:file:read` | LE Content Files | `GET /d2l/api/le/1.74/{orgUnitId}/content/topics/{id}/file` | Downloads lecture PDFs and study attachments to local disk cache. |
| `dropbox:assignments:read` | LE Dropbox | `GET /d2l/api/le/1.74/{orgUnitId}/dropbox/folders/` | Reads assignment instructions, due dates, point values, and rubrics. |
| `dropbox:assignments:submit` | LE Dropbox | `POST /d2l/api/le/1.74/{orgUnitId}/dropbox/folders/{id}/submissions` | Allows student to submit assignment files directly from mobile device. |
| `grades:gradevalues:read` | LE Grades | `GET /d2l/api/le/1.74/{orgUnitId}/grades/values/myGradeValues/` | Reads student's own earned grades, weights, and feedback (plus `grades:statistics:read` only where `classStatsPermitted` is enabled). |
| `discussions:forums:read` | LE Forums | `GET /d2l/api/le/1.74/{orgUnitId}/discussions/forums/` | Reads course discussion topics, instructions, and reply threads. |
| `discussions:posts:create` | LE Posts | `POST /d2l/api/le/1.74/{orgUnitId}/discussions/topics/{id}/posts/` | Allows student to post replies to active course discussion prompts. |
| `news:news:read` | LE News | `GET /d2l/api/le/1.74/{orgUnitId}/news/` | Populates course announcements and updates feeds (with `feed:notifications:read` / LP `/feed/` subject to UCM verification). |

> [!NOTE]
> All Valence versions and endpoint paths referenced above reflect official D2L Valence documentation. Actual scope identifiers and API versions are subject to confirmation with UCM's Brightspace deployment version.

---

## 7. Sandbox & Non-Production Testing Proposal

To ensure complete verification prior to any production student pilot, we propose:

1. **Test Environment Access:** Access to a UCM Brightspace test, staging, or sandbox instance.
2. **Dedicated Test Course Shells:** 2–3 populated sample course shells containing:
   * Multi-level content modules with PDF attachments.
   * Active assignments with upcoming due dates.
   * Discussion forums with nested reply threads.
   * Published gradebook items with category weights.
3. **Synthetic Test Student Account:** A test student user account (unaffiliated with real institutional PII) to validate the end-to-end OAuth flow, token refresh, and SWR sync engine without exposing student records.

---

## 8. Academic Integrity, Proctoring & Assessment Boundaries

Niku is intentionally designed to protect academic integrity and respect instructor autonomy:

### 8.1 Proctored Assessments (Respondus LockDown Browser)
* **Policy:** Niku **never attempts to bypass, embed, or emulate Respondus LockDown Browser or proctored assessments**.
* **Enforcement:** If an exam or quiz specifies `requiresLockDownBrowser = true` (e.g., `MATH 3010` Midterm Exam 2), Niku immediately locks out mobile taking, displays an academic integrity advisory notice, and directs the student to an authorized university testing lab workstation or approved desktop computer.

### 8.2 Interactive Quizzes & Forms
* **Policy:** Web-based quizzes (e.g., `CS 4300` Quiz 3) launch in an in-app web viewer in Demo Mode (`hasActiveQuizOrForm = true`) and delegate to OS-managed browser sessions (`SFSafariViewController` / Chrome Custom Tabs) for live campus SSO.
* **Safety Guard:** Active quiz/form sessions are protected against background eviction and accidental closure, prompting for confirmation before discarding unsubmitted answers.

### 8.3 Instructor-Restricted Grade Statistics
* **Policy:** Instructors frequently withhold class grade statistics (mean, median, standard deviation) for pedagogical or privacy reasons.
* **Enforcement:** Niku strictly honors Brightspace's `classStatsPermitted` boolean flag. In courses where statistics are withheld (e.g., `MATH 3010`), Niku displays a locked indicator with an explanation and **never fabricates or guesses class distributions**.

---

## 9. Key Technical Inquiries for UCM IT & LMS Administrators

To assist our engineering team in refining the live integration architecture, we welcome institutional guidance on:

1. **OAuth Registration Process:** Does UCM manage Brightspace OAuth client registrations locally via Brightspace Admin Tools, or must registration route through the central D2L Developer Portal?
2. **Single Sign-On (SSO) Integration:** Does UCM utilize SAML 2.0 / Central Authentication Service (CAS) for Brightspace web authentication, and does the standard D2L OAuth authorization endpoint smoothly redirect through UCM's identity provider (e.g., Microsoft Entra ID)?
3. **API Rate Limiting:** What specific API rate limiting or throttling policies (requests per minute/hour) are enforced on UCM's Brightspace instance?
4. **Content Delivery Caching:** Are course content topic files served directly from Brightspace Valence endpoints or redirected to Amazon S3 / Akamai CDN signed URLs?
5. **Student Governance & Pilot Review:** What committee, security review board, or student affairs review is required before conducting an opt-in beta pilot with a cohort of UCM Computer Science students?

---

## 10. Conclusion & Contact Information

Niku represents a modern, student-centric advancement in mobile academic technology, engineered with native performance standards and deep respect for student privacy and institutional security.

We look forward to demonstrating Niku in action for UCM Academic Technology leadership, reviewing the source code, and establishing a collaborative path forward.

**Institutional Contacts & Engineering Leads:**  
- **Student Project Lead:** `[Project Lead Name — Lead Mobile Engineer, UCM Computer Science]`
- **Lead Contact Email:** `[Project Lead University / Authorized Contact Email]`
- **Faculty Advisor / Department Sponsor:** `[Department of Computer Science & Mathematics Sponsor]`
- **Repository:** `https://github.com/arya-sianati/niku-mobile`

*(Note: `jordan.patel@ucmo.edu` is a synthetic demo profile string within the client fixture and is not an active email address).*
