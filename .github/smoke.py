"""エミュレータ上で主な操作を一通り行い、結果を shots/ に残す。"""
import os, re, subprocess, sys, time, traceback
import xml.etree.ElementTree as ET

os.makedirs("shots", exist_ok=True)
log = []

def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True, timeout=120).stdout

def sh(cmd):
    return adb("shell", cmd).decode(errors="replace")

def nodes():
    for _ in range(5):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        x = sh("cat /sdcard/ui.xml")
        if x.startswith("<?xml"):
            return list(ET.fromstring(x.encode()).iter("node"))
        time.sleep(2)
    return []

def find(text):
    for n in nodes():
        if text in (n.get("text"), n.get("content-desc")) or (n.get("text") or "").startswith(text):
            a = list(map(int, re.findall(r"\d+", n.get("bounds"))))
            return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
    return None

def bounds(match):
    return [list(map(int, re.findall(r"\d+", n.get("bounds")))) for n in nodes() if match(n)]

def clocks():
    return bounds(lambda n: n.get("content-desc") == "時計")

def seekbars():
    return bounds(lambda n: (n.get("class") or "").endswith("SeekBar"))

def drag(x1, y1, x2, y2):
    sh(f"input swipe {x1} {y1} {x2} {y2} 800")
    time.sleep(2)

def texts():
    return [n.get("text") for n in nodes() if n.get("text")]

def tap(text, wait=2):
    p = find(text)
    if not p:
        raise AssertionError(f"'{text}' not found in {texts()}")
    sh(f"input tap {p[0]} {p[1]}")
    time.sleep(wait)

def hold(p, wait=2):
    sh(f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 1200")
    time.sleep(wait)

def shot(name):
    open(f"shots/{name}.png", "wb").write(adb("exec-out", "screencap", "-p"))

def home():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(3)

def step(name, fn):
    try:
        fn()
        log.append(f"PASS {name}")
    except Exception as e:
        log.append(f"FAIL {name}: {e}")
        traceback.print_exc()
    shot(f"{len(log):02d}")
    for _ in range(3):
        sh("input keyevent KEYCODE_BACK")
    home()

def expect(cond, msg):
    if not cond:
        raise AssertionError(msg + f" / screen: {texts()}")

EMPTY = (540, 1350)

def s_home():
    expect(find("アプリ") and find("設定"), "home buttons")

def s_place():
    hold(EMPTY); tap("アプリを置く"); tap("Calendar", 3)
    expect(find("Calendar"), "Calendar on home")

def s_folder():
    hold((270, 1700)); tap("フォルダを作る", 3)
    tap("Clock", 1); tap("Contacts", 1); tap("保存", 3)
    expect(find("フォルダ"), "folder on home")
    tap("フォルダ")
    expect(find("Clock") and find("Contacts"), "folder contents")
    shot("folder-open")

def s_drag():
    a = find("Calendar")
    sh(f"input draganddrop {a[0]} {a[1]} 945 1350 1500"); time.sleep(3)
    b = find("Calendar")
    expect(b and b[0] > 800, f"moved: {a} -> {b}")

def s_drawer():
    sh("input swipe 540 1800 540 700 200"); time.sleep(3)
    expect(find("検索") and find("Calendar"), "drawer by swipe up")
    shot("drawer")

def s_hide():
    tap("アプリ", 3); hold(find("Calendar")); shot("app-menu")
    tap("表示する場所を変える(非表示)"); tap("非表示(どこにも出さない)", 3)
    expect(not find("Calendar"), "hidden from drawer")
    home()
    expect(not find("Calendar"), "hidden from home")
    hold(EMPTY); tap("アプリを置く")
    expect(not find("Calendar"), "hidden from picker")

def s_settings():
    tap("設定", 3); shot("settings")
    tap("PINロック"); tap("設定する")
    sh("input text 2580"); tap("OK")
    sh("input text 2580"); tap("OK")
    tap("アプリの表示・非表示")
    expect(find("PINを入力"), "PIN asked")
    sh("input text 1111"); tap("OK")
    expect(not find("保存"), "wrong PIN rejected")

def s_icon():
    hold(find("設定")); shot("button-menu")
    expect(find("アイコンを変更"), "item menu")
    tap("アイコンを変更", 3); shot("icon-picker")
    tap("丸", 2); tap("電話", 3); shot("icon-changed")
    expect(find("設定"), "back on home after picking a preset")

def s_widget():
    hold(EMPTY); tap("他のアプリのウィジェットを置く", 3); shot("widgets")
    tap("Clock", 4)
    for label in ("CREATE", "Create", "ALLOW", "Allow"):
        if find(label):
            tap(label, 4)
            break
    shot("widget-placed")

def s_home_only():
    tap("設定", 3); tap("アプリの表示・非表示", 3)
    tap("Camera ホームのみ"); shot("visibility")
    tap("保存", 3); home()
    tap("アプリ", 3)
    expect(find("検索") and not find("Camera"), "home-only app absent from drawer")
    home(); hold((135, 1390)); tap("アプリを置く")
    expect(find("Camera"), "home-only app still placeable")
    tap("Camera", 3)
    expect(find("Camera"), "home-only app on home")

def s_clock():
    hold((405, 1390)); tap("時計ウィジェットを置く", 4)
    expect(find("時刻の形"), "clock panel on home")
    tap("アナログ"); shot("clock-panel"); tap("保存", 3); shot("clock-analog")
    hold((540, 560)); tap("カスタマイズ", 3)
    tap("漢字"); tap("時刻"); tap("12時間"); shot("clock-kanji-panel"); tap("保存", 3); shot("clock-kanji")

def s_resize():
    before = clocks()[0]
    hold((540, 560))
    expect(find("完了"), "resize frame on clock"); shot("resize-frame")
    l, t, r, b = before
    cell = (b - t) // 2
    drag(r - 40, b - 12, r - 40, b - 12 - cell)
    after = clocks()[0]
    shot("resize-smaller")
    expect(after[3] - after[1] < b - t, f"clock got shorter: {before} -> {after}")
    drag(r - 40, after[3] - 12, r - 40, after[3] - 12 + cell)
    again = clocks()[0]
    expect(again[3] - again[1] == b - t, f"clock restored: {before} -> {again}")
    tap("完了")
    expect(not find("完了"), "frame closed")

def s_widget_frame():
    w = bounds(lambda n: "deskclock:id" in (n.get("resource-id") or ""))
    expect(w, "clock app widget on screen")
    l, t, r, b = w[0]
    hold(((l + r) // 2, (t + b) // 2))
    expect(find("完了"), "resize frame on app widget"); shot("widget-frame")

def s_grid_edit():
    hold((945, 1750)); tap("グリッドとアイコンの大きさを調整", 3); shot("grid-edit")
    tap("列を増やす"); tap("行を増やす"); shot("grid-5x7")
    tap("取り消し", 3)
    tap("設定", 3); expect(find("列 4 × 行 6"), "cancel restores grid")
    tap("グリッドとアイコンの大きさ", 4)
    tap("列を増やす"); tap("決定", 3); shot("grid-applied")
    tap("設定", 3); expect(find("列 5 × 行 6"), "grid applied")

def s_grid():
    tap("設定", 3); sh("input swipe 540 1900 540 500 300"); time.sleep(2); shot("settings-look")

def drawer_names():
    ys = []
    for n in nodes():
        d = n.get("content-desc") or ""
        if d.endswith(" を移動"):
            ys.append((int(re.findall(r"\d+", n.get("bounds"))[1]), d[:-4]))
    return [name for _, name in sorted(ys)]

def s_sort():
    tap("アプリ", 3); tap("並び替え")
    before = drawer_names()
    expect(len(before) > 4, f"sort list: {before}")
    a = find(before[0] + " を移動"); b = find(before[3] + " を移動")
    sh(f"input swipe {a[0]} {a[1]} {b[0]} {b[1]} 1200"); time.sleep(2)
    after = drawer_names(); shot("sorting")
    expect(after[3] == before[0] and after[0] == before[1], f"moved: {before} -> {after}")
    tap("完了")
    ys = [find(n) for n in after[:4]]
    expect(all(ys) and [p[1] for p in ys] == sorted(p[1] for p in ys), f"drawer keeps order: {after[:4]} {ys}")
    shot("sorted-drawer")
    tap("並び替え"); expect(drawer_names() == after, "order saved")
    tap("名前順に戻す"); tap("戻す")
    expect(drawer_names() == before, "back to name order")

def s_line_icon():
    hold(find("設定")); tap("アイコンを変更", 3)
    tap("線だけ"); tap("色 4"); shot("line-red-picker")
    tap("電話", 3); shot("line-red-home")
    hold(find("設定")); tap("アイコンを変更", 3)
    tap("色 2"); shot("line-black-picker")

def s_fine_grid():
    hold((945, 1750)); tap("グリッドとアイコンの大きさを調整", 3)
    for n in (0, 1):
        l, t, r, b = seekbars()[n]
        drag(l + 40, (t + b) // 2, r - 2, (t + b) // 2)
    shot("grid-max"); tap("決定", 3); shot("home-fine")
    tap("設定", 3); expect(find("列 12 × 行 24"), "max grid applied")
    home(); hold((540, 1900)); tap("アプリを置く"); tap("Contacts", 3); shot("fine-placed")
    expect(find("Contacts"), "app placed on fine grid")

try:
    sh("settings put system screen_off_timeout 1800000")
    adb("install", "-r", "build/yohaku.apk")
    sh("cmd package set-home-activity app.yohaku.launcher/.MainActivity")
    adb("logcat", "-c")
    home(); time.sleep(10); home()
    for name, fn in [("home", s_home), ("place app", s_place), ("folder", s_folder), ("drag", s_drag),
                     ("drawer", s_drawer), ("hide app", s_hide), ("item menu", s_icon),
                     ("widget", s_widget), ("home only", s_home_only), ("clock", s_clock),
                     ("resize", s_resize), ("widget frame", s_widget_frame),
                     ("grid edit", s_grid_edit), ("PIN", s_settings), ("settings", s_grid),
                     ("sort", s_sort), ("line icon color", s_line_icon),
                     ("fine grid", s_fine_grid)]:
        step(name, fn)
finally:
    crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    result = "\n".join(log) + "\n\n--- crash log ---\n" + crash[-6000:]
    open("shots/result.txt", "w").write(result)
    print(result)

sys.exit(1 if "FATAL" in crash or any(l.startswith("FAIL") for l in log) else 0)
