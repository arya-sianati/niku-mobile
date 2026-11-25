# Niku — Demo Data & Documentation Consistency Report

**Document Version:** 1.2.0 (Stage Closure Reconciled — `v0.1.0-demo`)  
**Target Baseline:** `main` @ `ec5b5ae` (`v0.1.0-demo`, PRs #1–#5 merged) — UCM Demo Readiness & Institutional Authorization Preparation  
**Source of Truth:** 
- iOS: `ios/Sources/Niku/Core/AcademicDataProvider.swift` & `ios/Sources/Niku/Core/InstitutionConfig.swift`
- Android: `android/app/src/main/java/com/niku/app/data/DemoAcademicRepository.kt` & `android/app/src/main/java/com/niku/app/model/InstitutionConfig.kt`

---

## 1. Executive Summary

This report establishes the data integrity and architectural consistency of synthetic academic demonstration data across Niku's native iOS and Android applications. 

To prepare for institutional review by the University of Central Missouri (UCM) IT and Brightspace administration, all sample records, student personas, course catalogs, activities, rubrics, and discussion threads have been audited against the authoritative native source code (`main` @ `ec5b5ae`, `v0.1.0-demo`) for:
1. **Persona Consistency:** Unification around the approved student persona **Jordan Patel** at UCM.
2. **Cross-Platform Domain Parity:** Alignment of all 6 courses (codes, titles, instructors, published grades, credits, `classStatsPermitted` policies), proctoring/quiz guardrails, and persistence/sync semantics across iOS (`AcademicDataProvider.swift`) and Android (`DemoAcademicRepository.kt`), while explicitly documenting platform-specific fixture IDs and task counts.
3. **Demo Transparency:** Conspicuous labeling of all synthetic records and simulated actions to ensure no test data is ever mistaken for live institutional records.
4. **Correction of Documentation Drift:** Resolution of historical documentation anomalies:
   - Corrected legacy reference to "Alex Rivera" in `docs/BRIGHTSPACE_API_COVERAGE.md` (Alex Rivera is a synthetic peer student/collaborator in CS 4300 on iOS).
   - Corrected course titles, credits, instructor names, published grades, and class statistics to reflect actual app data contracts.
   - Replaced unverified draft student ID (`700654321`) with actual in-code identifiers.

---

## 2. Persona & Institutional Identity Audit

### 2.1 Approved Student Persona: Jordan Patel

The sole approved student profile across both native applications is **Jordan Patel**:

| Attribute | iOS Native (`InstitutionConfig.swift`) | Android Native (`InstitutionConfig.kt`) | Consistency Status |
| :--- | :--- | :--- | :---: |
| **Full Name** | Jordan Patel | Jordan Patel | **Identical** |
| **Sample Badge** | Fictional sample student (`isSampleProfile: true`) | Fictional sample student (`sampleBadge`) | **Identical** |
| **Student Identifier** | `demo-jordan-patel` | `UCM-DEMO-4092` | **Platform Identifiers** |
| **Institutional Email** | `jordan.patel@ucmo.edu` (fictional display) | `jordan.patel@ucmo.edu` (fictional display) | **Identical** |
| **Academic Standing** | Senior | Senior (`classification = "Senior"`) | **Identical** |
| **Degree Program** | B.S. Computer Science & Mathematics | B.S. Computer Science & Mathematics | **Identical** |
| **Institution** | University of Central Missouri (UCM) | University of Central Missouri (UCM) | **Identical** |
| **Tenant Identifier** | `ucm` (`ucm-missouri`) | `UCM` / `ucm` (`host = "ucm.brightspace.com"`) | **Identical** |
| **LMS Platform** | Brightspace | Brightspace | **Identical** |

> [!NOTE]
> Historical documentation previously contained an unverified student ID `700654321` and degree string `B.S. Computer Science & Data Science`. The native source code across both iOS and Android authoritatively specifies `B.S. Computer Science & Mathematics` with platform-specific synthetic identifiers (`demo-jordan-patel` / `UCM-DEMO-4092`). Fictional student emails are strictly visual sample labels and must never be used for real communications.

### 2.2 Clarification of "Alex Rivera" Role

* **Audit Finding:** A legacy note in `docs/BRIGHTSPACE_API_COVERAGE.md` (Domain 1: User Profile) historically listed `"Alex Rivera"` as the demo student persona.
* **Actual Source Code Role:** In both native codebases, **Alex Rivera** (`ppl-cs4300-3`, `arivera.demo@ucmo.edu`) is a synthetic peer student and group partner in `CS 4300 Database Systems` (Group 2: "Query Optimizers", alongside Jordan Patel and Rohan Mehta).
* **Correction Applied:** `docs/BRIGHTSPACE_API_COVERAGE.md` Section 1 has been reconciled to designate **Jordan Patel** as the authenticated student persona, while Alex Rivera retains their approved role as a peer classmate in collaborative fixtures.

---

## 3. Academic Terms & Course Catalog Consistency

Niku provisions a realistic four-course active semester plus a two-course archived semester to demonstrate historical term navigation.

### 3.1 Term Definitions

* **Active Term:** `Fall 2026` (`term-fall-2026`) — Active semester for daily workflow.
* **Archived Term:** `Spring 2026` (`term-spring-2026`) — Concluded semester for historical transcript, grade, and course review.

### 3.2 Authoritative Course Catalog Alignment Matrix

All data below reflects the exact, authoritative values compiled and running in iOS (`AcademicDataProvider.swift`) and Android (`DemoAcademicRepository.kt`):

| Course Code | Actual Title | Actual Instructor | Credits | Published Grade | Status | Class Stats Allowed? | Class Statistics Breakdown |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :--- |
| **CS 4120** | Mobile Application Development | Dr. Elena Vance | 3 | **94.2% (A)** | Active | **Yes** | Mean: 86.5%, Median: 88.0%, High: 99.1%, Low: 68.4% |
| **CS 4300** | Database Systems | Prof. Marcus Sterling | 3 | **91.0% (A-)** | Active | **Yes** | Mean: 83.8%, Median: 85.2%, High: 97.5%, Low: 64.0% |
| **MATH 3010** | Linear Algebra | Dr. Mei Chen | 3 | **88.4% (B+)** | Active | **No** | *Hidden by instructor in Brightspace* |
| **ENGL 2100** | Technical Communication | Prof. Hannah Miller | 3 | **96.1% (A)** | Active | **Yes** | Mean: 89.1%, Median: 90.0%, High: 98.5%, Low: 74.0% |
| **CS 3500** | Software Engineering (Archived) | Dr. Priya Nair | 3 | **93.5% (A)** | Concluded | **Yes** | Mean: 85.2%, Median: 86.5%, High: 97.5%, Low: 68.0% |
| **MATH 2410** | Discrete Structures (Archived) | Dr. Robert Hayes | 3 | **90.0% (A-)** | Concluded | **No** | *Unavailable for archived term* |

### 3.3 Reconciled Discrepancy Summary

The following discrepancies between legacy documentation and actual source code are permanently corrected:

| Entity | Field | Legacy Documentation (Incorrect) | Native Source Code (Authoritative) | Status |
| :--- | :--- | :--- | :--- | :---: |
| **CS 4300** | Published Grade | 89.5% (B+) | **91.0% (A-)** | Reconciled |
| **CS 4300** | Title | Database Theory & Systems | **Database Systems** | Reconciled |
| **CS 4300** | Instructor | Prof. Marcus Robinson | **Prof. Marcus Sterling** | Reconciled |
| **MATH 3010** | Published Grade | 91.8% (A-) | **88.4% (B+)** | Reconciled |
| **MATH 3010** | Title | Applied Linear Algebra | **Linear Algebra** | Reconciled |
| **MATH 3010** | Instructor | Prof. Elena Rostova | **Dr. Mei Chen** | Reconciled |
| **MATH 3010** | Credits | 4 Credits | **3 Credits** | Reconciled |
| **ENGL 2100** | Published Grade | 96.0% (A) | **96.1% (A)** | Reconciled |
| **ENGL 2100** | Title | Technical Writing in Computing | **Technical Communication** | Reconciled |
| **ENGL 2100** | Instructor | Prof. Rachel Sterling | **Prof. Hannah Miller** | Reconciled |
| **CS 3500** | Published Grade | 95.0% (A) | **93.5% (A)** | Reconciled |
| **CS 3500** | Instructor | Prof. Sarah Jenkins | **Dr. Priya Nair** | Reconciled |
| **MATH 2410** | Published Grade | 88.0% (B+) | **90.0% (A-)** | Reconciled |
| **MATH 2410** | Instructor | Prof. Michael Chang | **Dr. Robert Hayes** | Reconciled |

---

## 4. Academic Activities, Quizzes & Proctoring Constraints

Both platforms provision comprehensive sample academic activities across all active and archived courses (**14** `Activity` fixtures on iOS in `AcademicDataProvider.swift` using `act-*` identifiers and **15** `AcademicTask` fixtures on Android in `DemoAcademicRepository.kt` using `task-*` identifiers). While fixture IDs, relative due-date offsets, and course-specific activity counts vary slightly by platform (and iOS defines `ClassStatistics` per graded item while Android defines course-level and item-level `GradeClassStats`), both datasets enforce identical domain behaviors and institutional policies—and neither renders class schedules in Home or Calendar UI.

### 4.1 Assessment & Proctoring Governance

1. **LockDown Browser Guard:**
   * **Target:** `MATH 3010` Midterm Exam 2 (**`Midterm Exam 2: Vector Spaces & Eigenvalues`** / `act-math3010-exam2` on iOS, 150 pts, +8d; **`Midterm Exam 2 — Eigenvalues`** / `task-math3010-exam2` on Android, 100 pts, +5d).
   * **Rule:** Configured with `requiresLockDownBrowser = true`.
   * **Behavior:** Both iOS and Android render an explicit proctoring advisory card informing the student that Respondus LockDown Browser is required on an institutional lab workstation or authorized desktop. Mobile taking and Telegram-style dock minimization are strictly inhibited.
2. **Interactive Web Fallback:**
   * **Target:** `CS 4300` Quiz 3 (**`Quiz 3: Transaction Isolation & MVCC`** / `act-cs4300-quiz3` on iOS, +1d; **`Relational Algebra Quiz 3`** / `task-cs4300-today` on Android, today).
   * **Rule:** Configured with `hasActiveQuizOrForm = true`.
   * **Behavior:** Launches inside the in-app web viewer (with a secondary external browser option on Android). Both platforms enforce a confirmation prompt before closing to prevent accidental loss of unsubmitted answers.

---

## 5. Visual Demo Indicators & Disclaimers

To satisfy institutional demonstration requirements, every surface displaying synthetic data or handling simulated actions includes clear indicators:

1. **Global Chrome:**
   * The Home tab hero card displays a prominent `Demo / Sample Data` badge (`DemoModePill` on iOS / `DemoBadgeChip` on Android).
   * The Settings view displays `University of Central Missouri (UCM)` and a dedicated status card: *Demo Mode — Official Brightspace API Authorization Pending*.
2. **Simulated Assignment Submissions:**
   * Action buttons read `Submit Assignment` -> `Confirm Submission` with an explicit Demo Mode message (iOS) and `Submit (Demo)` -> `Confirm & Submit (Demo)` (Android).
   * File pickers support system files, photos, and camera capture on both platforms, plus bundled tap-to-stage `Sample Deliverables` chips on Android.
   * Submission confirmations display a local timestamp with a clear note indicating simulated local Demo Mode recording.
3. **Simulated Discussion Forum Posts:**
   * Action buttons read `Post` (`Write a local demo reply...`) on iOS and `Post Reply (Demo)` on Android.
   * User posts render immediate optimistic feedback with Jordan Patel as author.
4. **Course Content:**
   * A local-sync notice explains: *Saved locally — syncs with Brightspace when authorized.* (iOS footer) / *Saved locally — syncs to Brightspace when authorized* (Android banner).

---

## 6. Audit Sign-Off

The synthetic datasets on `main` @ `ec5b5ae` (tagged `v0.1.0-demo`, PRs #1–#5 merged) are confirmed to be:
* Aligned across iOS and Android on student persona, UCM configuration, course catalog, published grades, `classStatsPermitted` gating, proctoring boundaries, and offline persistence semantics (with documented platform-specific fixture IDs and activity/task counts).
* Free from any real student PII or confidential institutional data.
* Structured consistently with D2L Brightspace Valence data contracts.
