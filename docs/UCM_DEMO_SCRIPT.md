# Niku — UCM Administration Executive Demonstration Script
## 5-to-7 Minute Executive Walkthrough & Presentation Guide

**Target Audience:** University of Central Missouri (UCM) Academic Technology, IT Administration & Registrar Leadership  
**Presenter:** Project Lead / Engineering Presenter  
**Demo Persona:** Jordan Patel (Senior, B.S. Computer Science & Mathematics; demo ID: `demo-jordan-patel` / `UCM-DEMO-4092`)  
**Configuration:** Offline Demo Mode (`InstitutionConfig.ucmDefault` / `InstitutionConfig.UCM`)  
**Duration:** 6 minutes 30 seconds (allocated 5–7 minutes)  

---

## Pre-Demonstration Setup Checklist

- [ ] Device display scaled and mirrored to presentation screen (or run via official emulator script `./scripts/android-preview-emulator.sh`).
- [ ] Fresh app launch completed (ensures calendar defaults to Today and Updates defaults to Unread).
- [ ] Visual sanity check: `UCM` and `Demo / Sample Data` chip visible in header.
- [ ] Supporting verified screenshots available in `docs/screenshots/` as visual reference.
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

* **Visual Action:** Hold device showing the **Home** tab (`docs/screenshots/ucm_demo_home.png`). Point out the header:
  * University identifier: **`UCM`**
  * Synthetic data indicator: **`Demo / Sample Data`** badge.
  * Student personalized greeting: **`Good evening, Jordan`**.

---

### [0:45 – 1:30] Home Tab: Today-First Academic Hygiene

> **Presenter Speaking:**  
> "When a student opens Niku, they are never greeted by an empty loading spinner or a confusing wall of unorganized links. Niku prioritizes today's immediate priorities.
> 
> At the top, our **Today Summary** provides four high-impact metric cards: Overdue Tasks (2), Due Today (2), Completed Today (0), and Remaining Classes. Tapping any card routes directly to the relevant view.
> 
> Below that, **Upcoming Deadlines** presents a prioritized list of academic milestones across all courses: Vector Spaces Quick Check in Linear Algebra, Compose Navigation Lab in Mobile App Dev, and Relational Algebra Quiz 3 in Database Systems. Notice that each row highlights the course accent color, due time, and assignment type, while keeping the row clean and readable.
> 
> Furthermore, Niku respects temporal context: once all classes for the day have concluded, the remaining classes section automatically hides, keeping the screen focused on evening study."

* **Visual Action:**
  1. Scroll through the Home screen.
  2. Tap on the **Due Today** stat card to show instant deep-linking into the Planner.
  3. Return to Home via bottom bar.

---

### [1:30 – 2:30] Course Navigation, Modular Content & Sync Transparency

> **Presenter Speaking:**  
> "Let’s switch to the **Courses** tab (`docs/screenshots/ucm_demo_courses.png`). Students can filter between the active semester—Fall 2026—and historical archived terms like Spring 2026.
> 
> Opening **CS 4120: Mobile Application Development** (`docs/screenshots/ucm_demo_course_detail.png`), taught by Dr. Elena Vance, you’ll notice a single, horizontal category bar: Overview, Content, Activities, Grades, and More. No nested tab bars or duplicate menus.
> 
> Under **Content**, Niku provides a hierarchical browser: Modules, Submodules, down to individual topic files. When we tap into Module 9: Navigation, State & Local Persistence, we see lecture slides and reading specs.
> 
> Notice the banner at the top of the content view: *'Saved locally — syncs to Brightspace when authorized'*. Students can check off completed topics offline, and Niku maintains the completion state locally until institutional sync is connected."

* **Visual Action:**
  1. Switch to **Courses** tab.
  2. Toggle term switcher from **Fall 2026** to **Spring 2026 (Archived)**, then back to **Fall 2026**.
  3. Tap **CS 4120**. Point out the clean Apple/Android single category bar.
  4. Tap **Content**; drill down into **Module 9** -> **Submodule 9.1 Lecture Slides & Code Notes**.
  5. Check a topic checkbox; point out the local-sync transparency banner.

---

### [2:30 – 3:30] Assignments, Simulated Submission & Nested Discussions

> **Presenter Speaking:**  
> "Now let's examine academic workflows: assignments and discussions.
> 
> Under **Activities**, we filter by Assignments and open the **Compose Navigation Lab**, due tonight at 11:59 PM. The student can review instructions, 50 points possible, and the attached rubric covering 5-tab NavigationBar implementation and accessibility.
> 
> If Jordan begins typing draft notes or selects a deliverable file, Niku’s background persistence coordinator safely debounces and saves the draft immediately to local disk. When we tap **Submit**, notice that the button is clearly labeled **'Submit (Simulated Demo)'** on iOS and **'Submit (Demo)'** on Android. Niku confirms the submission locally with a timestamp, demonstrating our submission flow without transmitting any unverified files.
> 
> Next, opening the **Class Discussion Forum** for CS 4120, Niku renders the thread with prompt and peer replies from Dr. Vance and classmate Noah Alvarez. Even with deeply nested reply chains, Niku enforces an algorithmically capped depth of 3 to preserve readability on mobile screens. Draft replies persist safely across tab switching and app restarts."

* **Visual Action:**
  1. In CS 4120, tap **Activities** -> select **Assignments** filter.
  2. Open **Compose Navigation Lab**.
  3. Type sample text in the submission draft field.
  4. Tap **Sample Deliverable File (Demo Picker)** to show bundled demo file attachment (`CS4120_ComposeNavLab_Patel.zip`).
  5. Tap **Submit (Demo)** -> point out the local confirmation timestamp.
  6. Back out, open **Course Discussions** -> select **Offline-First Architecture Discussion**.
  7. Show nested indentation and tap reply to show draft persistence.

---

### [3:30 – 4:15] Grades & Academic Integrity Governance

> **Presenter Speaking:**  
> "Academic transparency and integrity are central to Niku’s design, especially regarding student grades and examinations.
> 
> In **CS 4120 -> Grades**, Niku presents an organized four-part gradebook: Overall Grade (`94.2% A`), Gradable Activities, Class Statistics (Mean: 86.5%, Median: 88.0%), and an expandable Analysis breakdown. Where permitted by the instructor, students can view class distributions.
> 
> However, let's look at **MATH 3010: Linear Algebra**, taught by Dr. Mei Chen, where Jordan holds an `88.4% B+`. In this course, the instructor has disabled class statistics in Brightspace. Notice how Niku handles this: instead of guessing or fabricating fake data, Niku displays an explicit locked indicator explaining that class statistics are restricted by the instructor.
> 
> Furthermore, for high-stakes exams—such as **MATH 3010 Midterm Exam 2 — Eigenvalues**—Niku identifies the `requiresLockDownBrowser` flag, immediately blocks mobile taking, and displays an academic integrity notice directing the student to an authorized university testing lab workstation in W.C. Morris 214."

* **Visual Action:**
  1. Open **CS 4120 -> Grades**; show published score (94.2% A) and permitted class stats (Mean: 86.5%).
  2. Back out, open **MATH 3010 -> Grades**; highlight the locked Class Statistics notice.
  3. Navigate to **MATH 3010 Activities** -> tap **Midterm Exam 2 — Eigenvalues**; highlight the Respondus LockDown Browser integrity lockout card.

---

### [4:15 – 5:00] Planner, Calendar & Telegram-Style Minimized Dock

> **Presenter Speaking:**  
> "Turning to the **Planner** tab (`docs/screenshots/ucm_demo_planner_todo.png`), students get an integrated view of their commitments.
> 
> The **To-Do** section groups items by due date or course. Crucially, Niku maintains a strict separation between official Brightspace submission status and personal student completion checkboxes: checking off a task for personal study planning never falsely marks an assignment as submitted in Brightspace.
> 
> Switching to **Calendar** (`docs/screenshots/ucm_demo_planner_calendar.png`), students can navigate weeks with precomputed deadline count badges. Tapping today or tomorrow displays scheduled academic tasks and external events.
> 
> Now, let’s demonstrate one of Niku’s mobile workflows: the **Telegram-style Minimized Viewer Dock**. If a student opens a lecture PDF or video walkthrough while studying, they don't have to close it to check a deadline. They simply tap minimize. The document collapses into a compact floating dock parked above the bottom navigation bar. Jordan can continue navigating Home, Planner, or Settings while their reading position remains saved in the background."

* **Visual Action:**
  1. Switch to **Planner** tab. Show **To-Do** grouping toggle.
  2. Switch to **Calendar**; swipe across weeks. Tap selected day (Nov 22).
  3. Open a course lecture PDF from Content; show reader.
  4. Tap the **Minimize** icon. Point out the floating **Minimized Viewer Bar** docked above the bottom bar.
  5. Navigate across Home and Settings while the dock persists.
  6. Tap the dock to restore the PDF at the exact same page.

---

### [5:00 – 5:45] Updates, Reminders & Personalization

> **Presenter Speaking:**  
> "The fourth tab is **Updates** (`docs/screenshots/ucm_demo_updates.png`). On every fresh launch, Updates opens to **Unread (8)**, filtering out already-seen announcements.
> 
> When instructors post multiple updates to the same course module, Niku bundles them into grouped cards—such as the two updates for Week 9 Slides in CS 4120—to prevent feed fatigue. Expanding a group lets the student inspect items without prematurely clearing their unread status; tapping an item navigates directly to that resource.
> 
> In **Reminders**, Niku introduces an intelligent notification scheduler: reminders are preset to 8:00 AM, automatically suppress during quiet hours (10:00 PM to 7:00 AM), and will never schedule after an assignment's deadline has already passed.
> 
> Finally, in **Settings** (`docs/screenshots/ucm_demo_settings.png`), students can personalize their academic environment: switching between System, Light, and Dark modes, customizing course accent colors, and managing local storage. Tapping **Clear Cache** purges cached PDF pages and media back to zero bytes without touching user drafts, checkmarks, or preferences."

* **Visual Action:**
  1. Switch to **Updates** tab. Demonstrate the Unread filter and grouped update card.
  2. Open **Reminder Preview** to highlight 8:00 AM and Quiet Hours rules.
  3. Switch to **Settings** tab.
  4. Toggle Dark Mode -> Light Mode -> System.
  5. Open **Course Colors & Favorites**; adjust a course accent color and show immediate propagation.
  6. Scroll to Storage, tap **Clear Cache**; point out size resetting to 0 B.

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
