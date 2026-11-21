#!/usr/bin/env python3
"""
Niku Android Performance Benchmark & Analysis Script (API 34 / Pixel 8)
Measures:
1. Startup: Cold launch & Warm launch (min/avg/max)
2. Navigation: Transitions between Home, Courses, Course Detail, category switching, Planner, Updates, Settings
3. Scrolling & Jank: dumpsys gfxinfo com.niku.app framestats across Home, Courses, Planner, Updates, Content list, Discussions
4. Memory: dumpsys meminfo com.niku.app across initial, 4 courses, PDF viewer open, dock minimized, closed
"""

import subprocess
import time
import json
import re
import os
import sys

def get_adb_cmd():
    host = subprocess.check_output(['ip', 'route', 'show', 'default']).decode().split()[2]
    adb = '/home/arya/android-sdk/platform-tools/adb'
    env = os.environ.copy()
    env['ADB_SERVER_SOCKET'] = f'tcp:{host}:5037'
    return adb, env

ADB, ENV = get_adb_cmd()

def run_adb(args, timeout=30):
    cmd = [ADB] + args
    try:
        res = subprocess.run(cmd, env=ENV, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, timeout=timeout)
        return res.stdout
    except subprocess.TimeoutExpired:
        print(f"Command timed out: {' '.join(cmd)}", file=sys.stderr)
        return ""

def tap(x, y, sleep_after=1.0):
    run_adb(['shell', 'input', 'tap', str(x), str(y)])
    if sleep_after > 0:
        time.sleep(sleep_after)

def swipe(x1, y1, x2, y2, duration_ms=300, sleep_after=0.4):
    run_adb(['shell', 'input', 'swipe', str(x1), str(y1), str(x2), str(y2), str(duration_ms)])
    if sleep_after > 0:
        time.sleep(sleep_after)

def press_back(sleep_after=0.8):
    run_adb(['shell', 'input', 'keyevent', '4'])
    if sleep_after > 0:
        time.sleep(sleep_after)

def press_home(sleep_after=1.0):
    run_adb(['shell', 'input', 'keyevent', '3'])
    if sleep_after > 0:
        time.sleep(sleep_after)

def get_meminfo():
    out = run_adb(['shell', 'dumpsys', 'meminfo', 'com.niku.app'])
    res = {
        'native_heap_pss_kb': 0,
        'native_heap_alloc_kb': 0,
        'native_heap_size_kb': 0,
        'dalvik_heap_pss_kb': 0,
        'dalvik_heap_alloc_kb': 0,
        'dalvik_heap_size_kb': 0,
        'total_pss_kb': 0,
        'total_rss_kb': 0
    }
    for line in out.splitlines():
        if 'Native Heap' in line:
            parts = line.split()
            try:
                res['native_heap_pss_kb'] = int(parts[2])
                if len(parts) >= 9:
                    res['native_heap_size_kb'] = int(parts[7])
                    res['native_heap_alloc_kb'] = int(parts[8])
            except Exception:
                pass
        elif 'Dalvik Heap' in line:
            parts = line.split()
            try:
                res['dalvik_heap_pss_kb'] = int(parts[2])
                if len(parts) >= 9:
                    res['dalvik_heap_size_kb'] = int(parts[7])
                    res['dalvik_heap_alloc_kb'] = int(parts[8])
            except Exception:
                pass
        elif 'TOTAL PSS:' in line:
            m = re.search(r'TOTAL PSS:\s+(\d+)', line)
            if m:
                res['total_pss_kb'] = int(m.group(1))
            m_rss = re.search(r'TOTAL RSS:\s+(\d+)', line)
            if m_rss:
                res['total_rss_kb'] = int(m_rss.group(1))
        elif 'TOTAL' in line and res['total_pss_kb'] == 0:
            parts = line.split()
            if len(parts) >= 2 and parts[0] == 'TOTAL':
                try:
                    res['total_pss_kb'] = int(parts[1])
                except Exception:
                    pass
    return res

def parse_framestats(raw_output):
    """
    Parses `dumpsys gfxinfo com.niku.app framestats` dynamically using the CSV headers.
    """
    lines = raw_output.splitlines()
    in_stats = False
    durations_ms = []
    headers = []
    
    for line in lines:
        if line.startswith('---PROFILEDATA---'):
            if in_stats:
                in_stats = False
            else:
                in_stats = True
            continue
        if not in_stats:
            continue
        if line.startswith('Flags,'):
            headers = [h.strip() for h in line.split(',') if h.strip()]
            continue
        if in_stats and ',' in line and headers:
            parts = [p.strip() for p in line.split(',')]
            if len(parts) >= len(headers):
                try:
                    val_dict = {}
                    for h, val in zip(headers, parts):
                        val_dict[h] = int(val) if val.isdigit() or (val.startswith('-') and val[1:].isdigit()) else 0
                    
                    intended = val_dict.get('IntendedVsync', 0)
                    completed = val_dict.get('FrameCompleted', 0)
                    if completed == 0:
                        completed = val_dict.get('SwapBuffersCompleted', 0)
                    if completed == 0:
                        completed = val_dict.get('GpuCompleted', 0)
                    
                    if completed > intended > 0:
                        dur_ms = (completed - intended) / 1_000_000.0
                        if dur_ms < 2000.0: # Filter out multi-second app background pauses
                            durations_ms.append(dur_ms)
                except Exception:
                    pass
    
    if not durations_ms:
        return {
            'total_frames': 0,
            'janky_frames': 0,
            'jank_percentage': 0.0,
            'p50_ms': 0.0,
            'p90_ms': 0.0,
            'p95_ms': 0.0,
            'p99_ms': 0.0,
            'max_ms': 0.0,
            'avg_ms': 0.0
        }
    
    durations_ms.sort()
    total = len(durations_ms)
    janky = sum(1 for d in durations_ms if d > 16.666)
    
    def percentile(p):
        idx = int(p * total)
        return durations_ms[min(idx, total - 1)]
    
    return {
        'total_frames': total,
        'janky_frames': janky,
        'jank_percentage': round(janky / total * 100.0, 2),
        'p50_ms': round(percentile(0.50), 2),
        'p90_ms': round(percentile(0.90), 2),
        'p95_ms': round(percentile(0.95), 2),
        'p99_ms': round(percentile(0.99), 2),
        'max_ms': round(durations_ms[-1], 2),
        'avg_ms': round(sum(durations_ms) / total, 2)
    }

def benchmark_startup(iterations=4):
    print("--- 1. BENCHMARKING STARTUP (COLD & WARM) ---")
    cold_results = []
    for i in range(iterations):
        print(f"Cold launch #{i+1}...")
        out = run_adb(['shell', 'am', 'start-activity', '-W', '-S', 'com.niku.app/.MainActivity'], timeout=30)
        m_total = re.search(r'TotalTime:\s+(\d+)', out)
        m_wait = re.search(r'WaitTime:\s+(\d+)', out)
        total_val = int(m_total.group(1)) if m_total else (int(m_wait.group(1)) if m_wait else 0)
        wait_val = int(m_wait.group(1)) if m_wait else total_val
        cold_results.append({
            'run': i + 1,
            'total_time_ms': total_val,
            'wait_time_ms': wait_val
        })
        print(f"  Cold #{i+1}: Total={total_val}ms, Wait={wait_val}ms")
        time.sleep(2.0)
    
    warm_results = []
    for i in range(iterations):
        print(f"Warm launch #{i+1}...")
        press_home(sleep_after=1.5)
        out = run_adb(['shell', 'am', 'start-activity', '-W', 'com.niku.app/.MainActivity'], timeout=30)
        m_total = re.search(r'TotalTime:\s+(\d+)', out)
        m_wait = re.search(r'WaitTime:\s+(\d+)', out)
        total_val = int(m_total.group(1)) if m_total else (int(m_wait.group(1)) if m_wait else 0)
        wait_val = int(m_wait.group(1)) if m_wait else total_val
        warm_results.append({
            'run': i + 1,
            'total_time_ms': total_val,
            'wait_time_ms': wait_val
        })
        print(f"  Warm #{i+1}: Total={total_val}ms, Wait={wait_val}ms")
        time.sleep(1.5)
        
    return {
        'cold': cold_results,
        'warm': warm_results
    }

def benchmark_navigation():
    print("--- 2. BENCHMARKING NAVIGATION TRANSITIONS ---")
    nav_timings = {}
    
    # Ensure starting on Home
    tap(100, 2337, sleep_after=1.5)
    
    # 1. Home to Courses
    t0 = time.perf_counter()
    tap(320, 2337, sleep_after=0.8) # Courses tab
    t1 = time.perf_counter()
    nav_timings['home_to_courses_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # 2. Courses to Course Detail (CS 4120)
    t0 = time.perf_counter()
    tap(400, 450, sleep_after=0.8) # Tap CS 4120 card
    t1 = time.perf_counter()
    nav_timings['courses_to_course_detail_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # 3. Category Switching inside Course Detail
    # Overview -> Content
    t0 = time.perf_counter()
    tap(324, 360, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['course_tab_content_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # Content -> Activities
    t0 = time.perf_counter()
    tap(540, 360, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['course_tab_activities_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # Activities -> Grades
    t0 = time.perf_counter()
    tap(756, 360, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['course_tab_grades_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # Grades -> More
    t0 = time.perf_counter()
    tap(972, 360, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['course_tab_more_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # More -> Discussions
    t0 = time.perf_counter()
    tap(500, 520, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['more_to_discussions_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # Back to Course More -> Back to Courses
    press_back(sleep_after=0.8)
    press_back(sleep_after=0.8)
    
    # 4. Planner Tab
    t0 = time.perf_counter()
    tap(540, 2337, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['to_planner_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # Planner segment switch (Calendar vs To-Do)
    t0 = time.perf_counter()
    tap(780, 220, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['planner_segment_switch_calendar_todo_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # 5. Updates Tab
    t0 = time.perf_counter()
    tap(760, 2337, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['to_updates_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # 6. Settings Tab
    t0 = time.perf_counter()
    tap(980, 2337, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['to_settings_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    # 7. Back to Home
    t0 = time.perf_counter()
    tap(100, 2337, sleep_after=0.8)
    t1 = time.perf_counter()
    nav_timings['to_home_ms'] = round((t1 - t0 - 0.8) * 1000, 2)
    
    for k, v in nav_timings.items():
        print(f"  {k}: {v}ms")
    return nav_timings

def benchmark_scrolling():
    print("--- 3. BENCHMARKING SCROLLING & JANK (dumpsys gfxinfo) ---")
    scroll_results = {}
    
    # 1. Home Screen
    print("Scrolling Home...")
    tap(100, 2337, sleep_after=1.0)
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(4):
        swipe(540, 1600, 540, 600, duration_ms=250, sleep_after=0.3)
        swipe(540, 600, 540, 1600, duration_ms=250, sleep_after=0.3)
    time.sleep(0.5)
    stats_raw = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'framestats'])
    scroll_results['home'] = parse_framestats(stats_raw)
    print(f"  Home: {scroll_results['home']}")
    
    # 2. Courses Screen
    print("Scrolling Courses...")
    tap(320, 2337, sleep_after=1.0)
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(4):
        swipe(540, 1600, 540, 600, duration_ms=250, sleep_after=0.3)
        swipe(540, 600, 540, 1600, duration_ms=250, sleep_after=0.3)
    time.sleep(0.5)
    stats_raw = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'framestats'])
    scroll_results['courses'] = parse_framestats(stats_raw)
    print(f"  Courses: {scroll_results['courses']}")
    
    # 3. Planner Screen
    print("Scrolling Planner...")
    tap(540, 2337, sleep_after=1.0)
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(4):
        swipe(540, 1600, 540, 600, duration_ms=250, sleep_after=0.3)
        swipe(540, 600, 540, 1600, duration_ms=250, sleep_after=0.3)
    time.sleep(0.5)
    stats_raw = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'framestats'])
    scroll_results['planner'] = parse_framestats(stats_raw)
    print(f"  Planner: {scroll_results['planner']}")
    
    # 4. Updates Screen
    print("Scrolling Updates...")
    tap(760, 2337, sleep_after=1.0)
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(4):
        swipe(540, 1600, 540, 600, duration_ms=250, sleep_after=0.3)
        swipe(540, 600, 540, 1600, duration_ms=250, sleep_after=0.3)
    time.sleep(0.5)
    stats_raw = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'framestats'])
    scroll_results['updates'] = parse_framestats(stats_raw)
    print(f"  Updates: {scroll_results['updates']}")
    
    # 5. Course Content List
    print("Scrolling Course Content...")
    tap(320, 2337, sleep_after=1.0) # Courses
    tap(400, 450, sleep_after=1.0) # CS 4120
    tap(324, 360, sleep_after=1.0) # Content tab
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(4):
        swipe(540, 1600, 540, 700, duration_ms=250, sleep_after=0.3)
        swipe(540, 700, 540, 1600, duration_ms=250, sleep_after=0.3)
    time.sleep(0.5)
    stats_raw = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'framestats'])
    scroll_results['course_content'] = parse_framestats(stats_raw)
    print(f"  Course Content: {scroll_results['course_content']}")
    
    # 6. Discussions List
    print("Scrolling Discussions...")
    tap(972, 360, sleep_after=1.0) # More tab
    tap(500, 520, sleep_after=1.0) # Discussions row
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(4):
        swipe(540, 1600, 540, 700, duration_ms=250, sleep_after=0.3)
        swipe(540, 700, 540, 1600, duration_ms=250, sleep_after=0.3)
    time.sleep(0.5)
    stats_raw = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'framestats'])
    scroll_results['discussions'] = parse_framestats(stats_raw)
    print(f"  Discussions: {scroll_results['discussions']}")
    
    # Return to Home
    press_back(sleep_after=0.8)
    press_back(sleep_after=0.8)
    tap(100, 2337, sleep_after=1.0)
    
    return scroll_results

def benchmark_memory():
    print("--- 4. BENCHMARKING MEMORY LIFECYCLE (dumpsys meminfo) ---")
    mem_results = {}
    
    # 1. Initial Home
    tap(100, 2337, sleep_after=1.5)
    mem_results['1_initial_home'] = get_meminfo()
    print("1. Initial Home:", mem_results['1_initial_home'])
    
    # 2. After visiting 4 courses
    tap(320, 2337, sleep_after=1.0) # Courses
    course_positions = [(400, 450), (400, 750), (400, 1050), (400, 1350)]
    for pos in course_positions:
        tap(pos[0], pos[1], sleep_after=1.0)
        tap(324, 360, sleep_after=0.5)
        tap(540, 360, sleep_after=0.5)
        press_back(sleep_after=0.8)
        time.sleep(0.5)
        
    mem_results['2_after_4_courses'] = get_meminfo()
    print("2. After 4 courses:", mem_results['2_after_4_courses'])
    
    # 3. While opening PDF viewer (CS 4120 Content -> Syllabus PDF)
    tap(400, 450, sleep_after=1.0)
    tap(324, 360, sleep_after=1.0) # Content tab
    tap(500, 650, sleep_after=2.5) # Tap Syllabus PDF item
    
    mem_results['3_pdf_viewer_active'] = get_meminfo()
    print("3. While opening PDF viewer:", mem_results['3_pdf_viewer_active'])
    
    # 4. Minimize to bottom dock
    press_back(sleep_after=1.5)
    mem_results['4_pdf_viewer_minimized'] = get_meminfo()
    print("4. After minimizing to dock:", mem_results['4_pdf_viewer_minimized'])
    
    # 5. Close viewer from dock (tap the 'X' button on the dock bar ~ x=1000, y=2130)
    tap(1000, 2130, sleep_after=1.5)
    mem_results['5_pdf_viewer_closed'] = get_meminfo()
    print("5. After closing viewer:", mem_results['5_pdf_viewer_closed'])
    
    # Return to Home
    press_back(sleep_after=0.8)
    tap(100, 2337, sleep_after=1.0)
    
    return mem_results

def main():
    print("========================================================")
    print("  NIKU ANDROID PERFORMANCE BENCHMARK SUITE (PIXEL 8)    ")
    print("========================================================")
    
    # 1. Startup
    startup = benchmark_startup(iterations=4)
    
    # 2. Navigation
    navigation = benchmark_navigation()
    
    # 3. Scrolling & Jank
    scrolling = benchmark_scrolling()
    
    # 4. Memory
    memory = benchmark_memory()
    
    results = {
        'startup': startup,
        'navigation': navigation,
        'scrolling': scrolling,
        'memory': memory
    }
    
    out_file = '/home/arya/projects/niku-mobile/benchmark_results_android.json'
    with open(out_file, 'w') as f:
        json.dump(results, f, indent=2)
    print(f"\nBenchmark completed successfully! All results saved to {out_file}")

if __name__ == '__main__':
    main()
