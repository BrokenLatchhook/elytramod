package cruise;
class Test {
    public static void main(String[] args){
        for(int fps:new int[]{30,60,120,144,240}){
            float prev=0;
            for(int frame=0;frame<=fps;frame++){
                double time=frame*20.0/fps;
                float current=((int)time+1)*5;
                float view=Rules.viewAngle(current,current,5,(float)(time%1));
                assert Math.abs(view-time*5)<0.0001;
                if(frame>0)assert Math.abs(view-prev-100f/fps)<0.0001;
                prev=view;
            }
        }
        assert Rules.viewAngle(182,182,4,0.5f)==180;
        assert Rules.viewAngle(-89,-89,-2,0.5f)==-88;
        assert Rules.viewAngle(70,80,5,0.5f)==70;
        assert Rules.viewAngle(32,32,4,0.5f)==30;
        assert Rules.viewAngle(32,32,0,0.5f)==32;
        System.out.println("Camera interpolation at 30–240 FPS, pitch, yaw and camera override checks passed");
        assert Rules.retreatLength(false)==50 && Rules.retreatLength(true)==200;
        assert !Rules.farEnough(49,0,50) && Rules.farEnough(30,40,50);
        float smoothed=0;
        for(int t=0;t<80;t++){
            float next=Rules.flightTurn(t<40?180:-180,smoothed,4);
            assert Math.abs(next)<=4 && Math.abs(next-smoothed)<0.761;
            smoothed=next;
        }
        var aerobatics=new Rules.Show(0,0,75);
        aerobatics.guide(95,180,0,2,-2,0,100);
        assert aerobatics.returning && aerobatics.pitch<=-60 && aerobatics.recovery>0;
        System.out.println("Retreat distances, angular acceleration and Airshow recovery passed");
        for(int n=0;n<10000;n++)assert Rules.continueLanding(true,n);
        assert !Rules.continueLanding(false,4);
        assert Rules.bailoutHeight(0)==1 && Rules.bailoutHeight(1)==150;
        for(int h=1;h<=150;h++){
            assert Rules.bailoutHeight((h-1)/149.0)==h;
            assert !Rules.bailNow(false,h,0.5,-0.2);
            assert Rules.bailNow(true,h,h,-0.2);
            assert !Rules.bailNow(true,h,h+1,-0.2);
        }
        assert Rules.bailNow(true,1,1.1,-0.2);
        System.out.println("All 150 bailout heights, near-touchdown and disabled checks passed");
        var friends=java.util.Set.of("test_friend");
        assert !Rules.retreatFor(true,false,"Test_Friend",friends,0,0);
        assert Rules.retreatFor(true,false,"test_friend2",friends,96*96,20000);
        assert Rules.retreatFor(true,false,"notfriend",friends,20000,96*96);
        assert !Rules.retreatFor(true,false,"notfriend",friends,97*97,97*97);
        assert !Rules.retreatFor(false,false,"notfriend",friends,0,0);
        assert !Rules.retreatFor(true,true,"me",friends,0,0);
        assert !Rules.farEnough(199,0,200) && Rules.farEnough(120,160,200);
        for(int k=0;k<4;k++)assert !Rules.disconnect(true,false,k);
        assert Rules.disconnect(true,false,4) && !Rules.disconnect(true,true,4) && !Rules.disconnect(false,false,4);
        System.out.println("Friend matching, retreat distance and disconnect conditions passed");
        var zones=new java.util.ArrayList<Rules.Exclusion>();
        zones.add(new Rules.Exclusion(0.5,0.5,12));
        assert !Rules.candidate(0,0,0,0,zones);
        assert Rules.candidate(14,0,14,0,zones);
        assert !Rules.candidate(28,28,28,28,zones);
        zones.add(new Rules.Exclusion(12,0,104));
        for(int a=-32;a<=32;a++)for(int b=-32;b<=32;b++)assert !Rules.candidate(a,b,a,b,zones);
        assert Rules.retryLanding(3) && !Rules.retryLanding(4);
        assert Rules.recoverAltitude(319.99,true,true) && !Rules.recoverAltitude(320,true,true);
        assert !Rules.recoverAltitude(250,true,false) && !Rules.recoverAltitude(300,false,true);
        assert Rules.allowCorrection(false,16,true,318) && !Rules.allowCorrection(false,625,true,318);
        System.out.println("Landing exclusions, retry cap and cruise-only altitude recovery passed");
        assert !Rules.deploy(5) && Rules.deploy(6) && !Rules.deploy(7) && Rules.deploy(10);
        assert Rules.retryLaunch(true,3,2) && !Rules.retryLaunch(true,3,3);
        assert !Rules.retryLaunch(false,1,0) && !Rules.retryLaunch(true,26,0);
        for(float start:new float[]{-89,-15,0,45,89}){
            float angle=start,rate=0;
            for(int t=0;t<70;t++){
                float prev=rate;
                rate=Rules.turn(-88-angle,rate,5);
                assert Math.abs(rate)<=5 && Math.abs(rate-prev)<=1.251;
                angle+=rate;
            }
            assert Math.abs(angle+88)<0.1;
        }
        System.out.println("Early deployment, bounded retries and smooth aiming passed");
        for(int a=-180;a<180;a++){
            double r=Math.toRadians(a);
            assert Math.abs(Rules.heading(-Math.sin(r),Math.cos(r))-a)<0.001;
        }
        assert Rules.pitch(-100)==-18 && Rules.pitch(100)==10 && Rules.pitch(0)<0;
        assert Rules.restock(true,false,20,20);
        assert !Rules.restock(true,false,21,20);
        assert !Rules.restock(true,true,19,20);
        assert !Rules.restock(false,false,10,20);
        for(int attempt=0;attempt<4;attempt++){
            assert Rules.retryShop(attempt,false,false)==(attempt<3);
            assert !Rules.retryShop(attempt,true,false);
            assert !Rules.retryShop(attempt,false,true);
        }
        System.out.println("Initial attempt plus 3 retries, delivery and pane stops passed");
        java.util.Set<Integer> normal=new java.util.HashSet<>(),turbo=new java.util.HashSet<>();
        for(int k=0;k<1000;k++){
            int a=Rules.interval(false),b=Rules.interval(true);
            assert a>=28 && a<=36 && b>=15 && b<=21;
            normal.add(a);turbo.add(b);
        }
        assert normal.size()>1 && turbo.size()>1;
        System.out.println("Variable timing bounds passed");
        assert Rules.coastSpeed(true)>Rules.coastSpeed(false);
        assert Rules.consumed(64,63,false) && Rules.consumed(1,0,false);
        assert !Rules.consumed(64,64,false);
        System.out.println("Turbo and selected-stack checks passed");
        for(int k=0;k<54;k++){
            int offer=k;
            assert Rules.firstOffer(54,i->i==offer||i==62)==offer;
        }
        assert Rules.firstOffer(54,i->i==62)==-1;
        assert Rules.firstOffer(54,i->i==2||i==21)==2;
        System.out.println("All 54 Quick Buy positions, missing and duplicate offers passed");
        assert Rules.deposit(54,3,i->true)==84;
        assert Rules.deposit(27,-1,i->i==30)==30;
        assert Rules.deposit(27,-1,i->false)==-1;
        assert Rules.flightPitch(350,360,true)>0;
        assert Rules.flightPitch(321,360,true)<0;
        System.out.println("Chest, inventory placement and descent checks passed");
        assert Rules.allowCorrection(true,90000,true,340);
        assert Rules.allowCorrection(true,90000,false,340);
        assert !Rules.allowCorrection(false,90000,true,340);
        assert Rules.refillTarget(1,4)==1;
        assert Rules.refillTarget(-1,8)==7;
        assert Rules.refillTarget(-1,4)==8;
        System.out.println("Riptide correction and refill targets passed");
        assert Rules.closeCorrection(576,true,320);
        assert !Rules.closeCorrection(577,true,330);
        assert !Rules.closeCorrection(9,false,330);
        assert !Rules.closeCorrection(9,true,319);
        assert Rules.lowTrident(39) && !Rules.lowTrident(40);
        System.out.println("Correction radius, airborne and trident cutoff passed");
        assert Rules.lowWings(39) && Rules.lowWings(40) && !Rules.lowWings(41);
        assert Rules.boost(true,true,0,2,500);
        assert !Rules.boost(false,true,0,2,500);
        assert !Rules.boost(true,false,0,2,500);
        assert !Rules.boost(true,true,-1,2,500);
        assert !Rules.boost(true,true,0,5.12,500);
        assert !Rules.boost(true,true,0,2,120);
        var wet=new Rules.Wet();
        for(int k=1;k<Rules.Wet.STEADY;k++)assert !wet.ready(true,true);
        assert wet.ready(true,true);
        assert !wet.ready(false,true) && !wet.ready(true,true);
        for(int k=0;k<40;k++){assert !wet.ready(true,false);assert !wet.ready(k%2==0,true);}
        assert wet.failed()==40 && wet.failed()==80 && wet.failed()==160;
        for(int k=0;k<10;k++)wet.failed();
        assert wet.failed()==Rules.Wet.MAX;
        wet.launched();assert wet.failed()==40;
        System.out.println("Flickering rain and Riptide backoff passed");
        System.out.println("Durability and Riptide checks passed");
        Eta eta=new Eta();
        assert eta.sample(1252,0).equals("--:--");
        assert eta.sample(1242,500000000L).equals("1:01");
        assert eta.sample(1232,1000000000L).equals("1:00");
        assert eta.sample(1233,1500000000L).equals("--:--");
        assert eta.sample(1232,5500000000L).equals("--:--");
        assert eta.sample(1231.75,6500000000L).equals("--:--");
        eta=new Eta();
        eta.sample(72052,0);
        assert eta.sample(72032,1000000000L).equals("1:00:00");
        System.out.println("ETA checks passed");
        System.out.println("Steering, altitude, restock and menu checks passed");
        var corner=new cruise.api.CruiseApi.Waypoint(29999984,-29999984);
        assert corner.x()==29999984 && corner.z()==-29999984;
        boolean refused=false;
        try{new cruise.api.CruiseApi.Waypoint(30000000,0);}catch(IllegalArgumentException e){refused=true;}
        assert refused;
        refused=false;
        try{cruise.api.CruiseApi.isActive();}catch(IllegalStateException e){refused=true;}
        assert refused && !cruise.api.CruiseApi.isAvailable();
        System.out.println("API argument and readiness checks passed");
    }
}
