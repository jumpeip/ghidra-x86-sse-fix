"""Corrects SSE/MMX instructions in Ghidra's x86 definition that read the register they only write
(https://github.com/NationalSecurityAgency/ghidra/issues/10589), which shows up as a false in_XMM input.

usage: python patch_sse.py <ghidra folder> [--apply]      without --apply it only lists the changes
       python patch_sse.py <ghidra folder> --restore
--apply keeps the original files next to the changed ones as *.orig and recompiles x86.sla and x86-64.sla.
Close Ghidra first.
"""
import os, re, shutil, subprocess, sys

NAMES = ("LDDQU MOVNTDQA PABSB PABSW PABSD SQRTPS SQRTPD RCPPS RSQRTPS ROUNDPS ROUNDPD PSHUFW PSHUFLW PSHUFHW "
         "PMOVSXBW PMOVSXBD PMOVSXBQ PMOVSXWD PMOVSXWQ PMOVSXDQ PMOVZXBW PMOVZXBD PMOVZXBQ PMOVZXWD PMOVZXWQ PMOVZXDQ").split()
RULE = re.compile(r"^(:(%s)\s.*\{\s*(\w+)\s*=\s*\w+\()\3\s*,\s*(.*)$" % "|".join(NAMES))
FILES = ("ia.sinc", "x86.sla", "x86-64.sla")


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    root, mode = os.path.abspath(sys.argv[1]), sys.argv[2] if len(sys.argv) > 2 else ""
    folder = os.path.join(root, "Ghidra", "Processors", "x86", "data", "languages")
    path = {f: os.path.join(folder, f) for f in FILES}
    if mode not in ("", "--apply", "--restore"):
        sys.exit(__doc__)
    if not os.path.exists(path["ia.sinc"]):
        sys.exit("no Ghidra installation: " + root)
    if mode == "--restore":
        if not all(os.path.exists(p + ".orig") for p in path.values()):
            sys.exit("nothing to restore, no *.orig files in " + folder)
        for p in path.values():
            shutil.copy2(p + ".orig", p)
        print("restored")
        return
    with open(path["ia.sinc"], encoding="utf-8", newline="") as f:
        lines = f.read().split("\n")
    changed = {}
    for i, line in enumerate(lines):
        m = RULE.match(line)
        if m:
            lines[i] = m[1] + m[4]
            changed[m[2]] = changed.get(m[2], 0) + 1
    print(sum(changed.values()), "definitions of", len(changed), "instructions:", " ".join(changed))
    missing = [n for n in NAMES if n not in changed]
    if missing:
        print("not found or already correct:", " ".join(missing))
    if mode != "--apply" or not changed:
        return
    for p in path.values():
        if not os.path.exists(p + ".orig"):
            shutil.copy2(p, p + ".orig")
    with open(path["ia.sinc"], "w", encoding="utf-8", newline="") as f:
        f.write("\n".join(lines))
    sleigh = os.path.join(root, "support", "sleigh.bat" if os.name == "nt" else "sleigh")
    for name in ("x86", "x86-64"):
        r = subprocess.run([sleigh, os.path.join(folder, name + ".slaspec"), path[name + ".sla"]],
                           capture_output=True, text=True, stdin=subprocess.DEVNULL)
        print(name, "compiled" if r.returncode == 0 else "FAILED: " + r.stdout[-800:] + r.stderr[-800:])
        if r.returncode:
            for p in path.values():
                shutil.copy2(p + ".orig", p)
            sys.exit("nothing changed, originals restored")


main()
