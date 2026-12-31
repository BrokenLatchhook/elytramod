package cruise;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/**
 * Desktop notifications, through the tool each system already has. The game can't use Java's own (it runs
 * without AWT), and 26.3 no longer ships the library the older versions had for it. Free of game types.
 */
final class Notify {
    private Notify(){}
    static final String APP="Elytra Cruise";
    /** Starts them in order, never on the game's thread, and without waiting for the one before to finish. */
    private static final ExecutorService QUEUE=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"Cruise notifications");t.setDaemon(true);return t;
    });

    /** Shows a notification. If the system can't, the reason goes to the game log. */
    static void send(String title,String text){
        String a=plain(title,80),b=plain(text,220);
        QUEUE.execute(()->{
            try{
                var run=new ProcessBuilder(command(System.getProperty("os.name",""),a,b))
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
                run.environment().put("CRUISE_TITLE",a);run.environment().put("CRUISE_TEXT",b);
                var p=run.start();
                p.getOutputStream().close();
                p.onExit().orTimeout(20,TimeUnit.SECONDS).whenComplete((done,late)->{
                    if(late!=null){p.destroy();System.err.println("[Cruise] Notification timed out");}
                    else if(done.exitValue()!=0)System.err.println("[Cruise] Notification failed, code "+done.exitValue());
                });
            }catch(IOException e){System.err.println("[Cruise] Notification: "+e.getMessage());}
        });
    }
    /**
     * The command for a system. Title and text can hold names chosen by servers and players, so they are only
     * ever passed as arguments or through the environment, never written into a script.
     */
    static List<String> command(String os,String title,String text){
        os=os.toLowerCase(Locale.ROOT);
        if(os.contains("mac"))return List.of("/usr/bin/osascript",
            "-e","on run argv","-e","display notification (item 2 of argv) with title (item 1 of argv)","-e","end run","--",title,text);
        if(os.contains("win"))return List.of("powershell.exe","-NoProfile","-NonInteractive","-Command",
            "Add-Type -AssemblyName System.Windows.Forms,System.Drawing;"+
            "$n=New-Object System.Windows.Forms.NotifyIcon;$n.Icon=[System.Drawing.SystemIcons]::Information;$n.Visible=$true;"+
            "$n.ShowBalloonTip(8000,$env:CRUISE_TITLE,$env:CRUISE_TEXT,[System.Windows.Forms.ToolTipIcon]::None);"+
            "Start-Sleep -Seconds 9;$n.Dispose()");
        return List.of("notify-send","--app-name="+APP,"--",title,text);
    }
    /** One line without colour codes or control characters, cut to a length, and never empty. */
    static String plain(String s,int max){
        s=s.replaceAll("§.","").replaceAll("[\\p{Cntrl}\\s]+"," ").strip();
        if(s.length()>max)s=s.substring(0,max-1).strip()+"…";
        return s.isEmpty()?APP:s;
    }
}
