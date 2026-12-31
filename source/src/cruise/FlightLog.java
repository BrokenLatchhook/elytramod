package cruise;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Every finished flight, one line each, in config/elytra-cruise-flight-log.csv. The file is only ever added
 * to, so it opens in any spreadsheet and a damaged line costs that line alone. Free of game types.
 */
final class FlightLog {
    static final String HEADER="started,place,kind,from x,from z,to x,to z,blocks,seconds,rockets,pitstops,ended";
    private static final DateTimeFormatter WHEN=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm",Locale.ROOT);

    record Entry(String started,String place,String kind,int fromX,int fromZ,int toX,int toZ,int blocks,int seconds,int rockets,int pitstops,String ended){
        Entry{started=Resume.clean(started);place=Resume.clean(place);kind=Resume.clean(kind);ended=Resume.clean(ended);}
        String row(){
            return String.join(",",quote(started),quote(place),quote(kind),""+fromX,""+fromZ,""+toX,""+toZ,""+blocks,""+seconds,""+rockets,""+pitstops,quote(ended));
        }
        /** "3,204 blocks in 2:14 • 36 rockets" */
        String summary(){return FlightLog.blocks(blocks)+" in "+time(seconds)+" • "+plural(rockets,"rocket");}
        /** The entry in a line of the file, or null when the line isn't one. */
        static Entry parse(String row){
            var f=split(row);
            if(f.size()!=12)return null;
            try{
                int[] n=new int[8];
                for(int i=0;i<8;i++)n[i]=Integer.parseInt(f.get(3+i).trim());
                if(n[4]<0 || n[5]<0 || n[6]<0 || n[7]<0)return null;
                return new Entry(f.get(0),f.get(1),f.get(2),n[0],n[1],n[2],n[3],n[4],n[5],n[6],n[7],f.get(11));
            }catch(NumberFormatException e){return null;}
        }
    }
    /** Measures one flight, from takeoff to the stop. */
    static final class Flight {
        /** Steps longer than this are teleports, not flying. */
        static final double JUMP=24;
        final String place;String kind;
        private final LocalDateTime started;
        private final int fromX,fromZ;
        private double x,z,blocks;
        private int held,rockets,ticks;
        private boolean flew;
        int pitstops;
        Flight(String place,String kind,double x,double z,int held,LocalDateTime now){
            this.place=place;this.kind=kind;this.x=x;this.z=z;this.held=held;started=now;
            fromX=(int)Math.floor(x);fromZ=(int)Math.floor(z);
        }
        /** Once a game tick. */
        void tick(double nx,double nz,boolean gliding,int nowHeld){
            ticks++;flew|=gliding;
            double step=Math.hypot(nx-x,nz-z);
            if(step<=JUMP)blocks+=step;
            x=nx;z=nz;
            // Rockets leave one at a time; a whole stack going at once was moved or sold, not fired.
            int gone=held-nowHeld;
            if(gone>0 && gone<=3)rockets+=gone;
            held=nowHeld;
        }
        /** The finished flight, or null if it never left the ground. */
        Entry end(String reason){
            if(!flew)return null;
            return new Entry(WHEN.format(started),place,kind,fromX,fromZ,(int)Math.floor(x),(int)Math.floor(z),(int)Math.round(blocks),ticks/20,rockets,pitstops,reason);
        }
    }
    /** All flights together. */
    record Totals(int flights,long blocks,long seconds,long rockets,int longest){
        /** Rockets for every 1,000 blocks flown. */
        double rate(){return blocks==0?0:rockets*1000.0/blocks;}
    }

    private final Path file;
    private final List<Entry> entries=new ArrayList<>();
    FlightLog(Path file){this.file=file;}
    /** Oldest first. */
    List<Entry> entries(){return Collections.unmodifiableList(entries);}

    void load()throws IOException{
        entries.clear();
        if(!Files.exists(file))return;
        // Not readAllLines: one bad byte must not hide every flight.
        for(String row:new String(Files.readAllBytes(file),StandardCharsets.UTF_8).split("\\R")){
            var entry=Entry.parse(row);
            if(entry!=null)entries.add(entry);
        }
    }
    void add(Entry entry)throws IOException{
        entries.add(entry);
        Files.createDirectories(file.toAbsolutePath().getParent());
        boolean fresh=!Files.exists(file) || Files.size(file)==0;
        Files.writeString(file,(fresh?HEADER+"\n":"")+entry.row()+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
    }
    Totals totals(){
        long blocks=0,seconds=0,rockets=0;int longest=0;
        for(var e:entries){blocks+=e.blocks;seconds+=e.seconds;rockets+=e.rockets;longest=Math.max(longest,e.blocks);}
        return new Totals(entries.size(),blocks,seconds,rockets,longest);
    }

    static String blocks(long n){return String.format(Locale.ROOT,"%,d block%s",n,n==1?"":"s");}
    static String plural(long n,String what){return String.format(Locale.ROOT,"%,d %s%s",n,what,n==1?"":"s");}
    /** 2:14, or 1:02:14 from an hour up. */
    static String time(long seconds){
        long h=seconds/3600,m=seconds/60%60,s=seconds%60;
        return h>0?String.format(Locale.ROOT,"%d:%02d:%02d",h,m,s):String.format(Locale.ROOT,"%d:%02d",m,s);
    }
    private static String quote(String s){return '"'+s.replace("\"","\"\"")+'"';}
    /** The fields of a CSV line. */
    private static List<String> split(String row){
        var out=new ArrayList<String>();var field=new StringBuilder();boolean quoted=false;
        for(int i=0;i<row.length();i++){
            char c=row.charAt(i);
            if(quoted){
                if(c!='"')field.append(c);
                else if(i+1<row.length() && row.charAt(i+1)=='"'){field.append('"');i++;}
                else quoted=false;
            }else if(c=='"')quoted=true;
            else if(c==','){out.add(field.toString());field.setLength(0);}
            else field.append(c);
        }
        out.add(field.toString());
        return out;
    }
}
