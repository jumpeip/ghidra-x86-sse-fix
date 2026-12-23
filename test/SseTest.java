// Every corrected instruction, memory and register form: does its p-code, or the decompiled function, read the
// destination register (XMM0 or MM0)? The two controls really do.
import java.util.HexFormat;
import ghidra.app.decompiler.*;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.address.AddressSet;
import ghidra.program.model.lang.Register;
import ghidra.program.model.listing.*;
import ghidra.program.model.pcode.*;

public class SseTest extends GhidraScript {
	static final String[] SSE = { "LDDQU F20FF0 m", "MOVNTDQA 660F382A m", "PABSB 660F381C", "PABSW 660F381D",
		"PABSD 660F381E", "SQRTPS 0F51", "SQRTPD 660F51", "RCPPS 0F53", "RSQRTPS 0F52", "ROUNDPS 660F3A08 i",
		"ROUNDPD 660F3A09 i", "PSHUFLW F20F70 i", "PSHUFHW F30F70 i", "PMOVSXBW 660F3820", "PMOVSXBD 660F3821",
		"PMOVSXBQ 660F3822", "PMOVSXWD 660F3823", "PMOVSXWQ 660F3824", "PMOVSXDQ 660F3825", "PMOVZXBW 660F3830",
		"PMOVZXBD 660F3831", "PMOVZXBQ 660F3832", "PMOVZXWD 660F3833", "PMOVZXWQ 660F3834", "PMOVZXDQ 660F3835",
		"PSHUFB 660F3800 c", "PADDB 660FFC c" };
	static final String[] MMX = { "PABSB 0F381C", "PABSW 0F381D", "PABSD 0F381E", "PSHUFW 0F70 i" };

	int addr, wrong;

	@Override
	public void run() throws Exception {
		DecompInterface d = new DecompInterface();
		d.openProgram(currentProgram);
		for (String s : SSE) test(d, s, "XMM0", "660F7F02C3");
		for (String s : MMX) test(d, s, "MM0", "0F7F02C3");
		println("RESULT " + currentProgram.getLanguageID() + ": " + wrong + " wrong of " + addr / 32);
	}

	void test(DecompInterface d, String spec, String dest, String rest) throws Exception {
		String[] p = spec.split(" ");
		String kind = p.length > 2 ? p[2] : "";
		for (String modrm : kind.equals("m") ? new String[] { "01" } : new String[] { "01", "C1" }) {
			byte[] b = HexFormat.of().parseHex(p[1] + modrm + (kind.equals("i") ? "1B" : "") + rest);
			var a = toAddr(addr);
			addr += 32;
			currentProgram.getMemory().setBytes(a, b);
			disassemble(a);
			Function f = createFunction(a, p[0] + "_" + addr);
			Instruction ins = getInstructionAt(a);
			if (ins == null || !ins.getMnemonicString().equals(p[0])) throw new Exception(spec + " decoded as " + ins);
			Register r = currentProgram.getRegister(dest);
			boolean reads = false;
			for (PcodeOp op : ins.getPcode())
				for (Varnode v : op.getInputs())
					reads |= v.isRegister() && new AddressSet(v.getAddress(),
						v.getAddress().add(v.getSize() - 1)).intersects(r.getAddress(), r.getAddress().add(r.getMinimumByteSize() - 1));
			boolean shown = false;
			var ops = d.decompileFunction(f, 30, monitor).getHighFunction().getPcodeOps();
			while (ops.hasNext())
				for (Varnode v : ops.next().getInputs())
					shown |= v.isInput() && v.isRegister() && v.getAddress().equals(r.getAddress());
			boolean ok = (reads && shown) == kind.equals("c") && reads == shown;
			if (!ok) wrong++;
			println((ok ? "ok     " : "WRONG  ") + ins + "   reads " + dest + ": " + reads + ", shown as input: " + shown);
		}
	}
}
