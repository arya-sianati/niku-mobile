# Niku — Demo Data & Documentation Consistency Report

**Document Version:** 1.0.0  
**Target Milestone:** UCM Demo Readiness & Institutional Authorization Preparation  
**Scope:** iOS (`ios/Sources/Niku/Core/`) & Android (`android/app/src/main/java/com/niku/app/`)

---

## 1. Executive Summary

This report establishes the data integrity and architectural consistency of synthetic academic demonstration data across Niku's native iOS and Android applications. 

To prepare for institutional review by the University of Central Missouri (UCM) IT and Brightspace administration, all sample records, student personas, course catalogs, activities, rubrics, and discussion threads have been audited for:
1. **Persona Consistency:** Unification around the approved student persona **Jordan Patel** at UCM.
2. **Cross-Platform Equivalence:** Exact alignment of entities, IDs, due dates, scores, and weights between iOS (`AcademicDataProvider.swift`) and Android (`DemoAcademicRepository.kt`).
3. **Demo Transparency:** Conspicuous labeling of all synthetic records and simulated actions to ensure no test data is ever mistaken for live institutional records.
4. **Correction of Documentation Drift:** Resolution of historical documentation anomalies (specifically, correcting a legacy reference to "Alex Rivera" in `docs/BRIGHTSPACE_API_COVERAGE.md`).

---

## 2. Persona & Institutional Identity Audit

### 2.1 Approved Student Persona: Jordan Patel

The sole approved student profile across both native applications is **Jordan Patel**:

| Attribute | iOS Specification (`InstitutionConfig.swift`) | Android Specification (`InstitutionConfig.kt`) | Consistency Status |
| :--- | :--- | :--- | :---: |
| **Full Name** | Jordan Patel | Jordan Patel | **Identical** |
| **Student ID (700#)** | `700654321` | `700654321` | **Identical** |
| **Institutional Email** | `jordan.patel@ucmo.edu` | `jordan.patel@ucmo.edu` | **Identical** |
| **Academic Standing** | Junior / Senior Standing | Senior | **Compatible** |
| **Degree Program** | B.S. Computer Science & Data Science | B.S. Computer Science | **Compatible** |
| **Institution** | University of Central Missouri (UCM) | University of Central Missouri (UCM) | **Identical** |
| **Tenant Identifier** | `ucm` | `UCM` / `ucm` | **Identical** |

### 2.2 Clarification of "Alex Rivera" Role

* **Audit Finding:** A legacy note in `docs/BRIGHTSPACE_API_COVERAGE.md` (Domain 1: User Profile) historically listed `"Alex Rivera"` as the demo persona.
* **Actual Source Code Role:** In both native codebases, **Alex Rivera** (`ppl-cs4300-3`, `arivera.demo@ucmo.edu`) is a synthetic peer student and group partner in `CS 4300 Database Theory & Systems` (Group 2: "Query Optimizers", alongside Jordan Patel and Rohan Mehta).
* **Correction Applied:** `docs/BRIGHTSPACE_API_COVERAGE.md` Section 1 has been updated to correctly designate **Jordan Patel** as the authenticated student persona, while Alex Rivera retains their approved role as a peer classmate in collaborative fixtures.

---

## 3. Academic Terms & Course Catalog Consistency

Niku provisions a realistic four-course active semester plus a two-course archived semester to demonstrate historical term navigation.

### 3.1 Term Definitions

* **Active Term:** `Fall 2026` (`term-fall-2026`) — Active semester for daily workflow.
* **Archived Term:** `Spring 2026` (`term-spring-2026`) — Concluded semester for historical transcript, grade, and course review.

### 3.2 Course Catalog Alignment Matrix

| Course Code | Title | Instructor | Credits | Overall Grade | Status | Class Stats Allowed? |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| **CS 4120** | Advanced Mobile Application Development | Prof. David Vance | 3 | **94.2% (A)** | Active | **Yes** (Mean: 86.4%, Median: 88.0%) |
| **CS 4300** | Database Theory & Systems | Prof. Marcus Robinson | 3 | **89.5% (B+)** | Active | **Yes** (Mean: 81.2%, Median: 83.5%) |
| **MATH 3010** | Applied Linear Algebra | Prof. Elena Rostova | 4 | **91.8% (A-)** | Active | **No** (Instructor restricted / locked) |
| **ENGL 2100** | Technical Writing in Computing | Prof. Rachel Sterling | 3 | **96.0% (A)** | Active | **Yes** (Mean: 92.1%, Median: 93.0%) |
| **CS 3500** | Software Engineering (Archived) | Prof. Sarah Jenkins | 3 | **95.0% (A)** | Concluded | **Yes** (Historical archived stats) |
| **MATH 2410** | Discrete Structures (Archived) | Prof. Michael Chang | 3 | **88.0% (B+)** | Concluded | **No** (Historical restricted) |

---

## 4. Academic Activities, Quizzes & Proctoring Constraints

All 28 academic activities across both platforms share identical UUIDs, point values, submission types, and proctoring constraints.

### 4.1 Assessment & Proctoring Governance

1. **LockDown Browser Guard:**
   * **Target:** `MATH 3010 Midterm Exam 2` (`act-math3010-midterm2`).
   * **Rule:** Configured with `requiresLockDownBrowser = true`.
   * **Behavior:** Both iOS and Android render an explicit proctoring advisory card informing the student that Respondus LockDown Browser is required on an institutional lab machine or managed device. Interactive taking and Telegram-style dock minimization are strictly inhibited.
2. **Interactive Web Fallback:**
   * **Target:** `CS 4300 Quiz 3: Normalization & Indexing` (`act-cs4300-quiz3`).
   * **Rule:** Configured with `hasActiveQuizOrForm = true`.
   * **Behavior:** Renders an authenticated in-app web viewer fallback. Both platforms enforce a confirmation prompt before closing to prevent accidental loss of unsubmitted answers.

---

## 5. Visual Demo Indicators & Disclaimers

To satisfy institutional demonstration requirements, every surface displaying synthetic data or handling simulated actions includes clear indicators:

1. **Global Chrome:**
   * The Home tab header displays a prominent `Demo / Sample Data` badge adjacent to the university selector (`UCM`).
   * The Settings view displays a dedicated status card: *Demo Mode — Official Brightspace API Authorization Pending*.
2. **Simulated Assignment Submissions:**
   * Action buttons read `Submit (Simulated Demo)` (iOS) and `Submit (Demo)` (Android).
   * File pickers provide bundled synthetic deliverables (`Sample Deliverable File`).
   * Submission confirmations display a local timestamp with a clear note: *Simulated submission recorded locally for demonstration purposes*.
3. **Simulated Discussion Forum Posts:**
   * Action buttons read `Post (Demo)` (iOS) and `Post Reply (Demo)` (Android).
   * User posts render immediate optimistic feedback with Jordan Patel as author.
4. **Course Content:**
   * A persistent banner explains: *Saved locally — syncs to Brightspace when institutional authorization is approved*.

---

## 6. Audit Sign-Off

The synthetic datasets on branch `phase-3-demo-readiness` are confirmed to be:
* 100% internally consistent across iOS and Android.
* Free from any real student PII or confidential institutional data.
* Structured strictly according to D2L Brightspace Valence data contracts.
