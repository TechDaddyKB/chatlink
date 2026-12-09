package dev.chatlink.build

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*

/**
 * Switches version blocks in Java sources for the Minecraft version being built.
 *
 * The sources in the repository are written for the newest Minecraft. Code that differs on
 * older versions sits in blocks; the lines of a block that is off are commented out with "//: ":
 *
 *   //? if >=1.21.2 {
 *   level.addFreshEntity(mob);
 *   //?} else {
 *   //: level.addFreshEntityWithPassengers(mob);
 *   //?}
 *
 * Conditions: space-separated terms that must all hold, "||" between alternatives. A term is a
 * comparison (>=1.21.2, <26.1, =1.20.1, !=1.21) or a loader name (fabric, neoforge, forge,
 * common), optionally negated with "!". "//? elif cond {" is supported; blocks nest.
 * Line count never changes, so compiler errors point at the same lines as the source.
 *
 * Renames that apply everywhere (a class renamed by Mojang, say) live in version-renames.txt in
 * the repository root, one per line: "<condition>: OldName => NewName". The source uses the newest
 * name; for versions where the condition holds, whole-word occurrences are replaced.
 */
abstract class VersionBlocks extends DefaultTask {
	@InputDirectory @PathSensitive(PathSensitivity.RELATIVE)
	abstract DirectoryProperty getSource()

	@Input
	abstract Property<String> getMinecraft()

	@Input
	abstract Property<String> getLoader()

	@InputFile @Optional @PathSensitive(PathSensitivity.NONE)
	abstract org.gradle.api.file.RegularFileProperty getRenames()

	@OutputDirectory
	abstract DirectoryProperty getOutput()

	static List<List<String>> renamesFor(File file, String mc, String loader) {
		if (file == null || !file.exists()) return []
		def out = []
		file.eachLine { line ->
			def t = line.trim()
			if (!t || t.startsWith('#')) return
			def m = t =~ /^(.+?):\s*(.+?)\s*=>\s*(.+)$/
			if (!m.matches()) throw new IllegalStateException("version-renames.txt: cannot read: $t")
			if (holds(m.group(1).trim(), mc, loader)) out << [m.group(2), m.group(3)]
		}
		return out
	}

	static String rename(String text, List<List<String>> renames) {
		for (r in renames) {
			def from = java.util.regex.Pattern.quote(r[0])
			if (r[0] =~ /^\w/) from = '\\b' + from
			if (r[0] =~ /\w$/) from = from + '\\b'
			text = text.replaceAll(from, java.util.regex.Matcher.quoteReplacement(r[1]))
		}
		return text
	}

	static int compare(String a, String b) {
		def pa = a.tokenize('.-').collect { it.isInteger() ? it as int : 0 }
		def pb = b.tokenize('.-').collect { it.isInteger() ? it as int : 0 }
		for (int i = 0; i < Math.max(pa.size(), pb.size()); i++) {
			int x = i < pa.size() ? pa[i] : 0, y = i < pb.size() ? pb[i] : 0
			if (x != y) return x <=> y
		}
		return 0
	}

	static boolean holds(String cond, String mc, String loader) {
		cond.split(/\|\|/).any { alt ->
			alt.trim().split(/\s+/).every { term ->
				def m = term =~ /^(>=|<=|>|<|!=|=)(.+)$/
				if (m.matches()) {
					int c = compare(mc, m.group(2))
					switch (m.group(1)) {
						case '>=': return c >= 0
						case '<=': return c <= 0
						case '>': return c > 0
						case '<': return c < 0
						case '=': return c == 0
						default: return c != 0
					}
				}
				if (term.startsWith('!')) return term.substring(1) != loader
				return term == loader
			}
		}
	}

	static String process(String text, String mc, String loader, String where) {
		// Each open block: [taken (some branch already chosen), active (this branch on), parentActive]
		def stack = []
		def out = new StringBuilder()
		int n = 0
		text.eachLine { line ->
			n++
			def t = line.trim()
			def open = t =~ /^\/\/\?\s*if\s+(.+?)\s*\{$/
			def elif = t =~ /^\/\/\?\s*}\s*elif\s+(.+?)\s*\{$/
			def els = t ==~ /^\/\/\?\s*}\s*else\s*\{$/
			def close = t ==~ /^\/\/\?\s*}$/
			boolean on = stack.every { it[1] }
			if (open.matches()) {
				boolean h = holds(open.group(1), mc, loader)
				stack << [h, h]
				out << line << '\n'
			} else if (elif.matches()) {
				if (!stack) throw new IllegalStateException("$where:$n: elif without if")
				def top = stack[-1]
				boolean h = !top[0] && holds(elif.group(1), mc, loader)
				top[1] = h; top[0] = top[0] || h
				out << line << '\n'
			} else if (els) {
				if (!stack) throw new IllegalStateException("$where:$n: else without if")
				def top = stack[-1]
				top[1] = !top[0]; top[0] = true
				out << line << '\n'
			} else if (close) {
				if (!stack) throw new IllegalStateException("$where:$n: } without if")
				stack.removeLast()
				out << line << '\n'
			} else if (!stack) {
				out << line << '\n'
			} else {
				def m = line =~ /^(\s*)\/\/: ?(.*)$/
				String code = m.matches() ? m.group(1) + m.group(2) : line
				if (on) {
					out << code << '\n'
				} else {
					def ind = code =~ /^(\s*)(.*)$/
					ind.matches()
					out << (code.trim() ? ind.group(1) + '//: ' + ind.group(2) : code) << '\n'
				}
			}
		}
		if (stack) throw new IllegalStateException("$where: unclosed version block")
		return out.toString()
	}

	@TaskAction
	void run() {
		def src = source.get().asFile
		def dst = output.get().asFile
		dst.deleteDir()
		def renameList = renamesFor(renames.getOrNull()?.asFile, minecraft.get(), loader.get())
		src.eachFileRecurse { f ->
			if (!f.isFile()) return
			def rel = src.toPath().relativize(f.toPath()).toString()
			def target = new File(dst, rel)
			target.parentFile.mkdirs()
			if (f.name.endsWith('.java')) {
				target.text = rename(process(f.getText('UTF-8'), minecraft.get(), loader.get(), rel), renameList)
			} else {
				target.bytes = f.bytes
			}
		}
	}
}
