// Removes false in_XMM inputs from the decompiler output of x86 and x64 programs: corrects 26 SSE and MMX
// instructions that Ghidra defines as reading the register they only write (ghidra issue 10589).
//
// Changes the Ghidra installation (ia.sinc, x86.sla, x86-64.sla), not the open program. The originals are kept as
// *.orig, and "Restore" puts them back. Restart Ghidra afterwards.
//@category Processor

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import java.util.regex.*;

import ghidra.app.script.GhidraScript;
import ghidra.framework.Application;
import ghidra.pcodeCPort.slgh_compile.SleighCompileLauncher;
import ghidra.pcodeCPort.slgh_compile.SleighCompileOptions;
import utilities.util.FileUtilities;

public class FixX86SseInputs extends GhidraScript {

	private static final String NAMES = "LDDQU MOVNTDQA PABSB PABSW PABSD SQRTPS SQRTPD RCPPS RSQRTPS ROUNDPS " +
		"ROUNDPD PSHUFW PSHUFLW PSHUFHW PMOVSXBW PMOVSXBD PMOVSXBQ PMOVSXWD PMOVSXWQ PMOVSXDQ PMOVZXBW PMOVZXBD " +
		"PMOVZXBQ PMOVZXWD PMOVZXWQ PMOVZXDQ";
	// :NAME ... { dest = op(dest, rest     ->     :NAME ... { dest = op(rest
	private static final Pattern RULE = Pattern.compile(
		"^(:(" + NAMES.replace(' ', '|') + ")[ \\t][^\\r\\n]*\\{[ \\t]*(\\w+)[ \\t]*=[ \\t]*\\w+\\()\\3[ \\t]*,[ \\t]*",
		Pattern.MULTILINE);
	private static final List<String> FILES = List.of("ia.sinc", "x86.sla", "x86-64.sla");

	@Override
	protected void run() throws Exception {
		Path dir = Application.getModuleDataFile("x86", "languages/ia.sinc").getFile(false).toPath().getParent();
		String[] args = getScriptArgs();
		String mode = args.length > 0 ? args[0]
				: askChoice("Fix false in_XMM inputs", "Mode", List.of("Preview", "Apply", "Restore"), "Preview");
		println("Ghidra's x86 definitions: " + dir);
		switch (mode) {
			case "Preview" -> fix(dir, false);
			case "Apply" -> fix(dir, true);
			case "Restore" -> restore(dir);
			default -> printerr("unknown mode " + mode);
		}
	}

	private void fix(Path dir, boolean apply) throws Exception {
		String text = Files.readString(dir.resolve("ia.sinc"), StandardCharsets.ISO_8859_1);
		Map<String, Integer> changed = new TreeMap<>();
		String fixed = RULE.matcher(text).replaceAll(r -> {
			changed.merge(r.group(2), 1, Integer::sum);
			return Matcher.quoteReplacement(r.group(1));
		});
		if (changed.isEmpty()) {
			println("Nothing to change: this Ghidra is already corrected.");
			return;
		}
		println(changed.values().stream().mapToInt(i -> i).sum() + " definitions of " + changed.size() +
			" instructions " + (apply ? "to correct: " : "would be corrected: ") + String.join(" ", changed.keySet()));
		if (!apply) return;

		// Compile a copy first, so that a failure leaves the installation as it is
		Path tmp = Files.createTempDirectory("sse-fix");
		try {
			try (DirectoryStream<Path> sources = Files.newDirectoryStream(dir, "*.{sinc,slaspec}")) {
				for (Path p : sources) Files.copy(p, tmp.resolve(p.getFileName()));
			}
			Files.writeString(tmp.resolve("ia.sinc"), fixed, StandardCharsets.ISO_8859_1);
			for (String name : List.of("x86", "x86-64")) {
				monitor.checkCancelled();
				monitor.setMessage("Compiling " + name);
				Path sla = tmp.resolve(name + ".sla");
				int result = SleighCompileLauncher.launchCompile(SleighCompileOptions.parse(
					new String[] { tmp.resolve(name + ".slaspec").toString(), sla.toString() }));
				if (result != 0 || !Files.exists(sla)) {
					printerr(name + " did not compile (see the log). Nothing was changed.");
					return;
				}
			}
			for (String f : FILES)
				if (!Files.exists(orig(dir, f))) Files.copy(dir.resolve(f), orig(dir, f));
			install(dir, tmp::resolve);
		}
		finally {
			FileUtilities.deleteDir(tmp.toFile());
		}
		println("Corrected. Restart Ghidra to use it; programs need no new analysis.");
	}

	private void restore(Path dir) throws IOException {
		for (String f : FILES) {
			if (!Files.exists(orig(dir, f))) {
				println("Nothing to restore: no " + orig(dir, f));
				return;
			}
		}
		install(dir, f -> orig(dir, f));
		println("Original files restored. Restart Ghidra.");
	}

	/** Replaces all three files. If one cannot be written, puts back what was there before. */
	private void install(Path dir, Function<String, Path> source) throws IOException {
		Map<String, byte[]> before = new LinkedHashMap<>();
		for (String f : FILES) before.put(f, Files.readAllBytes(dir.resolve(f)));
		try {
			// ia.sinc comes first: Ghidra recompiles a language that is older than its source
			for (String f : FILES) Files.write(dir.resolve(f), Files.readAllBytes(source.apply(f)));
		}
		catch (IOException e) {
			for (var b : before.entrySet()) {
				try {
					Files.write(dir.resolve(b.getKey()), b.getValue());
				}
				catch (IOException e2) {
					printerr("could not put back " + b.getKey() + ": " + e2);
				}
			}
			throw new IOException("Cannot write to " + dir + ". Run Ghidra with write access to its folder.", e);
		}
	}

	private static Path orig(Path dir, String name) {
		return dir.resolve(name + ".orig");
	}
}
