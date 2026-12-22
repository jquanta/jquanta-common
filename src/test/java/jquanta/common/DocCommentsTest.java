package jquanta.common;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/// Every public part of the library has a comment, so that the Javadoc stays complete.
///
/// `@param` and `@return` are not needed: often the name says it already. A method that overrides another one gets
/// the comment of that one, just like in the Javadoc. Every JQuanta library has this same test.
public class DocCommentsTest {

    @Test
    public void testEveryPublicPartHasAComment() throws IOException {
        List<String> missing = missingComments(Path.of("src/main/java").toAbsolutePath());
        assertTrue(missing.isEmpty(), () -> missing.size() + " public parts have no comment:\n"
                + String.join("\n", missing));
    }

    private static List<String> missingComments(Path sources) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, null);
                Stream<Path> walk = Files.walk(sources)) {
            List<Path> javaFiles = walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
            JavacTask task = (JavacTask) compiler.getTask(null, files, null,
                    List.of("-proc:none", "-classpath", System.getProperty("java.class.path")), null,
                    files.getJavaFileObjectsFromPaths(javaFiles));
            Check check = new Check(sources, DocTrees.instance(task), task.getElements(), task.getTypes());
            Set<PackageElement> packages = new LinkedHashSet<>();
            for (Element element : task.analyze()) {
                packages.add(check.elements.getPackageOf(element));
                if (element instanceof TypeElement type) {
                    check.type(type);
                }
            }
            for (PackageElement p : packages) {
                check.comment(p);
            }
            return check.missing;
        }
    }

    private record Check(Path sources, DocTrees docs, Elements elements, Types types, List<String> missing) {

        Check(Path sources, DocTrees docs, Elements elements, Types types) {
            this(sources, docs, elements, types, new ArrayList<>());
        }

        void type(TypeElement type) {
            if (!type.getModifiers().contains(Modifier.PUBLIC)) {
                return;
            }
            comment(type);
            for (Element member : type.getEnclosedElements()) {
                if (!member.getModifiers().contains(Modifier.PUBLIC) || member.getKind() == ElementKind.RECORD_COMPONENT) {
                    // The parts of a record are told in the comment of the record itself
                    continue;
                }
                if (member instanceof TypeElement nested) {
                    type(nested);
                } else if (elements.getOrigin(member) == Elements.Origin.MANDATED || docs.getPath(member) == null) {
                    // Made by Java, such as values() of an enum or numerator() of a record. The Javadoc writes their
                    // comment itself. Only a class without a constructor needs one.
                    if (member.getKind() == ElementKind.CONSTRUCTOR && type.getKind() == ElementKind.CLASS) {
                        missing.add(where(type) + ": " + type.getSimpleName()
                                + " has no constructor, so Java makes one without a comment");
                    }
                } else if (!(member instanceof ExecutableElement method && overrides(method, type))) {
                    comment(member);
                }
            }
        }

        void comment(Element element) {
            DocCommentTree doc = docs.getDocCommentTree(element);
            if (doc == null) {
                missing.add(where(element) + ": no comment");
            } else if (doc.getFullBody().isEmpty()) {
                missing.add(where(element) + ": the comment has only tags");
            }
        }

        boolean overrides(ExecutableElement method, TypeElement type) {
            for (TypeMirror superType : types.directSupertypes(type.asType())) {
                TypeElement other = (TypeElement) types.asElement(superType);
                for (ExecutableElement m : ElementFilter.methodsIn(elements.getAllMembers(other))) {
                    if (elements.overrides(method, m, type)) {
                        return true;
                    }
                }
            }
            return false;
        }

        String where(Element element) {
            String name = element instanceof PackageElement || element instanceof TypeElement ? element.toString()
                    : element.getEnclosingElement().getSimpleName() + "." + element;
            TreePath path = docs.getPath(element);
            if (path == null) {
                return name;
            }
            var unit = path.getCompilationUnit();
            long line = unit.getLineMap().getLineNumber(
                    docs.getSourcePositions().getStartPosition(unit, path.getLeaf()));
            return sources.relativize(Path.of(unit.getSourceFile().toUri())).toString().replace('\\', '/') + ":"
                    + line + ": " + name;
        }
    }
}
