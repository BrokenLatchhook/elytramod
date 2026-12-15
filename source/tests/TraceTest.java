package cruise;
class TraceTest{
 public static void main(String[] args){
    for(int i=0;i<=600;i++)assert Rules.cruiseHeight(i/600.0)==100+i;
    assert Rules.cruiseHeight(-1)==100 && Rules.cruiseHeight(2)==700;
    Trace.on=true;
    Trace.begin(0,0,54,true);
    int k=Corridor.direction((x,z)->64,0,0,64,320);
    assert k==0 && Trace.paths==1;
    Trace.pad(0,0,4);Trace.pad(0,0,6);
    assert Trace.pixel(64+64*129)==Trace.colors[6];
    assert Trace.spots==1;
    Trace.site(0,0,64,6);
    Trace.site(2,3,70,4);
    int[] seen=new int[3];
    Trace.draw((a,b,c,x,y,z,color)->{
        if(color==Trace.colors[6] && y-b>17)seen[0]++;
        if(color==Trace.colors[3] && b>y)seen[1]++;
        if(color==Trace.colors[4] && b>70 && b<71)seen[2]++;
    });
    assert seen[0]==1 && seen[1]>0 && seen[2]==4;
    Trace.begin(2,3,54,true);
    assert Trace.sites.isEmpty() && Trace.chosen.isEmpty();
    new LowRoute(200).choose((x,z)->Math.abs(x)<4 && z>45?250:64,0,200,0,1.6f,0,0);
    assert Trace.paths>1;
    Trace.begin(0,0,14,false);
    var n=Nav.climb((x,y,z,h)->y+h<8 || Math.abs(z)>1,0,0,0,0,0,0);
    assert n!=null&&Trace.paths>0;
    System.out.println("HUD paths, selected site, obstacles and climb overlays passed");
 }
}
