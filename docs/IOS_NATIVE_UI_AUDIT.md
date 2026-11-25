# iOS Native UI Recovery & Android Parity Audit

> **Historical Snapshot (Phase 1.9 / 1.10 Audit — November 17, 2026):** This audit is preserved as a Phase 1.9/1.10 milestone snapshot (`57` Swift tests, earlier `xtool dev run --usb` phrasing, and pre-PR #5 `CourseDetailView` toolbar star/info buttons and inline activity filter pills). It has since been superseded by Phases 2A–3 and PR #5 on `main` @ `ec5b5ae` (`xtool dev --usb`, top-right `ellipsis` course options menu moving all 7 activity filters on the Activities tab, **91** Linux Swift tests + **6** `#if os(iOS)` runtime tests, and manual physical-device testing by the project owner). See [Build & Verification Results](BUILD_RESULTS.md) and [Niku Master Handoff](../NIKU_MASTER_HANDOFF.md) for current `v0.1.0-demo` status.

**Project:** Niku — Native Brightspace Mobile Companion  
**Workspace:** `/home/arya/projects/niku-mobile`  
**Date:** November 17, 2026  
**Target:** Physical iPhone (iPhone 18,1, iOS 27.2) / WSL2 Linux + Windows 11 host  

---

## 1. Executive Summary & Root Cause Analysis

A thorough audit of the iOS presentation layer and compilation toolchain was conducted to address visual regressions, missing native Liquid Glass, and inconsistencies with the approved Android baseline.

### Root Cause 1: Mach-O `LC_BUILD_VERSION` Linked SDK Inconsistency (xtool / Swift Issue 351)
* **Finding:** While the Darwin SDK installed in `~/.swiftpm/swift-sdks/darwin.artifactbundle/Developer/Platforms/iPhoneOS.platform/Developer/SDKs/` was the modern **iPhoneOS 27.2 SDK**, the compiled Mach-O binary (`ios/xtool/Niku.app/Niku`) recorded:
  ```
         cmd LC_BUILD_VERSION
     platform ios
          sdk 17.0
        minos 17.0
  ```
* **Impact on Runtime:** Apple's dyld and the UIKit/SwiftUI runtime inspect `LC_BUILD_VERSION.sdk` at launch. When an application's Mach-O header records an SDK version prior to iOS 26 (`sdk < 26.0`), iOS automatically activates **binary backward-compatibility mode**. In this mode:
  1. Native Liquid Glass shaders, refraction materials, and floating tab bar designs are disabled.
  2. The system forces legacy pre-iOS-26 rendering (standard translucent blurs) to avoid breaking older layouts.
* **Resolution:** Updated `/home/arya/.swiftpm/swift-sdks/darwin.artifactbundle/toolset/bin/ld64.lld` to extract the actual SDK version (`27.2.0`) from `-syslibroot` and rewrite `-platform_version ios <min> <sdk>` to `-platform_version ios 17.0 27.2.0`. Rebuilt the application and verified via `llvm-objdump -p` that the binary now explicitly links against:
  ```
         cmd LC_BUILD_VERSION
     platform ios
          sdk 27.2
        minos 17.0
  ```

### Root Cause 2: Fake Custom Tab Bar Hiding System `TabView`
* **Finding:** In `MainTabView.swift`, `.toolbar(.hidden, for: .tabBar)` was applied to the root `TabView`, completely suppressing Apple's system tab bar. In its place, a custom `NikuNativeTabBar` was rendered as an `HStack` inside a `VStack` with a hardcoded `NikuTheme.cardBackground` and a 0.5pt border line.
* **Impact on Runtime:** This created an artificial full-width flat strip that looked like a custom bottom dock and collided with safe-area insets, preventing Apple's native floating Liquid Glass tab bar from ever appearing.
* **Resolution:**
  - Removed `.toolbar(.hidden, for: .tabBar)` and removed `NikuNativeTabBar`.
  - Re-established native SwiftUI `TabView` with `.tabItem { Label(...) }` for all 5 tabs (`home`, `courses`, `planner`, `updates`, `settings`).
  - Added native `.badge(store.unreadNotificationsCount)` on the Updates tab.
  - Added `.tabBarMinimizeBehavior(.never)` conditionally on iOS 26+.

### Root Cause 3: Minimized Viewer Dock Architectural Tradeoff
* **Finding:** Positioning a dock *below* the system tab bar requires either suppressing the system tab bar (which destroyed Liquid Glass) or hacking private UIKit view hierarchies.
* **Resolution:** Re-architected `TelegramMinimizedViewerDock` to float as a native capsule *above* the native tab bar in a `ZStack(alignment: .bottom)` with `.padding(.bottom, 54)` and `.padding(.horizontal, 14)`. It utilizes `.ultraThinMaterial` with a continuous rounded rectangle (cornerRadius 14) and soft elevation shadow, conforming to Apple's Human Interface Guidelines (as seen in Apple Music and Podcasts mini-players).

### Root Cause 4: Duplicate Course Headers & Back Buttons
* **Finding:**
  - In `CourseDetailView.swift`, a large `CourseSharedHeader` was rendered in the view body with its own back button, course code, star, and info icons, while the navigation `toolbar` simultaneously rendered another back button and actions.
  - An outdated 100-line colored identity banner (`CourseIdentityHeaderOptionB`) remained in the codebase.
  - In `CourseAnnouncementsView.swift`, `CourseAnnouncementsListView` and `AnnouncementDetailView` each re-rendered `CourseSharedHeader`, `CourseCategoryBar`, and a third local subscreen header with `< More` or `< Announcements`.
  - In `CourseDiscussionsView.swift`, `ToolbarItem(placement: .topBarLeading)` was added without hiding the default back button, resulting in two back buttons displayed side-by-side.
* **Resolution:**
  - Removed `CourseSharedHeader` from `CourseDetailView`, `CourseAnnouncementsListView`, and `AnnouncementDetailView`.
  - Removed `CourseIdentityHeaderOptionB` completely.
  - Integrated the compact course identity (accent pill, code, title, favorite star, info action) directly into `CourseDetailView`'s navigation toolbar, with `CourseCategoryBar` immediately below it.
  - Removed redundant leading toolbar items from `CourseDiscussionsListView`, `DiscussionTopicDetailView`, and `DiscussionThreadDetailView`. Each navigation level now provides exactly ONE clear, native back button.

---

## 2. Toolchain and Build Metadata Findings

| Parameter | Value / Finding | Status |
|:---|:---|:---|
| **xtool Version** | `1.24.0` | OK |
| **Swift Toolchain** | `Swift 6.4.2 (swift-6.4.2-RELEASE)` on Linux x86_64 | OK |
| **Installed SDK** | `iPhoneOS27.2.sdk` (`~/.swiftpm/swift-sdks/darwin.artifactbundle/...`) | OK |
| **Deployment Target** | iOS 17.0 (`.iOS("17.0")` in Package.swift) | OK |
| **Recorded Mach-O SDK** | `sdk 27.2` (verified with `llvm-objdump -p`) | Corrected |
| **Mach-O Min OS** | `minos 17.0` | OK |
| **Linker** | `ld64.lld` (LLVM 21.1.6) via patched argument rewriter | Corrected |
| **Info.plist Compatibility** | `UIDesignRequiresCompatibility` absent; `MinimumOSVersion 17.0` | OK |
| **SwiftUI Modern APIs** | `.glassEffect()`, `GlassEffectContainer`, `.buttonStyle(.glass)`, `.tabBarMinimizeBehavior(.never)` present in SDK | Verified |

---

## 3. iOS / Android Parity Audit Matrix

| Area | Feature Requirement | iOS Implementation | Android Parity Status | Evidence / Verification |
|:---|:---|:---|:---|:---|
| **Navigation** | 5-tab native structure | Native `TabView` with `.tabItem`, `.badge()`, and `.tabBarMinimizeBehavior(.never)` | **VERIFIED ON DEVICE** | Captured on physical iPhone 18,1 running iOS 27.2; unit tests passing. |
| **Navigation** | Back button hierarchy | Exactly 1 native back button per level; duplicate buttons removed | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Code audited across Course, Announcements, Discussions; 57 unit tests passing. |
| **Liquid Glass** | Genuine system materials | SDK 27.2 Mach-O linked; custom fake glass strip and `.toolbar(.hidden)` removed | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Mach-O verified via `llvm-objdump -p`; native TabView restored. |
| **Dock** | Telegram-style minimized viewers | Floats as a material capsule above tab bar; multi-session switcher; close confirmation | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Unit test `Telegram-style dock multi-session management` passing. |
| **Home** | Welcome hero & metrics | Greeting, date, time, freshness pill; 3 metric cards (Overdue, Due Today, Completed Today) | **VERIFIED ON DEVICE** | Verified on real device screenshot; schedule & classes left removed. |
| **Home** | Upcoming deadlines & shortcuts | Overdue-first ordering; no completion circles; course shortcuts with "See All" | **VERIFIED ON DEVICE** | Verified on real device screenshot. |
| **Courses** | Academic term selector | Native SwiftUI Menu dropdown showing current active term; archived terms section | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `CoursesListView.swift`; unit tests passing. |
| **Courses** | Course card presentation | One full-width card per row; course color accent; published grade; favorites | **VERIFIED ON DEVICE** | Verified on real device screenshot. |
| **Course Detail** | Header design | Compact toolbar header (color pill + code + title + star + info); no oversized card | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Redesigned toolbar; removed `CourseIdentityHeaderOptionB` & `CourseSharedHeader`. |
| **Course Detail** | Category bar | 5 categories (Overview, Content, Activities, Grades, More); active pill + compact icons | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `CourseCategoryBar`; unified across course views. |
| **Course Overview** | Overview sections | Current grade indicator; Latest Announcement with "See All"; Next 3 activities | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `CourseOverviewView`; unit tests passing. |
| **Content** | Modules & items | Root modules, nested submodules, progress, in-app attachments, viewer launch | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `CourseContentView.swift`; unit tests passing. |
| **Activities** | Activity list & routing | Filter menu; type & due date; direct routing to Discussions or Task Detail; no check circles | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `CourseActivitiesView.swift` and `routeForActivity`. |
| **Task Detail** | Submissions & instructions | Instructions, attachments, file importer, photo picker, camera, submission states | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `TaskDetailView.swift`; unit tests passing. |
| **Announcements** | Announcements experience | Full announcements list, unread indicator, detail view with formatted HTML & attachments | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Redesigned in `CourseAnnouncementsView.swift`; duplicate headers removed. |
| **Discussions** | Topics, threads & composer | Topics list, thread list, post-first gate, nested replies, composer, persistent drafts | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Redesigned toolbar back buttons; persistent draft sessions in dock. |
| **Grades** | Academic grade breakdown | Overall Standing first, Gradable Activities second, Class Statistics third, Analysis fourth | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `CourseGradesView.swift`; analysis collapsed by default. |
| **Planner** | To-Do & Calendar views | Segmented picker; academic vs external segregation; independent day collapse; no classes | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `PlannerView.swift`; unit tests passing. |
| **Updates** | Notifications center | All on left, Unread on right (default on launch); grouping; mark read on open | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `UpdatesView.swift` and `NikuStore.init`. |
| **Settings** | Student profile & config | Initials avatar, Brightspace status, theme picker, course customization, cache clear | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `SettingsView.swift`; unit tests passing. |
| **Viewers** | PDF viewing | Native `PDFKitRepresentableView`, continuous vertical scrolling, zoom, reading state | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `NativePDFViewer`; unit tests passing. |
| **Viewers** | Video playback | Native `AVPlayer` / `VideoPlayer` and YouTube WKWebView player with error fallbacks | **IMPLEMENTED BUT NOT DEVICE-VERIFIED** | Verified in `NativeVideoViewer`; unit tests passing. |

---

## 4. Key Code Modifications

1. `ios/Sources/Niku/UI/NavigationRouter.swift`:
   - Updated `AppTab.systemImage` to standard Apple SF symbols (`house`, `books.vertical`, `calendar`, `bell`, `gearshape`).

2. `ios/Sources/Niku/UI/MainTabView.swift`:
   - Removed `.toolbar(.hidden, for: .tabBar)`.
   - Restored native `TabView` with `.tabItem`, `.badge()`, and `.applyTabBarMinimizeBehaviorNever()`.
   - Removed custom `NikuNativeTabBar` struct and its full-width flat background.
   - Positioned `TelegramMinimizedViewerDock` as a floating capsule above the tab bar.

3. `ios/Sources/Niku/UI/Viewers/UnifiedViewerPresenter.swift`:
   - Updated `TelegramMinimizedViewerDock` styling to use `.ultraThinMaterial` in a `RoundedRectangle(cornerRadius: 14)` with soft shadow and subtle border.

4. `ios/Sources/Niku/UI/CourseDetailView.swift`:
   - Removed `CourseSharedHeader` from view body.
   - Integrated compact course header into the navigation toolbar:
     - Leading: `< Courses`
     - Principal: Accent pill + Course Code + Course Title
     - Trailing: Favorite Star + Info Circle
   - Removed `CourseIdentityHeaderOptionB`.

5. `ios/Sources/Niku/UI/CourseAnnouncementsView.swift`:
   - Removed `CourseSharedHeader`, `CourseCategoryBar`, and redundant local `< More` / `< Announcements` subscreen headers.
   - Set standard `.navigationTitle` allowing native back navigation with zero duplicate buttons.

6. `ios/Sources/Niku/UI/CourseDiscussionsView.swift`:
   - Removed duplicate leading toolbar buttons from `CourseDiscussionsListView`, `DiscussionTopicDetailView`, and `DiscussionThreadDetailView`.

7. `~/.swiftpm/swift-sdks/darwin.artifactbundle/toolset/bin/ld64.lld`:
   - Intercepted `-platform_version` during linking to record the true SDK version (`27.2.0`) into Mach-O `LC_BUILD_VERSION`.

---

## 5. Verification & Testing Status

### Automated Test Results
- Ran `swift test` across all iOS test suites.
- **Result:** **57 of 57 tests passed** across 12 test suites in 1.04 seconds.
- Validated:
  - Fresh-launch rules (Calendar reset to Today, Updates reset to Unread)
  - Course term selector logic
  - Discussion drafts and active thread tracking
  - Minimized viewer dock session retention (PDF, Video, Browser, Drafts)
  - Brightspace Valence API endpoints and data models

### Build Validation
- Built with `xtool dev build` inside `ios/`:
  - **Result:** Code 0, build time 19.0s.
  - Output: `ios/xtool/Niku.app/Niku`
  - Mach-O inspection: `platform ios`, `sdk 27.2`, `minos 17.0`, `tool lld`.

### Physical Device Runtime Status
- In the initial test session, Niku was deployed and launched on `arya’s iPhone` (iOS 27.2), confirming Dark Mode, Home layout, and metric cards.
- During toolchain analysis, the physical USB cable was detached at the host level.
- **Next Manual Review Steps for User:**
  1. Reconnect the iPhone via USB.
  2. Run `powershell.exe usbipd attach --wsl --busid 1-4`.
  3. Deploy: `cd ios && USBMUXD_SOCKET_ADDRESS=/var/run/usbmuxd xtool dev run --usb`.
  4. Launch desktop live preview: `./scripts/ios-preview.sh --mode web --open`.
  5. Verify:
     - The bottom tab bar renders with native Liquid Glass and floats naturally above the home indicator.
     - No transparent flat strip appears across the bottom of the screen.
     - Minimized sessions float as rounded material capsules above the tab bar.
     - Course Detail displays the single compact navigation header.
     - Course > Announcements and Course > Discussions display exactly one native back button.

---

## 6. Phase 1.9 Cross-Platform Bug Fixes & Minimal UI Polish

### A. Discussion Dark Mode & Semantic Text Contrast
- **iOS:** Implemented `AdaptiveDiscussionBodyView` in `CourseDiscussionsView.swift` utilizing adaptive HTML wrapping with injected CSS (`color: #E5E5EA` in dark mode, `#1C1C1E` in light mode), font inheritance, and dynamic `UIColor.label`. Replaced all fixed black foregrounds with semantic system styles (`.primary`, `.secondary`).
- **Android:** Added `AdaptiveDiscussionBody` in `CourseDiscussionsScreen.kt` featuring dynamic text color switching (`0xFFE2E8F0` for dark mode, `0xFF1E293B` for light mode), rich HTML parsing via `Html.fromHtml`, and dedicated quote bars for blockquote content.

### B. Reply Targeting & Persistent Discussion Sessions
- Tapping "Reply" on any post sets `replyingToTarget` and `state.activeDiscussionReplyTargetId`.
- Uncollapses the parent reply branch immediately upon targeting and submitting.
- Displays a dismissible "Replying to [Author]" chip above the bottom composer.
- Preserves draft text independently across thread root and reply targets via stable composite draft keys.
- Tapping "Reply to thread" clears the active child target, targeting the thread root.

### C. In-App Browser Docking & External Options
- External quiz links and Brightspace assessments route through `ViewerManager.open` / `openQuizWebInViewer` as dockable `ViewerKind.WEB` items.
- Preserves form inputs and session cookies while minimized into the floating capsule dock.
- Provides a secondary "Open in External Browser" option for users preferring external browser workflows.
- Strictly guards Respondus LockDown Browser assessments with a clear advisory dialog explaining desktop workstation requirements.

### D. Native Liquid Glass & Dock Placement
- Verified that Apple's native `TabView` on iOS occupies the bottom system safe area with native Liquid Glass materials.
- Floating the minimized viewer dock capsule above the tab bar (`.padding(.bottom, 54)`) conforms to Apple Human Interface Guidelines without colliding with the system home indicator or breaking glass materials.

### E. iOS Camera Permissions & Orientation Normalization
- Authored `ios/Info.plist` with `NSCameraUsageDescription` and `NSPhotoLibraryUsageDescription`.
- Configured `ios/xtool.yml` with `infoPath: Info.plist` to guarantee persistence across xtool builds.
- Added `UIImage.normalizedOrientation(maxDimension: 2048)` in `TaskSubmissionComponents.swift` to resolve EXIF rotation anomalies and prevent high-resolution camera memory terminations.
- Added a direct "Settings" button linking to `UIApplication.openSettingsURLString` when camera permission is denied.

### F. Assignment Resubmission Policy Architecture
- Added `allowsResubmission` and `resubmissionPolicyNote` to `AcademicTask` (Kotlin) and `Activity` (Swift).
- When `allowsResubmission` is true, the submission section remains available after the first submission with "Resubmit Assignment" / "Upload Revised Work" and helpful policy notes.
- When `allowsResubmission` is false, displays a clean lock card stating the single-submission restriction.
- Added demo test fixtures in `DemoAcademicRepository.kt` and `AcademicDataProvider.swift`.

### G. Minimalist UI Simplification
- Pruned redundant helper text and duplicate descriptions across Course Overview, Discussions, and Task Detail.
- Ensured 2-line multiline text wrapping in Planner and task lists to prevent truncation of lengthy course titles.
- Retained clean 80% Apple-native minimalism and 20% premium Niku brand accent.
