#!/usr/bin/env python3
"""
Measures scrolling gfxinfo and memory lifecycle across all required screens.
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

def parse_gfxinfo_summary(raw):
    """
    Extracts summary metrics from dumpsys gfxinfo com.niku.app
    """
    res = {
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
    for line in raw.splitlines():
        m_tot = re.search(r'Total frames rendered:\s+(\d+)', line)
        if m_tot and res['total_frames'] == 0:
            res['total_frames'] = int(m_tot.group(1))
        m_jank = re.search(r'Janky frames:\s+(\d+)\s+\(([\d.]+)%\)', line)
        if m_jank and res['janky_frames'] == 0:
            res['janky_frames'] = int(m_jank.group(1))
            res['jank_percentage'] = float(m_jank.group(2))
        m_p50 = re.search(r'50th percentile:\s+(\d+)ms', line)
        if m_p50 and res['p50_ms'] == 0.0:
            res['p50_ms'] = float(m_p50.group(1))
        m_p90 = re.search(r'90th percentile:\s+(\d+)ms', line)
        if m_p90 and res['p90_ms'] == 0.0:
            res['p90_ms'] = float(m_p90.group(1))
        m_p95 = re.search(r'95th percentile:\s+(\d+)ms', line)
        if m_p95 and res['p95_ms'] == 0.0:
            res['p95_ms'] = float(m_p95.group(1))
        m_p99 = re.search(r'99th percentile:\s+(\d+)ms', line)
        if m_p99 and res['p99_ms'] == 0.0:
            res['p99_ms'] = float(m_p99.group(1))
        m_ui = re.search(r'Number Slow UI thread:\s+(\d+)', line)
        if m_ui and res['slow_ui_thread_frames'] == 0:
            res['slow_ui_thread_frames'] = int(m_ui.group(1))
        m_draw = re.search(r'Number Slow issue draw commands:\s+(\d+)', line)
        if m_draw and res['slow_draw_frames'] == 0:
            res['slow_draw_frames'] = int(m_draw.group(1))
        m_dl = re.search(r'Number Frame deadline missed:\s+(\d+)', line)
        if m_dl and res['missed_deadline_frames'] == 0:
            res['missed_deadline_frames'] = int(m_dl.group(1))
    return res

def scroll_test(name, prep_fn):
    print(f"Testing scrolling on {name}...")
    prep_fn()
    time.sleep(0.5)
    run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app', 'reset'])
    for _ in range(5):
        swipe(540, 1600, 540, 600, duration_ms=200, sleep_after=0.25)
        swipe(540, 600, 540, 1600, duration_ms=200, sleep_after=0.25)
    time.sleep(0.5)
    out = run_adb(['shell', 'dumpsys', 'gfxinfo', 'com.niku.app'])
    metrics = parse_gfxinfo_summary(out)
    print(f"  {name}: {metrics['total_frames']} frames, {metrics['janky_frames']} jank ({metrics['jank_percentage']}%), p50={metrics['p50_ms']}ms, p90={metrics['p90_ms']}ms, p95={metrics['p95_ms']}ms, p99={metrics['p99_ms']}ms")
    return metrics

def main():
    # Make sure app is foreground
    run_adb(['shell', 'am', 'start', '-n', 'com.niku.app/.MainActivity'])
    time.sleep(1.0)
    
    scrolling_results = {}
    
    # 1. Home
    scrolling_results['home'] = scroll_test('Home', lambda: tap(100, 2337))
    
    # 2. Courses
    scrolling_results['courses'] = scroll_test('Courses', lambda: tap(320, 2337))
    
    # 3. Planner
    scrolling_results['planner'] = scroll_test('Planner', lambda: tap(540, 2337))
    
    # 4. Updates
    scrolling_results['updates'] = scroll_test('Updates', lambda: tap(760, 2337))
    
    # 5. Course Content List
    def prep_content():
        tap(320, 2337)
        tap(400, 450) # CS 4120
        tap(324, 360) # Content tab
    scrolling_results['content_list'] = scroll_test('Content List', prep_content)
    press_back()
    
    # 6. Discussions List
    def prep_discussions():
        tap(320, 2337)
        tap(400, 450) # CS 4120
        tap(972, 360) # More tab
        tap(500, 520) # Discussions row
    scrolling_results['discussions'] = scroll_test('Discussions', prep_discussions)
    press_back()
    press_back()
    
    # Memory tests
    print("\n--- MEASURING MEMORY LIFECYCLE ---")
    memory_results = {}
    
    # Initial
    tap(100, 2337, sleep_after=1.0)
    memory_results['initial_home'] = get_meminfo()
    print("Initial Home:", memory_results['initial_home'])
    
    # After 4 courses
    tap(320, 2337, sleep_after=0.8)
    for y in [450, 750, 1050, 1350]:
        tap(400, y, sleep_after=0.8)
        tap(324, 360, sleep_after=0.5)
        tap(540, 360, sleep_after=0.5)
        press_back(sleep_after=0.8)
    memory_results['after_4_courses'] = get_meminfo()
    print("After 4 courses:", memory_results['after_4_courses'])
    
    # While opening PDF viewer
    tap(400, 450, sleep_after=0.8) # CS 4120
    tap(324, 360, sleep_after=0.8) # Content
    tap(500, 650, sleep_after=2.5) # Syllabus PDF item
    memory_results['pdf_viewer_active'] = get_meminfo()
    print("PDF Viewer Active:", memory_results['pdf_viewer_active'])
    
    # Minimize to dock (system back)
    press_back(sleep_after=1.2)
    memory_results['pdf_viewer_minimized'] = get_meminfo()
    print("PDF Viewer Minimized:", memory_results['pdf_viewer_minimized'])
    
    # Close viewer from dock (tap X button at top-right of dock item)
    tap(1010, 2130, sleep_after=1.5)
    memory_results['pdf_viewer_closed'] = get_meminfo()
    print("PDF Viewer Closed:", memory_results['pdf_viewer_closed'])
    
    final_output = {
        'scrolling': scrolling_results,
        'memory': memory_results
    }
    with open('/home/arya/projects/niku-mobile/scrolling_memory_detailed.json', 'w') as f:
        json.dump(final_output, f, indent=2)
    print("\nDone! Saved to scrolling_memory_detailed.json")

if __name__ == '__main__':
    main()
