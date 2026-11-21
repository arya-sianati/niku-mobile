#!/usr/bin/env python3
"""
Accurately measures framestats and memory across all required flows.
"""

import subprocess
import time
import json
import re
import os

host = subprocess.check_output(['ip', 'route', 'show', 'default']).decode().split()[2]
adb = '/home/arya/android-sdk/platform-tools/adb'
env = os.environ.copy()
env['ADB_SERVER_SOCKET'] = f'tcp:{host}:5037'

def run_adb(args):
    cmd = [adb] + args
    res = subprocess.run(cmd, env=env, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    return res.stdout

def tap(x, y, sleep_after=0.8):
    run_adb(['shell', 'input', 'tap', str(x), str(y)])
    time.sleep(sleep_after)

def swipe(x1, y1, x2, y2, duration_ms=250, sleep_after=0.3):
    run_adb(['shell', 'input', 'swipe', str(x1), str(y1), str(x2), str(y2), str(duration_ms)])
    time.sleep(sleep_after)

def press_back(sleep_after=0.8):
    run_adb(['shell', 'input', 'keyevent', '4'])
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

def parse_active_gfxinfo(raw):
    # Find the ViewRootImpl block that has visibility=0 (or the highest rendered frame count)
    blocks = raw.split('** Graphics info for pid')
    best_stats = {
        'total_frames': 0,
        'janky_frames': 0,
        'jank_percentage': 0.0,
        'p50_ms': 0.0,
        'p90_ms': 0.0,
        'p95_ms': 0.0,
        'p99_ms': 0.0,
        'slow_ui_thread_frames': 0,
        'slow_draw_frames': 0,
        'missed_deadline_frames': 0
    }
    
    # Also parse all individual blocks
    candidates = raw.split('ViewRootImpl@')
    for c in candidates:
        m_tot = re.search(r'Total frames rendered:\s+(\d+)', c)
        if m_tot:
            tot = int(m_tot.group(1))
            if tot > best_stats['total_frames']:
                best_stats['total_frames'] = tot
                m_jank = re.search(r'Janky frames:\s+(\d+)\s+\(([\d.]+)%\)', c)
                if m_jank:
                    best_stats['janky_frames'] = int(m_jank.group(1))
                    best_stats['jank_percentage'] = float(m_jank.group(2))
                m_p50 = re.search(r'50th percentile:\s+(\d+)ms', c)
                if m_p50: best_stats['p50_ms'] = float(m_p50.group(1))
                m_p90 = re.search(r'90th percentile:\s+(\d+)ms', c)
                if m_p90: best_stats['p90_ms'] = float(m_p90.group(1))
                m_p95 = re.search(r'95th percentile:\s+(\d+)ms', c)
                if m_p95: best_stats['p95_ms'] = float(m_p95.group(1))
                m_p99 = re.search(r'99th percentile:\s+(\d+)ms', c)
                if m_p99: best_stats['p99_ms'] = float(m_p99.group(1))
                m_ui = re.search(r'Number Slow UI thread:\s+(\d+)', c)
                if m_ui: best_stats['slow_ui_thread_frames'] = int(m_ui.group(1))
                m_draw = re.search(r'Number Slow issue draw commands:\s+(\d+)', c)
                if m_draw: best_stats['slow_draw_frames'] = int(m_draw.group(1))
                m_dl = re.search(r'Number Frame deadline missed:\s+(\d+)', c)
                if m_dl: best_stats['missed_deadline_frames'] = int(m_dl.group(1))

    # If no candidate block had frames, check global block
    if best_stats['total_frames'] == 0:
        m_tot = re.search(r'Total frames rendered:\s+(\d+)', raw)
        if m_tot:
            best_stats['total_frames'] = int(m_tot.group(1))
            m_jank = re.search(r'Janky frames:\s+(\d+)\s+\(([\d.]+)%\)', raw)
            if m_jank:
                best_stats['janky_frames'] = int(m_jank.group(1))
                best_stats['jank_percentage'] = float(m_jank.group(2))
            m_p50 = re.search(r'50th percentile:\s+(\d+)ms', raw)
            if m_p50: best_stats['p50_ms'] = float(m_p50.group(1))
            m_p90 = re.search(r'90th percentile:\s+(\d+)ms', raw)
            if m_p90: best_stats['p90_ms'] = float(m_p90.group(1))
            m_p95 = re.search(r'95th percentile:\s+(\d+)ms', raw)
            if m_p95: best_stats['p95_ms'] = float(m_p95.group(1))
            m_p99 = re.search(r'99th percentile:\s+(\d+)ms', raw)
            if m_p99: best_stats['p99_ms'] = float(m_p99.group(1))
    return best_stats

def scroll_and_measure(name, prep_fn):
    print(f"\n--- Measuring Scrolling on {name} ---")
    prep_fn()
    time.sleep(0.5)
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(5):
        swipe(540, 1600, 540, 600, duration_ms=250, sleep_after=0.25)
        swipe(540, 600, 540, 1600, duration_ms=250, sleep_after=0.25)
    time.sleep(0.5)
    out = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app'])
    res = parse_active_gfxinfo(out)
    print(f"Result for {name}: {res['total_frames']} frames, {res['janky_frames']} jank ({res['jank_percentage']}%), p50={res['p50_ms']}ms, p90={res['p90_ms']}ms, p95={res['p95_ms']}ms, p99={res['p99_ms']}ms")
    return res

def main():
    run_adb(['shell', 'am', 'start', '-n', 'com.niku.app/.MainActivity'])
    time.sleep(1.0)
    
    results = {}
    
    # 1. Home
    results['home'] = scroll_and_measure('Home', lambda: tap(100, 2337))
    
    # 2. Courses
    results['courses'] = scroll_and_measure('Courses', lambda: tap(320, 2337))
    
    # 3. Planner (To-Do & Calendar)
    results['planner_todo'] = scroll_and_measure('Planner (To-Do)', lambda: (tap(540, 2337), tap(780, 220)))
    results['planner_calendar'] = scroll_and_measure('Planner (Calendar)', lambda: tap(280, 220))
    
    # 4. Updates
    results['updates'] = scroll_and_measure('Updates', lambda: tap(760, 2337))
    
    # 5. Course Content List
    def open_content():
        tap(320, 2337)
        tap(400, 450) # CS 4120
        tap(324, 360) # Content
    results['course_content'] = scroll_and_measure('Course Content List', open_content)
    
    # 6. Discussions List
    def open_discussions():
        tap(972, 360) # More
        tap(500, 520) # Discussions
    results['discussions'] = scroll_and_measure('Discussions List', open_discussions)
    
    # Exit back to Courses list
    tap(60, 150) # Back out of discussion
    tap(320, 2337) # Close course
    
    # Memory Lifecycle
    print("\n========================================================")
    print("  MEASURING ACCURATE MEMORY LIFECYCLE (dumpsys meminfo) ")
    print("========================================================")
    mem_results = {}
    
    # Initial Home
    tap(100, 2337, sleep_after=1.0)
    mem_results['1_initial_home'] = get_meminfo()
    print("1. Initial Home:", mem_results['1_initial_home'])
    
    # After visiting 4 courses
    tap(320, 2337, sleep_after=0.8)
    # Course 1
    tap(400, 450, sleep_after=0.8)
    tap(324, 360, sleep_after=0.5)
    tap(320, 2337, sleep_after=0.8)
    # Course 2
    tap(400, 750, sleep_after=0.8)
    tap(324, 360, sleep_after=0.5)
    tap(320, 2337, sleep_after=0.8)
    # Course 3
    tap(400, 1050, sleep_after=0.8)
    tap(324, 360, sleep_after=0.5)
    tap(320, 2337, sleep_after=0.8)
    # Course 4
    tap(400, 1350, sleep_after=0.8)
    tap(324, 360, sleep_after=0.5)
    tap(320, 2337, sleep_after=0.8)
    mem_results['2_after_4_courses'] = get_meminfo()
    print("2. After 4 courses:", mem_results['2_after_4_courses'])
    
    # While opening PDF viewer
    tap(400, 450, sleep_after=0.8)
    tap(324, 360, sleep_after=0.8)
    tap(500, 650, sleep_after=3.0) # Open syllabus PDF
    mem_results['3_pdf_viewer_active'] = get_meminfo()
    print("3. While opening PDF viewer:", mem_results['3_pdf_viewer_active'])
    
    # Minimize PDF viewer to dock
    press_back(sleep_after=1.5)
    mem_results['4_pdf_viewer_minimized'] = get_meminfo()
    print("4. After minimizing to dock:", mem_results['4_pdf_viewer_minimized'])
    
    # Close viewer from dock (tap X button at top-right of dock item)
    tap(1010, 2130, sleep_after=1.5)
    mem_results['5_pdf_viewer_closed'] = get_meminfo()
    print("5. After closing viewer:", mem_results['5_pdf_viewer_closed'])
    
    # Return to Home
    tap(100, 2337, sleep_after=1.0)
    
    output = {
        'scrolling': results,
        'memory': mem_results
    }
    with open('/home/arya/projects/niku-mobile/benchmark_final_android.json', 'w') as f:
        json.dump(output, f, indent=2)
    print("\nSaved all results to /home/arya/projects/niku-mobile/benchmark_final_android.json")

if __name__ == '__main__':
    main()
