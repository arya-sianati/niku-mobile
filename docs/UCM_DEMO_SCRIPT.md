# Niku — UCM Administration Executive Demonstration Script
## 5-to-7 Minute Executive Walkthrough & Presentation Guide

**Target Audience:** University of Central Missouri (UCM) Academic Technology, IT Administration & Registrar Leadership  
**Presenter:** Project Lead / Engineering Presenter  
**Baseline:** `main` @ `ec5b5ae` (`v0.1.0-demo`, PRs #1–#5 merged)  
**Demo Persona:** Jordan Patel (Senior, B.S. Computer Science & Mathematics; demo ID: `demo-jordan-patel` / `UCM-DEMO-4092`)  
**Configuration:** Offline Demo Mode (`InstitutionConfig.ucmDefault` / `InstitutionConfig.UCM`)  
**Duration:** 6 minutes 30 seconds (allocated 5–7 minutes)  

---

## Pre-Demonstration Setup Checklist

- [ ] Device display scaled and mirrored to presentation screen (or run via official emulator script `./scripts/android-preview-emulator.sh`, or iOS loopback preview `./scripts/ios-preview.sh --open`).
- [ ] Fresh app launch completed (ensures calendar defaults to Today and Updates defaults to Unread).
- [ ] Visual sanity check: **`Demo / Sample Data`** badge visible in the Home hero card (`UCM` institution metadata visible in Settings -> Brightspace Connection).
- [ ] Supporting verified screenshots available in `docs/screenshots/` (including PR #5 physical device & emulator captures) as visual reference.
- [ ] Device set to standard brightness with Do Not Disturb enabled.

---

## Demonstration Script & Cue Timeline

### [0:00 – 0:45] Introduction & Executive Overview

> **Presenter Speaking:**  
> "Good morning, everyone. Thank you for taking the time to meet with us. Today, we are excited to introduce **Niku**, a student-built native mobile companion designed specifically for university students. 
> 
> Currently, students navigating campus life often struggle with complex, web-wrapped portals that suffer from high latency, spotty campus Wi-Fi, and fragmented navigation across disparate course tools. Niku was built from the ground up as a 100% native application for both iOS (SwiftUI) and Android (Jetpack Compose) to solve these exact problems.
> 
> Before we begin our walkthrough, I want to emphasize our core security boundary: what you are seeing today is running entirely in a self-contained **Demo Mode** with synthetic sample data for a fictional UCM student, Jordan Patel. There are zero live connections to UCM’s production systems today. Our goal is to demonstrate our completed user experience and show why we are seeking your partnership to enable a secure, read-mostly D2L Brightspace integration."

* **Visual Action:** Hold device showing the **Home** tab (`docs/screenshots/physical_iphone_home.png`, `docs/screenshots/physical_device_home.png`, or `docs/screenshots/home_top_light.png`). Point out:
  * Large collapsible **Home** navigation header (iOS) / bold **Home** heading (Android).
  * Synthetic data indicator: **`Demo / Sample Data`** badge (`DemoModePill` / `DemoBadgeChip`).
  * Student personalized greeting: **`Good morning/afternoon/evening, Jordan`**.

---

### [0:45 – 1:30] Home Tab: Today-First Academic Hygiene

> **Presenter Speaking:**  
> "When a student opens Niku, they are never greeted by an empty loading spinner or a confusing wall of unorganized links. Niku prioritizes today's immediate priorities without distracting timetables or cluttered update streams.
> 
> At the top, our **Today Summary** provides three clean metric cards: **Overdue**, **Due Today**, and **Completed Today**. Tapping any card routes directly into the Planner To-Do view.
> 
> Below that, **Upcoming Deadlines** presents a prioritized, overdue-first list of up to five academic milestones across all courses—such as *Vector Spaces Quick Check* in Linear Algebra, *Audience Analysis Reflection* in Technical Communication, *Compose Navigation Lab* in Mobile App Dev, and *Relational Algebra Quiz 3* in Database Systems (or *Peer Review: API Migration Proposal*, *Worksheet 6*, and *Mobile Navigation & Persistence Prototype* on iOS). Notice that each row highlights the course accent color, due time, and activity badge while keeping rows uncluttered without checklist circles."

* **Visual Action:**
  1. Scroll through the Home screen (`docs/screenshots/home_scrolled.png` / `docs/screenshots/home_scrolled_light.png`), pointing out the iOS collapsing navigation title or Android scrolling header.
  2. Tap on the **Due Today** metric card to show instant deep-linking into the Planner To-Do tab.
  3. Return to Home via the bottom bar.

---

### [1:30 – 2:30] Course Navigation, Modular Content & Sync Transparency

> **Presenter Speaking:**  
> "Let’s switch to the **Courses** tab (`docs/screenshots/ucm_demo_courses.png`). Students can open the top-right options menu to switch between the active semester—Fall 2026—and historical archived terms like Spring 2026.
> 
> Opening **CS 4120: Mobile Application Development** (`docs/screenshots/ucm_demo_course_detail.png`), taught by Dr. Elena Vance, you’ll notice a single, horizontal category bar: Overview, Content, Activities, Grades, and More. No nested tab bars or duplicate menus.
> 
> Under **Content**, Niku provides a hierarchical browser: Modules, Submodules, down to individual topic files. When we tap into Module 9: Navigation, State & Local Persistence (or Week 8 on iOS), we see lecture slides and reading specs.
> 
> Notice the local-sync transparency message (*'Saved locally — syncs to Brightspace when authorized'* / *'Saved locally — syncs with Brightspace when authorized.'*). Students can check off completed topics offline, and Niku maintains the completion state locally until institutional sync is connected."

* **Visual Action:**
  1. Switch to **Courses** tab.
  2. Open the top-right 3-dot term menu, switch from **Fall 2026** to **Spring 2026**, then back to **Fall 2026**.
  3. Tap **CS 4120**. Point out the clean single category bar and compact toolbar header.
  4. Tap **Content**; drill down into **Module 9** -> **Submodule 9.1 Lecture Slides & Code Notes** (or iOS **Week 8**).
  5. Check a topic checkbox; point out the local-sync transparency notice.

---

### [2:30 – 3:30] Assignments, Simulated Submission & Nested Discussions

> **Presenter Speaking:**  
> "Now let's examine academic workflows: assignments and discussions.
> 
> Under **Activities**, tapping the top-right 3-dot course options menu opens **Filter Activities** with seven clean filters—keeping the activity list itself free of extra filter bars (`docs/screenshots/course_activities_menu_open.png`). Filtering by **Assignments** and opening **Compose Navigation Lab** (or **Mobile Navigation & Persistence Prototype** on iOS), the student can review instructions, point values, and the attached rubric.
> 
> If Jordan begins typing draft notes or attaches deliverables via the system file picker, Photos, Camera (or Android's sample deliverable chips), Niku safely saves the draft locally. When we tap submit—clearly labeled **'Submit (Demo)'** on Android and **'Submit Assignment'** with a local demo confirmation on iOS—Niku confirms the submission locally with a timestamp without transmitting any unverified files.
> 
> Next, opening **Course Discussions** under **More -> Discussions** for CS 4120, Niku renders the **Offline-First Architecture & State Management** topic (must-post-first gated on Android) with threads and replies from Dr. Elena Vance and classmate Noah Alvarez. Even with deeply nested reply chains, Niku caps visual nesting depth at 3 to preserve readability on mobile screens, and draft replies persist safely across tab switching and app restarts."

* **Visual Action:**
  1. In CS 4120, tap **Activities** -> tap top-right **3-dot menu** -> select **Assignments** (`docs/screenshots/course_activities_filtered_assignments.png`).
  2. Open **Compose Navigation Lab** (Android) / **Mobile Navigation & Persistence Prototype** (iOS).
  3. Type sample text in the submission comment/draft field and tap **Save Draft**.
  4. Stage a sample deliverable chip (Android, e.g., `CS4120_ComposeNavLab_Patel.zip`) or pick a file via **Browse Files**.
  5. Tap **Submit (Demo)** / **Submit Assignment** -> confirm in the dialog and point out the local confirmation.
  6. Back out, open **More -> Discussions** -> select **Offline-First Architecture & State Management** (or CS 4120 discussion thread).
  7. Show nested indentation and tap reply to demonstrate debounced draft persistence.

---

### [3:30 – 4:15] Grades & Academic Integrity Governance

> **Presenter Speaking:**  
> "Academic transparency and integrity are central to Niku’s design, especially regarding student grades and examinations.
> 
> In **CS 4120 -> Grades**, Niku presents an organized four-part gradebook: Overall Grade (`94.2% A`), Gradable Activities, Class Statistics (where permitted by the instructor), and an expandable Analysis breakdown.
> 
> However, let's look at **MATH 3010: Linear Algebra**, taught by Dr. Mei Chen, where Jordan holds an `88.4% B+`. In this course, the instructor has disabled class statistics in Brightspace. Notice how Niku handles this: instead of guessing or fabricating fake data, Niku displays an explicit locked indicator explaining that class statistics are restricted by the instructor.
> 
> Furthermore, for high-stakes exams—such as **MATH 3010 Midterm Exam 2**—Niku identifies the `requiresLockDownBrowser` flag, immediately blocks mobile taking, and displays an academic integrity notice directing the student to an authorized testing lab workstation or desktop."

* **Visual Action:**
  1. Open **CS 4120 -> Grades**; show published score (`94.2% A`) and permitted class stats.
  2. Back out, open **MATH 3010 -> Grades**; highlight the locked Class Statistics notice and collapsed-by-default Analysis section.
  3. Navigate to **MATH 3010 Activities** -> tap **Midterm Exam 2** (`Midterm Exam 2 — Eigenvalues` / `Midterm Exam 2: Vector Spaces & Eigenvalues`); highlight the Respondus LockDown Browser integrity lockout card.

---

### [4:15 – 5:00] Planner, Calendar & Telegram-Style Minimized Dock

> **Presenter Speaking:**  
> "Turning to the **Planner** tab (`docs/screenshots/planner_todo.png`, `docs/screenshots/iphone_planner_todo_dark.png`), students get an integrated view of their commitments.
> 
> The **To-Do** section groups items by due date or course via the top-right 3-dot options menu. Crucially, Niku keeps rows uncluttered without list check circles and maintains a strict separation between official Brightspace submission status and personal student checklist state managed inside Task Detail: marking a task done for personal study planning never falsely marks an assignment as submitted in Brightspace.
> 
> Switching to **Calendar** (`docs/screenshots/planner_calendar.png`, `docs/screenshots/iphone_planner_calendar_dark.png`), students can swipe across weeks with deadline dot indicators and inspect two collapsible agenda sections: **Academic Tasks** and **External Events** (combining campus events and personal tasks, collapsed by default).
> 
> Now, let’s demonstrate one of Niku’s core mobile workflows: the **Telegram-style Minimized Viewer Dock**. If a student opens a lecture PDF or video walkthrough while studying, they don't have to close it to check a deadline. They simply tap minimize. The document collapses into a compact floating dock parked above the bottom navigation bar. Jordan can continue navigating Home, Planner, or Settings while their reading position remains saved in the background."

* **Visual Action:**
  1. Switch to **Planner** tab. Open the 3-dot options menu to show **Group by Date** / **Group by Course**, **Show Completed**, and **Add Personal Task**.
  2. Switch to **Calendar**; swipe across weeks. Tap **Today** and expand/collapse **Academic Tasks** and **External Events**.
  3. Open a course lecture PDF from Content; show continuous vertical scrolling.
  4. Tap **Minimize**. Point out the floating **Minimized Viewer Bar** docked above the bottom bar.
  5. Navigate across Home and Settings while the dock persists.
  6. Tap the dock to restore the PDF at the exact same page.

---

### [5:00 – 5:45] Updates, Reminders & Personalization

> **Presenter Speaking:**  
> "The fourth tab is **Updates** (`docs/screenshots/updates_unread.png`, `docs/screenshots/iphone_updates_unread_dark.png`). On every fresh launch, Updates opens to **Unread**, filtering out already-seen items (`Unread (8)` on Android / 6 unread items on iOS).
> 
> When instructors post multiple updates to the same course item, Niku bundles them into grouped cards—such as the two updates for Week 9 / Lecture 9 Slides in CS 4120—to prevent feed fatigue. Expanding a group lets the student inspect items without prematurely clearing their unread status; tapping an item or group navigates directly to that resource and updates the unread badge.
> 
> Finally, in **Settings** (`docs/screenshots/ucm_demo_settings.png`), students can inspect the **Reminder Scheduler Preview**—which presets reminders to 8:00 AM, automatically avoids quiet hours (10:00 PM to 7:00 AM), and never schedules after an assignment's deadline—and personalize their experience: switching between System, Light, and Dark modes, customizing course accent colors, and clearing local media cache back to zero bytes without touching user drafts, checkmarks, or preferences."

* **Visual Action:**
  1. Switch to **Updates** tab. Demonstrate the **Unread** launch default, grouped update card expansion, and switching to **All** (`docs/screenshots/updates_all.png` / `docs/screenshots/iphone_updates_all_dark.png`).
  2. Switch to **Settings** tab (`docs/screenshots/ucm_demo_settings.png`).
  3. Open **Reminder Scheduler Preview** (iOS) / **Preview Reminder Schedule** (Android) to highlight 8:00 AM and Quiet Hours rules and trigger a local demo preview.
  4. Toggle Dark Mode -> Light Mode -> System.
  5. Open **Course Appearance**; adjust a course accent color and show immediate propagation.
  6. Scroll to Downloads & Cache, tap **Clear Cache**; point out size resetting to zero.

---

### [5:45 – 6:30] Authorization Ask & Collaborative Roadmap

> **Presenter Speaking:**  
> "To summarize what you have seen today:
> 
> 1. **100% Native Architecture:** Independent Swift and Kotlin codebases with zero web wrappers.
> 2. **Client-Only Privacy Model:** In our proposed live integration, network communication will flow directly from the student's mobile device to UCM's Brightspace endpoints. There are no middleman servers, no cloud relays, no advertising SDKs, and zero telemetry tracking.
> 3. **Least-Privilege Security:** We are proposing strictly student-scoped, read-mostly D2L OAuth 2.0 permissions. We do not seek administrative, faculty, or grade-altering access.
> 4. **Respect for Institutional Policy:** We strictly enforce instructor statistics restrictions, honor proctoring lockouts, and never scrape or bypass Brightspace controls.
> 
> Our formal **Institutional Authorization Package** has been prepared and is ready for your review. We are respectfully requesting:
> * Review of our proposed OAuth 2.0 client application registration.
> * Provisioning of a test sandbox course shell or non-production staging environment.
> * A collaborative pilot review with UCM IT and academic technology leadership.
> 
> Thank you for your leadership and support of student innovation. We would be thrilled to answer any questions you have."

* **Visual Action:** Place device on table with app running cleanly. Open the floor to UCM administrator questions.

---

## Administrator Q&A Quick Reference Card

| Likely Administrator Question | Recommended Technical Response |
| :--- | :--- |
| **"Where is student data stored or routed?"** | "In our current demo, all records remain local synthetic fixtures. In the proposed live architecture, network communication will flow over TLS 1.3 directly between the student's device and UCM Brightspace servers. Niku uses NO intermediary proxy servers, NO cloud databases, and NO third-party telemetry." |
| **"How are authentication tokens protected?"** | "In the proposed live integration, OAuth tokens will be stored in hardware-backed secure storage: Apple Keychain Services on iOS (with `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) and Android Keystore AES-256 via EncryptedSharedPreferences on Android. No tokens are generated in the current offline demo." |
| **"Can students use Niku to bypass exams or quizzes?"** | "No. Exams requiring Respondus LockDown Browser (such as MATH 3010 Midterm Exam 2) are blocked with a clear warning directing the student to an authorized desktop or lab. Regular web quizzes run in a protected web viewer that adheres to Brightspace session boundaries." |
| **"What happens if a student loses cell service?"** | "Niku is offline-first. Students can read previously cached lecture slides, review their planner, and prepare assignment drafts offline. In the proposed live integration, drafts and checkmarks will sync via our Stale-While-Revalidate (SWR) protocol upon reconnection." |
| **"What if UCM revokes the app's authorization?"** | "Because Niku proposes using standard OAuth 2.0 refresh tokens, UCM administrators can instantly revoke the application's client credentials at any time in Brightspace Admin Tools, immediately severing all app access." |
