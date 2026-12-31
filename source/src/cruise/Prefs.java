package cruise;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;

/** Flight settings kept between restarts, in config/elytra-cruise-flight.properties. Free of game types. */
record Prefs(int altitude,boolean turbo,boolean riptide,boolean humanize,int restock,int holdRadius,boolean eco,boolean alerts){
    static final Prefs USUAL=new Prefs(320,false,false,false,20,Loiter.USUAL,false,false);

    Prefs{
        altitude=clamp(altitude,100,700);
        restock=clamp(restock,1,999);
        holdRadius=clamp(holdRadius,Loiter.MIN,Loiter.MAX);
    }
    private static int clamp(int v,int min,int max){return Math.max(min,Math.min(max,v));}

    /** Reads the file; a missing file gives the defaults, and so does each missing or unreadable value. */
    static Prefs load(Path file)throws IOException{
        if(!Files.exists(file))return USUAL;
        var p=new Properties();
        try(var in=Files.newBufferedReader(file)){p.load(in);}
        catch(IllegalArgumentException e){throw new IOException("Damaged settings file",e);}
        return new Prefs(number(p,"altitude",USUAL.altitude),flag(p,"turbo"),flag(p,"riptide"),flag(p,"humanize"),
            number(p,"restock",USUAL.restock),number(p,"holdRadius",USUAL.holdRadius),flag(p,"eco"),flag(p,"notifications"));
    }
    void save(Path file)throws IOException{
        var p=new Properties();
        p.setProperty("altitude",""+altitude);
        p.setProperty("turbo",""+turbo);p.setProperty("riptide",""+riptide);p.setProperty("humanize",""+humanize);
        p.setProperty("restock",""+restock);p.setProperty("holdRadius",""+holdRadius);
        p.setProperty("eco",""+eco);p.setProperty("notifications",""+alerts);
        Files.createDirectories(file.toAbsolutePath().getParent());
        try(var out=Files.newBufferedWriter(file)){p.store(out,"Elytra Cruise flight settings");}
    }
    private static boolean flag(Properties p,String key){return "true".equalsIgnoreCase(p.getProperty(key,"").trim());}
    private static int number(Properties p,String key,int usual){
        try{return Integer.parseInt(p.getProperty(key,"").trim());}
        catch(NumberFormatException e){return usual;}
    }
}
