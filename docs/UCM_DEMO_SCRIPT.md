# Niku — UCM Administration Executive Demonstration Script
## 5-to-7 Minute Executive Walkthrough & Presentation Guide

**Target Audience:** University of Central Missouri (UCM) Academic Technology, IT Administration & Registrar Leadership  
**Presenter:** Project Lead / Engineering Presenter  
**Demo Persona:** Jordan Patel (`700654321`, Senior, B.S. Computer Science & Data Science)  
**Configuration:** Offline Demo Mode (`InstitutionConfig.ucmDefault` / `InstitutionConfig.UCM`)  
**Duration:** 6 minutes 30 seconds (allocated 5–7 minutes)  

---

## Pre-Demonstration Setup Checklist

- [ ] Device display scaled and mirrored to presentation screen (or run on official emulator).
- [ ] Fresh app launch completed (ensures calendar is on Today and Updates is on Unread).
- [ ] Visual sanity check: `UCM` and `Demo / Sample Data` badge visible in header.
- [ ] Device set to standard brightness with Do Not Disturb enabled.

---

## Demonstration Script & Cue Timeline

### [0:00 – 0:45] Introduction & Executive Overview

> **Presenter Speaking:**  
> "Good morning, everyone. Thank you for taking the time to meet with us. Today, we are excited to introduce **Niku**, a student-built native mobile companion designed specifically for university students. 
> 
> Currently, students navigating campus life often struggle with complex, web-wrapped portals that suffer from high latency, spotty campus Wi-Fi, and cluttered navigation. Niku was built from the ground up as a 100% native application for both iOS and Android to solve these exact problems.
> 
> Before we begin our walkthrough, I want to emphasize our core security boundary: what you are seeing today is running entirely in a self-contained **Demo Mode** with synthetic sample data for a fictional UCM student, Jordan Patel. There are zero live connections to UCM’s production systems today. Our goal is to demonstrate our completed user experience and show why we are seeking your official partnership to enable a secure, read-mostly D2L Brightspace integration."

* **Visual Action:** Hold device showing the **Home** tab. Point out the header:
  * University identifier: **`UCM`**
  * Synthetic data indicator: **`Demo / Sample Data`** badge.

---

### [0:45 – 1:30] Home Tab: Today-First Academic Hygiene

> **Presenter Speaking:**  
> "When a student opens Niku, they are never greeted by an empty loading spinner or a confusing wall of unorganized links. Niku prioritizes today's immediate priorities.
> 
> At the top, our **Today Summary** provides four high-impact metric cards: Overdue Tasks, Tasks Due Today, Remaining Classes, and Completed Items. Tapping any card routes directly to the relevant view.
> 
> Below that, **Upcoming Deadlines** presents a clean, prioritized list of the next five academic milestones across all courses. Notice that each row highlights the course accent color, due time, and assignment type, while keeping the row uncluttered.
> 
> Furthermore, Niku respects temporal context: once all classes for the day have finished, the remaining classes section automatically hides, keeping the screen focused on evening study."

* **Visual Action:**
  1. Scroll through the Home screen.
  2. Tap on the **Due Today** stat card to show instant deep-linking into the Planner.
  3. Return to Home via bottom bar.

---

### [1:30 – 2:30] Course Navigation, Modular Content & Sync Transparency

> **Presenter Speaking:**  
> "Let’s switch to the **Courses** tab. Students can instantly filter between the active semester—Fall 2026—and historical archived terms like Spring 2026.
> 
> Opening **CS 4120: Advanced Mobile Application Development**, you’ll notice a single, horizontal category bar: Overview, Content, Activities, Grades, and More. No nested tab bars or duplicate menus.
> 
> Under **Content**, Niku provides a lightning-fast hierarchical browser: Modules, Submodules, down to individual topic files. When we tap into 'Module 4: Background Concurrency', we see the lecture slides and reading specs.
> 
> Notice the banner at the top of the content view: *'Saved locally — syncs to Brightspace when authorized'*. Students can check off completed topics offline, and Niku maintains the completion state locally until institutional sync is connected."

* **Visual Action:**
  1. Switch to **Courses** tab.
  2. Toggle term switcher from **Fall 2026** to **Spring 2026 (Archived)**, then back to **Fall 2026**.
  3. Tap **CS 4120**. Point out the clean Apple-inspired single category bar.
  4. Tap **Content**; drill down into **Module 4** -> **Submodule: Concurrency**.
  5. Check a topic checkbox; point out the local-sync transparency banner.

---

### [2:30 – 3:30] Assignments, Simulated Submission & Nested Discussions

> **Presenter Speaking:**  
> "Now let's examine academic workflows: assignments and discussions.
> 
> Under **Activities**, we filter by Assignments and open the **Lab 6: Concurrency Profiling** deliverable. The student can review instructions, due dates, point values, and the attached rubric. 
> 
> If Jordan begins typing draft notes or attaches a deliverable file, Niku’s background persistence coordinator safely debounces and saves the draft immediately to disk. When we tap **Submit**, notice that the button is clearly labeled **'Submit (Simulated Demo)'**. Niku confirms the submission locally with a timestamp, demonstrating our submission flow without ever transmitting unverified files.
> 
> Next, opening the **Class Discussion Forum**, Niku renders a full reply tree. Even with deeply nested reply chains, Niku enforces an algorithmically capped depth of 3 to preserve readability on mobile screens. Students can draft replies with instant optimistic feedback, and drafts persist safely even if the app is closed or switched."

* **Visual Action:**
  1. In CS 4120, tap **Activities** -> select **Assignments** filter.
  2. Open **Lab 6: Concurrency Profiling**.
  3. Type sample text in the submission draft field.
  4. Tap **Attach Sample File** (shows bundled demo file).
  5. Tap **Submit (Simulated Demo)** -> point out the local confirmation timestamp.
  6. Back out, open **Course Discussions** -> select an active thread.
  7. Show nested indentation and tap reply to show draft persistence.

---

### [3:30 – 4:15] Grades & Academic Integrity Governance

> **Presenter Speaking:**  
> "Academic transparency and integrity are central to Niku’s design, especially regarding student grades and examinations.
> 
> In **CS 4120 -> Grades**, Niku presents an organized four-part gradebook: Overall Grade, Gradable Activities, Class Statistics, and an expandable Analysis breakdown. Where permitted by the instructor, students can view the class mean and median.
> 
> However, let's look at **MATH 3010: Applied Linear Algebra**. In this course, the instructor has disabled class statistics in Brightspace. Notice how Niku handles this: instead of guessing or fabricating fake data, Niku displays an explicit locked indicator explaining that class statistics are restricted by the instructor.
> 
> Furthermore, for exams requiring proctoring—such as **MATH 3010 Midterm Exam 2**—Niku identifies the `requiresLockDownBrowser` flag, immediately blocks mobile taking, and displays an academic integrity notice directing the student to an authorized university testing lab workstation."

* **Visual Action:**
  1. Open **CS 4120 -> Grades**; show published score (94.2% A) and permitted class stats (Mean: 86.4%).
  2. Back out, open **MATH 3010 -> Grades**; highlight the locked Class Statistics notice.
  3. Navigate to **MATH 3010 Activities** -> tap **Midterm Exam 2**; highlight the Respondus LockDown Browser integrity lockout card.

---

### [4:15 – 5:00] Planner, Calendar & Telegram-Style Minimized Dock

> **Presenter Speaking:**  
> "Turning to the **Planner** tab, students get an integrated view of their commitments.
> 
> The **To-Do** section groups items by due date or course. Crucially, Niku maintains a strict separation between official Brightspace submission status and personal student completion checkboxes: checking off a task for study planning never falsely marks an assignment as submitted in Brightspace.
> 
> Switching to **Calendar**, students can swipe through weeks with zero lag. The calendar strip precomputes deadline counts for each day. Tapping Tomorrow displays scheduled classes and tasks due.
> 
> Now, let’s demonstrate one of Niku’s most powerful mobile innovations: the **Telegram-style Minimized Viewer Dock**. If a student opens a lecture PDF or video walkthrough while studying, they don't have to close it to check a deadline. They simply tap minimize. The document collapses into a sleek, floating dock parked above the bottom navigation bar. Jordan can continue navigating Home, Planner, or Settings while their reading position remains saved in the background."

* **Visual Action:**
  1. Switch to **Planner** tab. Show **To-Do** grouping toggle.
  2. Switch to **Calendar**; swipe across 2 weeks smoothly. Tap Tomorrow.
  3. Open a course lecture PDF from Content; show reader.
  4. Tap the **Minimize** icon. Point out the floating **Minimized Viewer Bar** docked above the bottom bar.
  5. Navigate across Home and Settings while the dock persists.
  6. Tap the dock to restore the PDF instantly at the exact same page.

---

### [5:00 – 5:45] Updates, Reminders & Personalization

> **Presenter Speaking:**  
> "The fourth tab is **Updates**. On every fresh launch, Updates intelligently opens to **Unread**, filtering out already-seen announcements.
> 
> When instructors post multiple updates to the same course module, Niku bundles them into grouped cards to prevent feed fatigue. Expanding a group lets the student inspect items without prematurely clearing their unread status; tapping an item navigates directly to that resource.
> 
> In **Reminders**, Niku introduces an intelligent notification scheduler: reminders are preset to 8:00 AM, automatically suppress during quiet hours (10:00 PM to 7:00 AM), and will never schedule after an assignment's deadline has already passed.
> 
> Finally, in **Settings**, students can personalize their academic environment: switching between System, Light, and Dark modes, customizing course accent colors, and managing local storage. Tapping **Clear Cache** instantly purges cached PDF pages and media back to zero bytes without ever touching user drafts, checkmarks, or preferences."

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
> 1. **100% Native Performance:** Zero web-view wrappers or cross-platform stutter.
> 2. **Complete Data Privacy:** Niku operates directly from device to institution. There are no intermediary proxy servers, no cloud relays, no advertising SDKs, and zero telemetry tracking.
> 3. **Least-Privilege Security:** We are requesting strictly student-scoped, read-mostly D2L OAuth 2.0 permissions. We do not seek administrative, faculty, or grade-altering access.
> 4. **Respect for Institutional Policy:** We strictly enforce instructor statistics restrictions, honor proctoring lockouts, and never scrape or bypass Brightspace controls.
> 
> Our formal **Institutional Authorization Package** has been prepared and submitted to your office. We are respectfully requesting:
> * Registration of a developer OAuth 2.0 client application for Niku.
> * Provisioning of a test sandbox course shell or non-production staging environment.
> * A collaborative pilot review with UCM IT and academic technology leadership.
> 
> Thank you for your leadership and support of student innovation. We would be thrilled to answer any questions you have."

* **Visual Action:** Place device on table with app running cleanly. Open the floor to UCM administrator questions.

---

## Administrator Q&A Quick Reference Card

| Likely Administrator Question | Recommended Technical Response |
| :--- | :--- |
| **"Where is student data stored or routed?"** | "Directly on the student's device. Niku has NO middleman servers, NO cloud databases, and NO third-party analytics. Data flows over TLS 1.3 directly between the device and `ucmo.brightspace.com`." |
| **"How are authentication tokens protected?"** | "Tokens are stored in hardware-backed secure storage: Apple Keychain Services on iOS (with device-only access flags) and Android Keystore AES-256 via EncryptedSharedPreferences on Android." |
| **"Can students use Niku to bypass exams or quizzes?"** | "No. Exams requiring Respondus LockDown Browser are blocked with a clear warning directing the student to an authorized desktop or lab. Regular web quizzes run in a protected web viewer that adheres to Brightspace session boundaries." |
| **"What happens if a student loses cell service?"** | "Niku is offline-first. Students can read previously cached lecture slides, review their planner, and prepare assignment drafts offline. Once reconnected, drafts and completed checkmarks sync smoothly via our SWR protocol." |
| **"What if UCM revokes the app's authorization?"** | "Because Niku uses standard OAuth 2.0 refresh tokens, UCM administrators can instantly revoke the application's client credentials at any time in Brightspace Admin Tools, immediately severing all app access." |
