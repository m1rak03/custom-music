import javax.tools.*;
import com.sun.source.util.*;
import java.nio.file.*;
import java.util.*;
public class JavaSyntaxScan {
 public static void main(String[] args)throws Exception {
  var compiler=ToolProvider.getSystemJavaCompiler();var diagnostics=new DiagnosticCollector<JavaFileObject>();
  try(var fm=compiler.getStandardFileManager(diagnostics,Locale.ROOT,java.nio.charset.StandardCharsets.UTF_8)) {
   var paths=Files.walk(Path.of("src")).filter(p->p.toString().endsWith(".java")).toList();
   var units=fm.getJavaFileObjectsFromPaths(paths);
   var task=(JavacTask)compiler.getTask(null,fm,diagnostics,List.of("-source","21","-proc:none"),null,units);
   task.parse();
   var errors=diagnostics.getDiagnostics().stream().filter(d->d.getKind()==Diagnostic.Kind.ERROR).toList();
   for(var e:errors)System.err.println(e);
   if(!errors.isEmpty())System.exit(1);
   System.out.println("PASS: parsed "+paths.size()+" Java files");
  }
 }
}
