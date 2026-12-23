# usage: run.sh <ghidra folder>   tests all instructions in 32 and 64 bit (Git Bash; own profile and project in test/work)
T=$(cd "$(dirname "$0")" && pwd); G=$(cd "$1" && pwd) || exit 1
one() {
  R=$T/work/run/$$.$1; mkdir -p $R/a/Roaming $R/a/Local $R/t $R/p $R/s; cp $T/SseTest.java $R/s; W=$(cygpath -wa $R)
  head -c 4096 /dev/zero > $R/zero.bin
  APPDATA="$W\\a\\Roaming" LOCALAPPDATA="$W\\a\\Local" TMP="$W\\t" TEMP="$W\\t" GHIDRA_HEADLESS_MAXMEM=1G timeout 100 \
    "$G/support/analyzeHeadless.bat" "$W\\p" x -import "$W\\zero.bin" -processor $2 -cspec windows -loader BinaryLoader \
    -noanalysis -scriptPath "$W\\s" -postScript SseTest.java > $R/log.txt 2>&1
  grep -E "WRONG|RESULT|xception|error:" $R/log.txt | sed 's/.*SseTest.java> //; s/ (GhidraScript).*//'
}
one 32 x86:LE:32:default & one 64 x86:LE:64:default & wait
