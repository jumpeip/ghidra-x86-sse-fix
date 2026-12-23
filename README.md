# ghidra-x86-sse-fix

Removes false `in_XMM` inputs from Ghidra's decompiler output for x86 and x64 programs.

```c
auVar1 = lddqu(in_XMM0,*param_1);     // before
auVar1 = lddqu(*param_1);             // after
```

Ghidra defines 26 SSE and MMX instructions as if they read the register they only write. When a function loads a register
this way first, the register looks like an input of the function. Reported as
[ghidra#10589](https://github.com/NationalSecurityAgency/ghidra/issues/10589); once that is fixed in Ghidra, this patch is
not needed.

Corrected: `LDDQU`, `MOVNTDQA`, `PABSB/W/D`, `SQRTPS/PD`, `RCPPS`, `RSQRTPS`, `ROUNDPS/PD`, `PSHUFW/LW/HW`,
`PMOVSXBW/BD/BQ/WD/WQ/DQ`, `PMOVZXBW/BD/BQ/WD/WQ/DQ`.

## Use

Download `FixX86SseInputs.java` from [Releases](https://github.com/jumpeip/ghidra-x86-sse-fix/releases) into a script folder of
Ghidra (by default `ghidra_scripts` in your home folder). Open any program, then run it from the Script Manager, category
Processor:

- **Preview** lists what would change
- **Apply** changes it
- **Restore** puts the original files back

Restart Ghidra after Apply or Restore.

This changes your Ghidra installation, not the open program: `ia.sinc`, `x86.sla` and `x86-64.sla` in
`Ghidra/Processors/x86/data/languages`. Ghidra needs write access to that folder. The originals are kept there as `*.orig`.
If the corrected definitions do not compile, nothing is changed.

`patch_sse.py` does the same from the command line (Python 3, with Ghidra closed):

```
python patch_sse.py <ghidra folder>              lists what would change
python patch_sse.py <ghidra folder> --apply      changes it
python patch_sse.py <ghidra folder> --restore    puts the original files back
```

Programs that are already analyzed do not need a new analysis. Variables you renamed or retyped keep their name and type.
A new Ghidra version needs the patch again.

## Limits

- Tested with Ghidra 12.2 on Windows, headless only.
- An `in_XMM` that remains can be correct: `PSHUFB`, `PADDB` and many others do read their destination. Other causes, such as
  a wrong calling convention, are not covered.

## Test

`bash test/run.sh <ghidra folder>` (Git Bash) checks every corrected instruction, memory and register form, in 32 and 64 bit:
the p-code and the decompiled function must not read the destination, and two control instructions must. Ghidra 12.2 has 56 of
60 cases wrong in each mode, and none after the patch.

## License

[Apache License 2.0](LICENSE)
