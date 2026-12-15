package cruise;
import java.util.*;
import java.nio.file.*;
import java.io.*;

record Plans(Path dir){
    Path save(List<String> points)throws IOException{
        if(points.size()<2 || points.size()>512)throw new IOException("Draw a start and a landing point");
        Files.createDirectories(dir);
        return Files.write(dir.resolve("Flight-"+System.currentTimeMillis()+".txt"),points,StandardOpenOption.CREATE_NEW);
    }
    List<Path> list()throws IOException{
        if(!Files.isDirectory(dir))return List.of();
        try(var files=Files.list(dir)){
            return files.filter(p->p.getFileName().toString().matches("Flight-[0-9]+[.]txt")).sorted(Comparator.reverseOrder()).toList();
        }
    }
    List<int[]> read(Path file)throws IOException{
        if(Files.size(file)>16384)throw new IOException("Plan too large");
        List<int[]> result=new ArrayList<>();
        for(String row:Files.readAllLines(file)){
            String[] pair=row.split(",");
            if(pair.length!=2)throw new IOException("Invalid plan");
            int x=Integer.parseInt(pair[0]),z=Integer.parseInt(pair[1]);
            if(Math.abs((long)x)>29999984 || Math.abs((long)z)>29999984)throw new IOException("Outside world");
            result.add(new int[]{x,z});
        }
        if(result.size()<2 || result.size()>512)throw new IOException("Invalid plan length");
        return result;
    }
}
