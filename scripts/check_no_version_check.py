#!/usr/bin/env python3
"""检查：业务代码不得出现 Build.VERSION.SDK_INT 分支（契约 §10）

例外只有 :core:capability 一处（能力检测收口点）。
STANDARD §12.2 / CONTRACT §10 要求「业务层禁止写版本判断」，
所以这条检查是硬门禁，不是建议。
"""
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
CAPABILITY_DIR = os.path.abspath(os.path.join(ROOT, "core", "capability"))

SCAN_ROOTS = [
    os.path.join(ROOT, "app", "src", "main"),
    os.path.join(ROOT, "feature"),
    os.path.join(ROOT, "widget"),
    os.path.join(ROOT, "core"),
]

PATTERN = re.compile(r"Build\.VERSION\.SDK_INT|(?i:\bsdk_?int\s*(?:>=|>|<=|<|==)\s*\d+)|VERSION_CODES\.")

hits = []
for base in SCAN_ROOTS:
    if not os.path.isdir(base):
        continue
    for root, dirs, files in os.walk(base):
        abs_root = os.path.abspath(root)
        # 跳过构建产物、测试目录和唯一允许的 :core:capability
        dirs[:] = [
            d for d in dirs
            if d not in ("build", "test", "androidTest")
            and os.path.abspath(os.path.join(abs_root, d)) != CAPABILITY_DIR
        ]
        if abs_root == CAPABILITY_DIR or abs_root.startswith(CAPABILITY_DIR + os.sep):
            continue
        for f in files:
            if not f.endswith(".kt"):
                continue
            path = os.path.join(root, f)
            with open(path, encoding="utf-8") as fh:
                for i, line in enumerate(fh, 1):
                    if PATTERN.search(line):
                        rel = os.path.relpath(path, ROOT)
                        hits.append(f"{rel}:{i}: {line.strip()}")

if hits:
    print("FAIL: 业务代码里出现了版本判断（契约 §10 禁止）：")
    for h in hits:
        print("  " + h)
    sys.exit(1)

print("PASS: 全模块业务代码（app / feature / widget / core）无版本判断，能力检测已收口到 :core:capability")
