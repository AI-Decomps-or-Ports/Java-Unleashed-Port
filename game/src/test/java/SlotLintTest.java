import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.NameExpr;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/**
 * The decomp's slot-lint (its CONTRIBUTING.md, "Naming array slots"; tools/.../SlotLint.java), for
 * the game's own classes here: a numeric literal index into an array named in
 * {@code src/test/resources/slot-lint/slot-arrays.txt} (any field, local or parameter of that name, at
 * any depth of a multi-dimensional access) is allowed only on a line carrying {@code TODO-SLOT} whose
 * slot ({@code File.java, array, index}) is listed in {@code slot-todo.txt}; a listed slot that no
 * marked line uses is stale and fails too. Both lists are the decomp's {@code mappings/} files.
 *
 * <p>It checks the classes in the default package of {@code src/main/java}: the decomp's classes and
 * the port's hooks next to them (ExtrasHooks, AdvanceHooks, HdArtBridge, ...). Port code in named
 * packages ({@code unleashed.*}) cannot see the default package's names and its arrays with these
 * names ({@code box}, {@code out}, ...) are its own, so it is not checked. Run alone with
 * {@code gradle :game:test --tests SlotLintTest}.
 */
public class SlotLintTest {
   private static final File SRC = new File("src/main/java");
   private static final File LISTS = new File("src/test/resources/slot-lint");

   /** A literal-index access: file, line, array name, index, and whether the line is marked. */
   static final class Site {
      final String file;
      final int line;
      final String array;
      final long index;
      final boolean marked;

      Site(String file, int line, String array, long index, boolean marked) {
         this.file = file;
         this.line = line;
         this.array = array;
         this.index = index;
         this.marked = marked;
      }

      String slot() {
         return file + "\t" + array + "\t" + index;
      }
   }

   /** Literal-index accesses into {@code arrays} in one source file, in line order. */
   static List<Site> sites(String fileName, String source, Set<String> arrays) {
      JavaParser parser = new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_8));
      ParseResult<CompilationUnit> r = parser.parse(source);
      if (!r.isSuccessful() || !r.getResult().isPresent()) {
         throw new IllegalArgumentException(fileName + ": does not parse: " + r.getProblems());
      }
      String[] lines = source.split("\n", -1);
      List<Site> out = new ArrayList<>();
      for (ArrayAccessExpr a : r.getResult().get().findAll(ArrayAccessExpr.class)) {
         Expression idx = unwrap(a.getIndex());
         if (!(idx instanceof IntegerLiteralExpr)) {
            continue;
         }
         String name = rootName(a);
         if (name == null || !arrays.contains(name)) {
            continue;
         }
         IntegerLiteralExpr lit = (IntegerLiteralExpr) idx;
         int line = lit.getBegin().get().line;
         out.add(new Site(fileName, line, name, lit.asNumber().longValue(), lines[line - 1].contains("TODO-SLOT")));
      }
      Collections.sort(out, (x, y) -> Integer.compare(x.line, y.line));
      return out;
   }

   private static Expression unwrap(Expression e) {
      while (e instanceof EnclosedExpr) {
         e = ((EnclosedExpr) e).getInner();
      }
      return e;
   }

   /** Simple name of the array an access (possibly nested: a[i][2]) reads from, or null. */
   static String rootName(ArrayAccessExpr a) {
      Expression e = unwrap(a.getName());
      while (e instanceof ArrayAccessExpr) {
         e = unwrap(((ArrayAccessExpr) e).getName());
      }
      if (e instanceof NameExpr) {
         return ((NameExpr) e).getNameAsString();
      }
      if (e instanceof FieldAccessExpr) {
         return ((FieldAccessExpr) e).getNameAsString();
      }
      return null;
   }

   private static List<String> lines(File f) throws IOException {
      return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
   }

   /** Every problem: unnamed slots, marked slots missing from the list, stale list entries. */
   static List<String> problems(File srcDir, File arraysFile, File todoFile) throws IOException {
      Set<String> arrays = new LinkedHashSet<>();
      for (String l : lines(arraysFile)) {
         l = l.trim();
         if (!l.isEmpty() && !l.startsWith("#")) {
            arrays.add(l);
         }
      }
      List<String> problems = new ArrayList<>();
      List<String> allowed = new ArrayList<>();
      int n = 0;
      for (String l : lines(todoFile)) {
         n++;
         if (l.trim().isEmpty() || l.startsWith("#")) {
            continue;
         }
         String[] f = l.split("\t");
         if (f.length < 4 || f[3].trim().isEmpty() || !f[2].trim().matches("-?\\d+")) {
            problems.add(todoFile.getName() + ":" + n + ": expected File.java<TAB>array<TAB>index<TAB>what is known");
            continue;
         }
         String slot = f[0].trim() + "\t" + f[1].trim() + "\t" + Long.parseLong(f[2].trim());
         if (allowed.contains(slot)) {
            problems.add(todoFile.getName() + ":" + n + ": duplicate entry");
         }
         allowed.add(slot);
      }
      File[] files = srcDir.listFiles((d, name) -> name.endsWith(".java"));
      Arrays.sort(files);
      Set<String> used = new HashSet<>();
      for (File p : files) {
         String source = new String(Files.readAllBytes(p.toPath()), StandardCharsets.UTF_8);
         for (Site s : sites(p.getName(), source, arrays)) {
            if (s.marked && allowed.contains(s.slot())) {
               used.add(s.slot());
               continue;
            }
            problems.add(s.file + ":" + s.line + ": " + s.array + "[" + s.index + "] "
                  + (s.marked ? "is marked TODO-SLOT but not listed in " + todoFile.getName()
                        : "is a numbered slot: name it, or mark it TODO-SLOT and list it"));
         }
      }
      for (String a : allowed) {
         if (!used.contains(a)) {
            problems.add(todoFile.getName() + ": stale entry (no TODO-SLOT line uses it): " + a.replace('\t', ' '));
         }
      }
      return problems;
   }

   @Test
   public void everyNumberedSlotOfTheGameIsNamedOrListed() throws IOException {
      List<String> p = problems(SRC, new File(LISTS, "slot-arrays.txt"), new File(LISTS, "slot-todo.txt"));
      assertTrue(p.size() + " problem(s):\n" + String.join("\n", p), p.isEmpty());
   }

   @Test
   public void findsLiteralIndexesOnlyInCode() {
      String src = String.join("\n",
            "class A {",
            "   static final int SLOT_X = 2;",
            "   int[] params; int[][] rows; int[] other;",
            "   /** Javadoc mentioning params[7] is not code. */",
            "   int f(A a, int i) {",
            "      // params[8] in a comment",
            "      int x = params[SLOT_X] + a.params[3] + rows[i][1] + other[4];",
            "      x += ((params))[i];",
            "      return x + params[5]; // TODO-SLOT: written once, never read",
            "   }",
            "}", "");
      List<Site> s = sites("A.java", src, new HashSet<>(Arrays.asList("params", "rows")));
      assertEquals(3, s.size());
      assertEquals("params", s.get(0).array);
      assertEquals(3, s.get(0).index);
      assertEquals("rows", s.get(1).array);
      assertEquals(1, s.get(1).index);
      assertEquals(5, s.get(2).index);
      assertTrue(s.get(2).marked);
   }

   /** Lists the problems (for naming work): run from the game module's directory. */
   public static void main(String[] args) throws IOException {
      for (String p : problems(SRC, new File(LISTS, "slot-arrays.txt"), new File(LISTS, "slot-todo.txt"))) {
         System.out.println(p);
      }
   }
}
