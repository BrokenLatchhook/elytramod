package cruise;

import java.util.Locale;

final class Eta {
    private double previous, speed;
    private long time;
    private boolean ready;

    String sample(double distance,long now){
        double seconds=(now-time)/1e9;
        double gain=previous-distance;
        previous=distance;
        time=now;
        if(!ready || seconds<=0 || seconds>3 || gain<=0){
            ready=true;
            speed=0;
            return "--:--";
        }
        double current=gain/seconds;
        speed=speed==0 ? current : speed*0.75+current*0.25;
        if(speed<0.5)return "--:--";
        long t=(long)Math.ceil(Math.max(0,distance-32)/speed);
        return t>=3600 ? String.format(Locale.ROOT,"%d:%02d:%02d",t/3600,t/60%60,t%60)
                       : String.format(Locale.ROOT,"%d:%02d",t/60,t%60);
    }
}
