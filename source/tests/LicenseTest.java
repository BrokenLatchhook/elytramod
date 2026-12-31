package cruise;

import java.io.File;
import java.net.*;
import java.nio.file.*;

/** The license text in the code is LICENSE.md, word for word. Arguments: LICENSE.md, then the built jars. */
public class LicenseTest {
    public static void main(String[] args)throws Exception{
        byte[] want=Files.readAllBytes(Path.of(args[0]));
        for(int i=1;i<args.length;i++){
            // Read without running the classes: they need the game.
            try(var in=new URLClassLoader(new URL[]{new File(args[i]).toURI().toURL()},null)){
                for(String name:new String[]{"Cruise","Rules","Descent"}){
                    byte[] code;
                    try(var file=in.getResourceAsStream("cruise/"+name+".class")){code=file.readAllBytes();}
                    boolean found=false;
                    for(int a=0;!found && a+want.length<=code.length;a++)found=java.util.Arrays.equals(code,a,a+want.length,want,0,want.length);
                    if(!found)throw new AssertionError(args[i]+": "+name+" doesn't hold LICENSE.md");
                }
            }
            System.out.println("License checks passed: "+args[i]);
        }
    }
}
