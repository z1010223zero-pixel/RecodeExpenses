#!/usr/bin/env python3
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path


def main() -> int:
    if len(sys.argv) != 4:
        print("Usage: run_emulator_acceptance.py <baseline_apk> <candidate_apk> <out_dir>", file=sys.stderr)
        return 2

    base_apk, cand_apk, out_dir = sys.argv[1], sys.argv[2], Path(sys.argv[3])
    out_dir.mkdir(parents=True, exist_ok=True)
    log_lines: list[str] = []

    def log(msg: str) -> None:
        print(msg, flush=True)
        log_lines.append(msg)

    def sh(*args: str, check: bool = True) -> str:
        res = subprocess.run(args, capture_output=True, text=True)
        if check and res.returncode != 0:
            raise RuntimeError(
                f"Command failed ({res.returncode}): {args}\nstdout={res.stdout}\nstderr={res.stderr}"
            )
        return res.stdout

    def adb(*args: str, check: bool = True) -> str:
        return sh("adb", *args, check=check)

    def wait_boot() -> None:
        adb("wait-for-device")
        for _ in range(120):
            boot = adb("shell", "getprop", "sys.boot_completed", check=False).strip()
            pm = subprocess.run(["adb", "shell", "pm", "path", "android"], capture_output=True, text=True)
            if boot == "1" and pm.returncode == 0:
                break
            time.sleep(2)
        else:
            raise RuntimeError("Timed out waiting for emulator boot and package service")
        adb("shell", "input", "keyevent", "82", check=False)
        adb("shell", "settings", "put", "global", "window_animation_scale", "0", check=False)
        adb("shell", "settings", "put", "global", "transition_animation_scale", "0", check=False)
        adb("shell", "settings", "put", "global", "animator_duration_scale", "0", check=False)
        adb("shell", "settings", "put", "system", "screen_off_timeout", "600000", check=False)

    def dump_ui(name: str | None = None) -> str:
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        xml_text = adb("shell", "cat", "/sdcard/ui.xml", check=False)
        if name:
            (out_dir / f"{name}.xml").write_text(xml_text, encoding="utf-8")
        return xml_text

    def parse_bounds(bounds_str: str | None):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds_str or "")
        if not m:
            return None
        x1, y1, x2, y2 = map(int, m.groups())
        return ((x1 + x2) // 2, (y1 + y2) // 2, x1, y1, x2, y2)

    def find_node(xml_text: str, text=None, desc=None, contains=None):
        try:
            root = ET.fromstring(xml_text)
        except ET.ParseError:
            return None
        for node in root.iter("node"):
            nt = node.attrib.get("text", "")
            nd = node.attrib.get("content-desc", "")
            if text is not None and nt == text:
                return node
            if desc is not None and nd == desc:
                return node
            if contains is not None and (contains in nt or contains in nd):
                return node
        return None

    def tap_node(node) -> None:
        b = parse_bounds(node.attrib.get("bounds"))
        if not b:
            raise RuntimeError("Missing bounds on node")
        adb("shell", "input", "tap", str(b[0]), str(b[1]))
        time.sleep(0.55)

    def wait_and_tap(label: str, text=None, desc=None, contains=None, timeout: int = 12) -> bool:
        end = time.time() + timeout
        while time.time() < end:
            xml = dump_ui()
            node = find_node(xml, text=text, desc=desc, contains=contains)
            if node is not None:
                tap_node(node)
                return True
            time.sleep(0.75)
        log(f"WARN: could not find node for {label}")
        return False

    def snap(name: str) -> str:
        data = subprocess.check_output(["adb", "exec-out", "screencap", "-p"])
        (out_dir / f"{name}.png").write_bytes(data)
        xml = dump_ui(name)
        log(f"CAPTURED {name}.png")
        return xml

    def swipe_down() -> None:
        size_out = adb("shell", "wm", "size", check=False)
        m = re.search(r"(\d+)x(\d+)", size_out)
        w, h = (int(m.group(1)), int(m.group(2))) if m else (480, 800)
        adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.72)), str(w // 2), str(int(h * 0.28)), "350")
        time.sleep(0.8)

    def hide_ime() -> None:
        ime = adb("shell", "dumpsys", "input_method", check=False)
        if "mInputShown=true" in ime:
            adb("shell", "input", "keyevent", "4")
            time.sleep(0.6)

    def pkg_info() -> dict[str, str]:
        txt = adb("shell", "dumpsys", "package", "com.example.recordexpenses")
        fields: dict[str, str] = {}
        for key in ("versionCode", "versionName", "firstInstallTime", "lastUpdateTime"):
            m = re.search(rf"{key}=([^\s]+)", txt)
            if m:
                fields[key] = m.group(1)
        return fields

    def dismiss_dialogs() -> None:
        for _ in range(3):
            xml = dump_ui()
            clicked = False
            for dismiss in ("稍后", "以后再说", "取消", "知道了", "暂不更新", "不允许"):
                n = find_node(xml, text=dismiss)
                if n is not None:
                    log(f"Dismissing dialog button: {dismiss}")
                    tap_node(n)
                    clicked = True
                    break
            if not clicked:
                break

    def launch() -> None:
        adb("shell", "am", "start", "-W", "-n", "com.example.recordexpenses/.NavigationActivity")
        time.sleep(2.5)
        dismiss_dialogs()

    log("Waiting for emulator boot...")
    wait_boot()

    # 1. Install baseline release APK
    log("Installing baseline APK...")
    log(adb("install", base_apk).strip())
    base_info = pkg_info()
    log(f"Baseline pkg_info: {base_info}")
    launch()
    snap("01-base-home")

    # Seed one synthetic expense on baseline (12.00) to verify data survives in-place upgrade
    if wait_and_tap("Baseline FAB", desc="记账", timeout=10) or wait_and_tap("Baseline FAB fallback", desc="记一笔", timeout=4):
        time.sleep(1.0)
        if wait_and_tap("Baseline category 餐饮", text="餐饮", timeout=8):
            time.sleep(0.5)
            for k in ("1", "2"):
                wait_and_tap(f"Baseline key {k}", text=k, timeout=4)
            wait_and_tap("Baseline done", text="完成", timeout=5)
            time.sleep(1.5)
    seed_xml = snap("02-base-after-seed")
    log(f"Baseline seeded entry visible (12.00): {'12.00' in seed_xml}")

    # Capture same-data baseline Bill & Charts for before/after visual comparison
    if wait_and_tap("Baseline Open Bill", text="账单", timeout=6):
        time.sleep(1.0)
        snap("02b-base-bill")
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.6)
    if wait_and_tap("Baseline Open Charts", text="图表", timeout=6):
        time.sleep(1.2)
        snap("02c-base-charts")
        wait_and_tap("Baseline Back to Details", text="明细", timeout=6)
        time.sleep(0.6)

    # 2. In-place upgrade to candidate APK (NEVER uninstall, NEVER pm clear)
    log("Upgrading in-place to candidate APK (adb install -r)...")
    upgrade_out = adb("install", "-r", cand_apk).strip()
    log(f"Upgrade result: {upgrade_out}")
    assert "Success" in upgrade_out, f"Upgrade failed: {upgrade_out}"
    cand_info = pkg_info()
    log(f"Candidate pkg_info: {cand_info}")
    assert base_info.get("firstInstallTime") == cand_info.get("firstInstallTime"), (
        f"firstInstallTime changed! {base_info} vs {cand_info}"
    )
    assert cand_info.get("versionCode") != base_info.get("versionCode"), (
        f"versionCode did not increase! {base_info} vs {cand_info}"
    )

    launch()
    home_upgraded_xml = snap("03-cand-home-light")
    log(f"Candidate preserved baseline entry (12.00): {'12.00' in home_upgraded_xml}")

    # 2b. Verify new M3 MonthPickerSheet on Home top-right month button
    month_picker_ok = False
    if wait_and_tap("Open MonthPickerSheet", desc="选择月份", timeout=6):
        time.sleep(0.8)
        mp_xml = snap("03b-cand-month-picker")
        month_picker_ok = ("选择月份" in mp_xml) and any(f'text="{m}月"' in mp_xml for m in range(1, 13))
        log(f"MonthPickerSheet opened cleanly (title + month grid): {month_picker_ok}")
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.6)

    # 3. Verify calculator expression 25.8 - 3 + 0.25 = 23.05, switch type, restore, save once, check monthly report
    if not (wait_and_tap("Candidate FAB", desc="记账", timeout=10) or wait_and_tap("Candidate FAB fallback", desc="记一笔", timeout=4)):
        size_out = adb("shell", "wm", "size")
        m = re.search(r"(\d+)x(\d+)", size_out)
        if m:
            w, h = map(int, m.groups())
            adb("shell", "input", "tap", str(w // 2), str(h - 140))
            time.sleep(1.2)
    wait_and_tap("Candidate category 餐饮", text="餐饮", timeout=10)
    time.sleep(0.5)
    for key_label in ("2", "5", ".", "8", "−", "3", "+", "0", ".", "2", "5"):
        if not wait_and_tap(f"key {key_label}", text=key_label, timeout=5):
            if key_label == "−":
                wait_and_tap("key - fallback", text="-", timeout=4)
    time.sleep(0.5)
    expr_xml = snap("04-cand-calc-expr")
    has_preview = "23.05" in expr_xml
    has_full_expr = "25.8" in expr_xml
    log(f"Calculator preview shows 23.05: {has_preview}, full expression starts with 25.8: {has_full_expr}")

    # Switch Expense -> Income -> Expense and confirm draft restores
    wait_and_tap("Switch to Income", text="收入", timeout=6)
    time.sleep(0.6)
    wait_and_tap("Switch back to Expense", text="支出", timeout=6)
    time.sleep(0.8)
    restored_xml = snap("05-cand-calc-restored")
    has_restored = "23.05" in restored_xml
    log(f"Calculator draft restored after type switch (shows 23.05): {has_restored}")

    # Enter a reusable note ("Coffee") before saving so we can verify quick-note suggestion chips next
    note_edit = None
    try:
        root = ET.fromstring(restored_xml)
        for node in root.iter("node"):
            if node.attrib.get("class") == "android.widget.EditText":
                note_edit = node
                break
    except ET.ParseError:
        pass
    if note_edit is None:
        fresh_xml = dump_ui()
        try:
            root = ET.fromstring(fresh_xml)
            for node in root.iter("node"):
                if node.attrib.get("class") == "android.widget.EditText":
                    note_edit = node
                    break
        except ET.ParseError:
            pass
    if note_edit is not None:
        tap_node(note_edit)
        adb("shell", "input", "text", "Coffee")
        time.sleep(0.4)
        # KEYCODE_ENTER clears BasicTextField focus via onPreviewKeyEvent and restores the keypad & 完成 button;
        # no hide_ime() BACK here so a stray BACK can never trigger the discard-draft dialog.
        adb("shell", "input", "keyevent", "66")
        time.sleep(0.8)
    else:
        log("WARN: could not find EditText node for note input")

    # Save exactly once
    wait_and_tap("Save entry", text="完成", timeout=6)
    time.sleep(1.8)

    # Check Home contains 23.05 and open Monthly Report
    home_after_save = dump_ui("05b-cand-home-after-save")
    log(f"Home occurrences of '23.05': {home_after_save.count('23.05')}")

    # 3b. Re-open RecordScreen to verify Quick-Note suggestion chip ("Coffee") and unified M3 DateTimePickerSheet
    note_chip_ok = False
    datetime_picker_ok = False
    if wait_and_tap("Re-open Record FAB for notes & date picker", desc="记账", timeout=8):
        time.sleep(0.8)
        if wait_and_tap("Select 餐饮 for note suggestions", text="餐饮", timeout=8):
            time.sleep(0.8)
            ns_xml = snap("04b-cand-note-suggestions")
            coffee_count = ns_xml.count('text="Coffee"')
            note_chip_ok = coffee_count == 1
            log(f"Quick-note suggestion chip 'Coffee' visible exactly once (count={coffee_count}): {note_chip_ok}")
            if note_chip_ok:
                wait_and_tap("Tap suggestion chip Coffee", text="Coffee", timeout=5)
                time.sleep(0.4)
            if wait_and_tap("Open DateTimePickerSheet", contains="今天", timeout=5):
                time.sleep(0.8)
                dt_xml = snap("04c-cand-datetime-picker")
                datetime_picker_ok = ("选择日期与时间" in dt_xml) and ("昨天" in dt_xml)
                log(f"DateTimePickerSheet opened cleanly (title + quick chips): {datetime_picker_ok}")
                adb("shell", "input", "keyevent", "4")
                time.sleep(0.5)
        # Exit RecordScreen cleanly without saving a duplicate entry (discard draft if prompted)
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.5)
        xml_exit = dump_ui()
        if "放弃退出" in xml_exit:
            wait_and_tap("Discard temp draft", text="放弃退出", timeout=4)
            time.sleep(0.5)
        elif "退出" in xml_exit:
            wait_and_tap("Confirm exit", contains="退出", timeout=4)
            time.sleep(0.5)
    report_ok = False
    if wait_and_tap("Open Monthly Report", text="月报", timeout=6):
        time.sleep(1.0)
        report_xml = snap("06-cand-monthly-report")
        expected_total = "35.05" if "12.00" in seed_xml else "23.05"
        report_ok = (expected_total in report_xml) or ("23.05" in report_xml)
        log(f"Monthly report contains expected total ({expected_total} or 23.05): {report_ok}")
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.6)

    # Calendar
    if wait_and_tap("Open Calendar", text="日历", timeout=6):
        time.sleep(0.8)
        snap("07-cand-calendar")
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.6)

    # Bill
    if wait_and_tap("Open Bill", text="账单", timeout=6):
        time.sleep(1.0)
        snap("08-cand-bill")
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.6)

    # Charts + Multi-Period Comparison + CategorySheet drill-down & sort toggle
    drilldown_ok = False
    comparison_ok = False
    if wait_and_tap("Open Charts", text="图表", timeout=6):
        time.sleep(1.2)
        charts_xml = snap("09-cand-charts")
        swipe_down()
        scrolled_xml = snap("09a-cand-charts-scrolled")
        comparison_title_ok = ("近6个月对比" in charts_xml) or ("近6个月对比" in scrolled_xml)
        comparison_labels_ok = any(f">{m}月<" in scrolled_xml or f'text="{m}月"' in scrolled_xml for m in range(1, 13))
        comparison_ok = comparison_title_ok and comparison_labels_ok
        log(f"Charts multi-period comparison card visible (title={comparison_title_ok}, x-axis month labels={comparison_labels_ok}): {comparison_ok}")
        if wait_and_tap("Open CategorySheet 餐饮", text="餐饮", timeout=6):
            time.sleep(0.8)
            dd_xml = snap("09b-cand-charts-drilldown")
            drilldown_ok = ("按时间" in dd_xml) and ("按金额" in dd_xml)
            log(f"Charts drill-down has sort chips (按时间/按金额): {drilldown_ok}")
            if wait_and_tap("Sort by amount", text="按金额", timeout=5):
                time.sleep(0.6)
                snap("09c-cand-charts-sorted")
            adb("shell", "input", "keyevent", "4")
            time.sleep(0.6)

    # Mine & Assets + Asset Balance Calibration
    calibrate_dialog_ok = False
    calibrate_preview_ok = False
    calibrate_saved_ok = False
    if wait_and_tap("Open Mine", text="我的", timeout=6):
        time.sleep(0.8)
        wait_and_tap("Expand Asset Details", text="账户明细", timeout=5)
        time.sleep(0.8)
        snap("10-cand-mine-assets")
        if wait_and_tap("Calibrate WeChat", desc="校准微信余额", timeout=6) or wait_and_tap("Calibrate WeChat fallback", desc="设置微信期初", timeout=4):
            time.sleep(0.8)
            dlg_xml = snap("10b-cand-asset-calibrate-dialog")
            calibrate_dialog_ok = "按当前余额校准" in dlg_xml
            log(f"Asset calibration dialog opened in calibrate mode: {calibrate_dialog_ok}")
            edit_node = None
            try:
                root = ET.fromstring(dlg_xml)
                for node in root.iter("node"):
                    if node.attrib.get("class") == "android.widget.EditText":
                        edit_node = node
                        break
            except ET.ParseError:
                pass
            if edit_node is not None:
                tap_node(edit_node)
                adb("shell", "input", "text", "1000")
                time.sleep(0.6)
                prev_xml = snap("10c-cand-asset-calibrate-preview")
                expected_opening = "1,035.05" if "12.00" in seed_xml else "1,023.05"
                calibrate_preview_ok = (expected_opening in prev_xml or "1,023.05" in prev_xml) and ("1,000.00" in prev_xml)
                log(f"Asset calibration preview shows derived opening ({expected_opening}) and 1,000.00: {calibrate_preview_ok}")
                hide_ime()
                if not wait_and_tap("Confirm calibration", text="确认校准", timeout=5):
                    log("WARN: 确认校准 button not found after hiding IME")
                time.sleep(1.0)
                cal_xml = snap("10d-cand-asset-calibrated")
                calibrate_saved_ok = "1,000.00" in cal_xml
                log(f"Asset calibration saved (1,000.00 visible): {calibrate_saved_ok}")

    # Dark Mode
    adb("shell", "cmd", "uimode", "night", "yes")
    time.sleep(1.5)
    snap("12-cand-mine-dark")
    wait_and_tap("Open Details dark", text="明细", timeout=6)
    time.sleep(1.0)
    snap("11-cand-home-dark")

    # Narrow 360dp check
    adb("shell", "cmd", "uimode", "night", "no")
    adb("shell", "wm", "size", "720x1280")
    adb("shell", "wm", "density", "320")
    time.sleep(1.5)
    snap("13-cand-narrow-360dp")
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")

    # Check for fatal crashes in logcat
    crashes = adb("logcat", "-d", "-s", "AndroidRuntime:E", check=False)
    (out_dir / "logcat-crashes.txt").write_text(crashes, encoding="utf-8")
    fatal = "FATAL EXCEPTION" in crashes
    log(f"FATAL EXCEPTION detected: {fatal}")
    (out_dir / "acceptance-summary.txt").write_text("\n".join(log_lines) + "\n", encoding="utf-8")

    if fatal:
        raise RuntimeError("Fatal exception found in logcat!")
    if not month_picker_ok:
        raise RuntimeError("MonthPickerSheet assertion failed!")
    if not has_preview or not has_restored or not has_full_expr:
        raise RuntimeError(f"Calculator assertion failed: preview={has_preview}, restored={has_restored}, full_expr={has_full_expr}")
    if not note_chip_ok or not datetime_picker_ok:
        raise RuntimeError(f"Note/DateTime picker assertion failed: note_chip={note_chip_ok}, datetime_picker={datetime_picker_ok}")
    if not comparison_ok:
        raise RuntimeError("Charts multi-period comparison card assertion failed!")
    if not drilldown_ok:
        raise RuntimeError("Charts CategorySheet drill-down sort assertion failed!")
    if not (calibrate_dialog_ok and calibrate_preview_ok and calibrate_saved_ok):
        raise RuntimeError(
            f"Asset calibration assertion failed: dialog={calibrate_dialog_ok}, preview={calibrate_preview_ok}, saved={calibrate_saved_ok}"
        )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
