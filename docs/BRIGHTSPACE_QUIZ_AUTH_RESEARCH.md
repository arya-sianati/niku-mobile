# Niku — Brightspace Quiz Authentication, Web Sessions & Proctoring Architecture

**Technical Brief & IT Governance Specification for University of Central Missouri (UCM)**  
*Document Version: 1.0.0 — Target LMS: D2L Brightspace (Valence REST API v1.67+)*

---

## 1. Executive Summary & Problem Formulation

Mobile academic clients face an architectural dilemma when handling interactive assessments: **D2L Brightspace does not provide a public native REST API for interactive quiz question delivery, response capture, or examination proctoring.**

While grades, due dates, time limits, and attempt statistics are exposed via the D2L Valence REST API, taking an interactive quiz requires the full D2L Quizzing Web Engine (`/d2l/lms/quizzing/...`). 

This document addresses three critical integration challenges:
1. **The Dual Authentication Barrier:** Bridging stateless OAuth 2.0 Bearer tokens to stateful, cookie-based Brightspace web sessions.
2. **Browser Execution Contexts:** Evaluating `SFSafariViewController` and Chrome Custom Tabs versus embedded WebViews regarding Single Sign-On (SSO), cookie persistence, and security.
3. **High-Stakes Proctoring:** Enforcing Respondus LockDown Browser restrictions to safeguard institutional academic integrity.
4. **Administrator Onboarding Checklist:** Providing UCM IT with an exact, actionable specification for registering Niku as an enterprise OAuth 2.0 application.

---

## 2. OAuth 2.0 Token vs. Web Session Separation

The fundamental technical obstacle in assessment rendering is the architectural division between Valence API authentication and Brightspace web server session state:

```
┌────────────────────────────────────────────────────────────────────────┐
│                        Niku Mobile Application                         │
│       Holds OAuth 2.0 Access Token ("Authorization: Bearer <jwt>")     │
└───────────────────┬────────────────────────────────┬───────────────────┘
                    │                                │
     Direct REST Calls (JSON)         Web Assessment Launch (HTML)
                    │                                │
                    ▼                                ▼
┌──────────────────────────────────────┐  ┌──────────────────────────────┐
│        D2L Valence REST APIs         │  │   D2L Brightspace Web LMS    │
│    (/d2l/api/lp/..., /api/le/...)    │  │  (/d2l/lms/quizzing/user/...)│
├──────────────────────────────────────┤  ├──────────────────────────────┤
│ • Stateless Bearer Token             │  │ • Stateful Cookie-Based Auth │
│ • Validates cryptographic signature  │  │ • Requires 'd2lSessionVal' & │
│ • Returns structured JSON data       │  │   'd2lSecureSessionVal'      │
│ • REJECTS Cookie Headers             │  │ • REJECTS 'Authorization' hdr│
└──────────────────────────────────────┘  └──────────────────────────────┘
```

### Why Passing a Bearer Token to a Quiz Webpage Fails

1. **Header Stripping by Web Browsers:** Standard browser engines (`WKWebView`, Safari, Chrome) do not permit injecting custom `Authorization` headers into top-level page navigations, frame navigations, or form posts.
2. **Web Server Rejection:** The Brightspace web application layer (running on ASP.NET / IIS) inspects incoming requests for HTTP session cookies (`d2lSessionVal`, `d2lSecureSessionVal`, `D2LState`). An HTTP `GET /d2l/lms/quizzing/user/quiz_summary.d2l` containing only an `Authorization: Bearer` header is rejected immediately with an HTTP 302 redirect to the campus login page or HTTP 403 Forbidden.

### The Brightspace Session Bridge Mechanisms

To transition a student from a native mobile screen into an authenticated quiz web session, Brightspace supports three integration patterns:

```mermaid
sequenceDiagram
    autonumber
    actor Student as Student
    participant App as Niku Client
    participant API as Valence REST API
    participant Web as Brightspace Web / SSO

    Student->>App: Tap "Start Quiz" in Task Detail
    Note over App: App holds OAuth Bearer Token
    App->>API: POST /d2l/api/lp/{ver}/auth/loginToken (with Bearer Token)
    API-->>App: 200 OK + Single-Use Login Token (TTL: 60s)
    
    App->>Web: Launch SFSafariViewController / Custom Tab
    Note over App,Web: URL: /d2l/lp/auth/login/loginToken.d2l?loginToken=...&target=/d2l/lms/quizzing/...
    
    Web->>Web: Validate Login Token & Issue Session Cookies
    Web-->>Student: Set-Cookie: d2lSessionVal; d2lSecureSessionVal (HttpOnly, Secure)
    Web-->>Student: 302 Redirect to Quiz Entry Page
    Note over Student,Web: Student completes quiz within secure session
```

#### Pattern A: Valence Single-Use Login Token Exchange (Recommended)
1. Niku dispatches an authenticated REST request:
   `POST /d2l/api/lp/{version}/auth/loginToken`
2. Brightspace verifies the Bearer token and returns a cryptographically signed, single-use, 60-second `loginToken`.
3. Niku constructs the secure bridge URL:
   `https://ucmo.brightspace.com/d2l/lp/auth/login/loginToken.d2l?loginToken={token}&target={encodedQuizUrl}`
4. Niku presents this URL inside `SFSafariViewController` or Chrome Custom Tabs.
5. The Brightspace web server consumes the login token, generates official session cookies (`d2lSessionVal` and `d2lSecureSessionVal`), and redirects the browser directly into the target quiz runner.

#### Pattern B: Quicklink Resolution with Campus IdP SSO Persistence
1. Niku invokes the universal Brightspace Quicklink handler:
   `https://ucmo.brightspace.com/d2l/common/dialogs/quickLink/quickLink.d2l?ou={orgUnitId}&type=quiz&rcode={quizId}`
2. When launched within `SFSafariViewController` or Chrome Custom Tabs, the browser reuses the existing campus SSO session (Microsoft Entra ID / CAS cookie jar).
3. The student is authenticated instantly without entering credentials, and arrives directly at the quiz summary screen.

---

## 3. Browser Execution Contexts: SFSafariViewController vs. Embedded WebViews

A foundational security decision is choosing between **System-Managed Browser Viewers** (`SFSafariViewController` on iOS, Chrome Custom Tabs on Android) and **Embedded In-App WebViews** (`WKWebView` on iOS, `android.webkit.WebView` on Android).

| Security & Architectural Vector | System-Managed Viewers (`SFSafariViewController` / Custom Tabs) | Embedded WebViews (`WKWebView` / Android WebView) |
| :--- | :--- | :--- |
| **Campus SSO Session Sharing** | **Full Cookie Sharing:** Shares the system Safari/Chrome cookie store. Existing campus login persists. | **Isolated / Sandboxed:** Starts with empty cookies. Requires students to log into UCM SSO again on every launch. |
| **Credential & Password Managers** | **Native Integration:** AutoFill, Face ID, Touch ID, Apple Keychain, and Google Autofill operate seamlessly. | **Severely Restricted:** Often fails to trigger system password auto-fill or biometric prompt. |
| **Modern Multi-Factor Auth (MFA)** | **Full Hardware Support:** Hardware security keys (FIDO2 / YubiKey, WebAuthn) work out of the box. | **Broken / Blocked:** WebAuthn and passkeys are frequently unsupported or throw security exceptions in WebViews. |
| **Google & Identity Provider Security** | **100% Compliant:** Meets Google, Microsoft, and Okta OAuth browser security standards. | **Actively Blocked:** Google Identity and enterprise IdPs outright reject authentication attempts from embedded WebViews (`disallowed_useragent`). |
| **Credential Interception Risk** | **Zero Risk:** App process cannot inject scripts, read cookies, or inspect user keystrokes/passwords. | **High Security Risk:** Host app has full DOM access and could inspect student credentials or assessment answers. |
| **Maintenance Overhead** | **Low:** Platform vendor handles cookie updates, TLS trust, and browser engine patches. | **High:** Requires bespoke cookie synchronization, JavaScript injection bridges, and memory pool management. |

### Architectural Decision

For **proposed live UCM SSO operation**, Niku adopts **`SFSafariViewController` (iOS)** and **Chrome Custom Tabs (Android)** for authenticated quiz executions and external LTI integrations (preserving campus IdP cookies and MFA security). In the current offline **Demo Mode (`v0.1.0-demo`)**, sample quizzes launch in the dockable in-app web viewer (`NativeWebViewer` / `WebViewerContent`) protected by `hasActiveQuizOrForm` close-confirmation guards, alongside an external browser option (`CustomTabsIntent` on Android). Embedded WebViews are otherwise reserved for static HTML course notes and offline document previews.

---

## 4. Brightspace Pulse SSO Patterns Deconstructed

D2L's official mobile application, **Brightspace Pulse**, employs an identical dual-tier architecture:

1. **Native Client for Content & Updates:** Pulse utilizes the D2L Valence API to synchronize grades, announcements, and upcoming deadlines, rendering them in a native mobile interface.
2. **Web Delegation for Interactive Assessments:** When a student taps a quiz or survey in Pulse, Pulse does not execute an embedded quiz engine. Instead:
   * Pulse resolves the destination URL.
   * Pulse initiates an authenticated browser session (Chrome Custom Tab / Safari View Controller) using the single-use login token bridge.
   * Upon quiz submission, the web runner redirects to a registered redirect scheme (`d2lapp://`), signaling Pulse to close the browser sheet, revalidate the activity status via SWR, and update the task to "Completed".

Niku implements this industry-standard workflow, ensuring students experience zero disruption while maintaining strict compliance with D2L application architecture.

---

## 5. Respondus LockDown Browser: Security Protocols & Guardrails

Respondus LockDown Browser (LDB) is a specialized, hardened client used across higher education to secure high-stakes online examinations. Understanding its operational mechanics is essential for preventing student assessment failures.

### How LockDown Browser Enforces Security

When an instructor checks "Require Respondus LockDown Browser for this quiz" in Brightspace:

```
┌────────────────────────────────────────────────────────────────────────┐
│              Brightspace Quiz Engine (Server-Side Check)               │
├────────────────────────────────────────────────────────────────────────┤
│ 1. Inspects User-Agent for "LockDownBrowser" signature token           │
│ 2. Initiates proprietary cryptographic challenge-response handshake    │
│ 3. Verifies that request originates from an authentic Respondus binary │
└───────────────────────────────────┬────────────────────────────────────┘
                                    │
               ┌────────────────────┴────────────────────┐
               │                                         │
        Handshake Succeeded                       Handshake Failed
               │                                         │
               ▼                                         ▼
┌──────────────────────────────┐        ┌────────────────────────────────┐
│ Permit Exam Attempt Delivery │        │ HTTP 403 / Access Denied Page: │
│ Deliver questions to student │        │ "You must use Respondus        │
└──────────────────────────────┘        │  LockDown Browser to take this │
                                        │  quiz." (Attempt blocked)      │
                                        └────────────────────────────────┘
```

1. **OS-Level Restriction:** LDB runs in a dedicated full-screen desktop/tablet process that disables keyboard navigation (Alt+Tab, Cmd+Tab), prevents screen capture/recording, disables secondary monitors, blocks virtual machines, and terminates unauthorized background applications (chat, terminal, browser tools).
2. **Cryptographic Signature Verification:** The D2L server sends an encrypted security challenge. LockDown Browser signs this challenge using an embedded OEM certificate. A standard browser, Custom Tab, or mobile app cannot solve this challenge.

### Why Mobile Apps Cannot and Must Not Emulate LockDown Browser

Any attempt by a third-party mobile app to spoof the `User-Agent` header or inject JavaScript to bypass LockDown Browser is both technically futile and ethically unacceptable:
* **Immediate Block:** The D2L server detects the absence of the cryptographic handshake and returns an immediate HTTP 403 error.
* **Academic Integrity Risk:** Bypassing security checks triggers an audit log entry in Brightspace's Proctoring Dashboard, potentially subjecting the student to academic integrity sanctions.

### Niku's Proactive LockDown Browser Guardrail Architecture

To protect students from entering a broken assessment state, Niku implements a multi-layer guardrail:

```mermaid
flowchart TD
    Tap[Student taps Assessment in Niku] --> Check{Quiz requires LockDown Browser?}
    Check -->|No: Standard Web Quiz| Launch[Launch SFSafariViewController / Custom Tab]
    Check -->|Yes: requiresLockDownBrowser == true| Block[Block In-App Web Browser Launch]
    
    Block --> Dialog[Present Respondus Restriction Dialog]
    Dialog --> Explain["Explain Requirement:\n• High-stakes proctored exam\n• Must use official Respondus desktop application\n• Display due date, time limit, and points"]
    Dialog --> Direct["Provide Guidance:\n• Direct student to UCM Campus Computer Labs\n• Link to UCM IT LockDown Browser download portal"]
```

1. **API Metadata Inspection:** Niku reads the `requiresLockDownBrowser` flag from the quiz metadata (`Activity.requiresLockDownBrowser = true`).
2. **Pre-Flight Launch Gate:** If `requiresLockDownBrowser == true`, the "Start Quiz" button transforms into an informative **"Requires LockDown Browser"** card.
3. **Modal Information Dialog:** Tapping the card opens a dedicated guidance sheet:
   * Explains that this assessment is proctored and cannot be taken within a mobile browser.
   * Summarizes the points possible, time limit, and closing deadline.
   * Directs the student to use a UCM campus computer lab workstation or their personal laptop with the official Respondus LockDown Browser application installed.
   * Provides a direct link to the UCM IT software center.

---

## 6. UCM Administrator Onboarding & Registration Checklist

To transition Niku from Demo Mode (`isDemoMode = true`) to live campus operation, an authorized **UCM Brightspace Administrator** (or IT LMS Manager) must complete the following registration steps within the **D2L Manage Extensibility** console.

### Section A: OAuth 2.0 Application Registration Parameters

```
Application Name:          Niku Mobile Academic Client
Application Description:   Student Academic Planner & LMS Client for UCM
Contact Email:             [UCM Brightspace Admin Contact Email] / [Project Lead Contact Email]
Client Type:               Public / Native Client (RFC 7636)
Supported Grant Types:     Authorization Code Flow with PKCE (S256)
Client Secret:             NONE (Do not issue static secret for native mobile apps)
```

### Section B: Approved Redirect URIs

The following proposed redirect URIs are candidates for whitelisting in production and testing builds (subject to UCM IT standards):

| Platform | URI Scheme / Universal Link | Purpose |
| :--- | :--- | :--- |
| **iOS / Android Custom Scheme** | `com.niku.app://oauth/callback` | Primary mobile redirect callback (or platform-specific scheme) |
| **iOS Universal Link** | `https://niku.ucmo.edu/auth/callback` | Optional production iOS app redirect |
| **Android App Link** | `https://niku.ucmo.edu/auth/callback` | Optional production Android app redirect |
| **Local Test Harness** | `http://127.0.0.1:8080/callback` | Local unit/integration test harness |

### Section C: Required Granular OAuth 2.0 Scopes

The administrator must authorize least-privilege student-role scope strings matching UCM's Brightspace release:

```
# Core User Identity & Organization
users:userdata:read
enrollment:orgunit:read
# (plus student-scoped course metadata read scope per UCM Brightspace release)

# Content, Modules & Completion
content:modules:read
content:topics:read
content:completions:write

# Assignments & Submissions
dropbox:folders:read
dropbox:submissions:write

# Discussions
discussions:forums:read
discussions:topics:read
discussions:threads:read
discussions:posts:create

# Grades & Feedback
grades:gradevalues:read
grades:statistics:read

# Calendar & Announcements
news:news:read
calendar:events:read
feed:notifications:read

# Supplementary Course Tools
checklists:checklists:read
checklists:items:write
groups:groups:read
awards:awards:read
classlist:classlist:read
lti:links:read
```

### Section D: Token Lifecycles & Revocation Rules

* **Access Token Expiration:** 60 minutes (3600 seconds).
* **Refresh Token Expiration:** 30 days with sliding window / rotation on each refresh.
* **Revocation Endpoint:** Support standard RFC 7009 token revocation (`POST /d2l/auth/oauth2/revoke`).

### Section E: Non-Production Sandbox & Test Tenant Access

Before activating Niku on UCM's production instance (`ucmo.brightspace.com`), the LMS team should provide access to UCM's non-production preview or test tenant:

* **Sandbox URL:** e.g., `https://ucm-test.brightspace.com`
* **Test Accounts Provided:**
  * `1x Student Account:` Standard enrolled student with zero elevated administrative rights.
  * `1x Instructor Account:` To adjust assignment deadlines, grades, and discussion topics during joint testing.
* **Test Course Configuration Checklist:**
  - [x] One course with **Weighted Grading** (e.g., CS 4120).
  - [x] One course with **Unweighted / Points-Based Grading** (e.g., ENGL 2100).
  - [x] One course with **Class Statistics Enabled** on grade items.
  - [x] One course with **Class Statistics Hidden** by the instructor (e.g., MATH 3010).
  - [x] At least one assignment with **File Upload Submission** enabled.
  - [x] At least one assignment with **Text-Only / On-Paper** submission.
  - [x] At least one **Standard Web Quiz** (accessible via browser).
  - [x] At least one **Respondus LockDown Browser Exam** (to verify Niku's restriction guardrail).
