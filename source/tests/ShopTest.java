package cruise;

import java.util.*;

/** Drives Shop through a fake DonutSMP-style /shop and checks the pitstop rules. Run with -ea. */
class ShopTest {
    static Shop.Item item(String id,String name,int n){return new Shop.Item(id,name,n);}
    static Shop.Item pane(String color,String name){return item(color+"_stained_glass_pane",name,1);}
    static final Shop.Item FILL=pane("gray"," ");

    /** Top menu, End, Nether, Gear (optionally two pages), Food, and a confirm screen with amount panes. */
    static final class Donut {
        static final int CLOSED=-1,TOP=0,GEAR=1,FOOD=2,CONFIRM=3,END=4,NETHER=5,GEAR2=6;
        int screen=TOP,back=TOP,amount=1,cancels,confirms,clicks;
        String selling;
        boolean showAmount=true,closeAfterBuy,paged,rocketsOnTop,wrongConfirm;
        final Map<String,Integer> held=new HashMap<>();
        final List<Integer> trail=new ArrayList<>();
        int held(Shop s){int n=0;for(String id:s.wanted)n+=held.getOrDefault(id,0);return n;}
        List<Shop.Item> menu(){
            List<Shop.Item> m=new ArrayList<>(Collections.nCopies(screen==TOP || screen==CONFIRM?27:54,FILL));
            switch(screen){
                case TOP -> {
                    m.set(10,item("end_stone","ᴇɴᴅ",1));
                    m.set(12,item("netherrack","ɴᴇᴛʜᴇʀ",1));
                    m.set(14,item("totem_of_undying","ɢᴇᴀʀ",1));
                    m.set(16,item("cooked_beef","ꜰᴏᴏᴅ",1));
                    m.set(22,item("player_head","ʙᴀʟᴀɴᴄᴇ: $1.2M",1));
                    if(rocketsOnTop)m.set(4,item("firework_rocket","Firework Rocket",64));
                    m.set(18,item("emerald","\u0299\u1d1c\u028f \u0280\u1d00\u0274\u1d0b\ua731",1));
                    m.set(26,item("tripwire_hook","\u1d04\u0280\u1d00\u1d1b\u1d07 \u1d0b\u1d07\u028f\ua731",1));
                }
                case GEAR -> {
                    m.set(10,item("obsidian","ᴏʙꜱɪᴅɪᴀɴ",1));
                    m.set(11,item("end_crystal","ᴇɴᴅ ᴄʀʏꜱᴛᴀʟ",1));
                    m.set(13,item("totem_of_undying","ᴛᴏᴛᴇᴍ",1));
                    m.set(14,item("golden_apple","ɢᴏʟᴅᴇɴ ᴀᴘᴘʟᴇ",1));
                    if(!paged){
                        m.set(15,item("experience_bottle","ᴇxᴘᴇʀɪᴇɴᴄᴇ ʙᴏᴛᴛʟᴇ",1));
                        m.set(16,item("firework_rocket","ꜰɪʀᴇᴡᴏʀᴋ ʀᴏᴄᴋᴇᴛ",1));
                    }else m.set(53,item("arrow","ɴᴇxᴛ ᴘᴀɢᴇ →",1));
                    m.set(49,item("arrow","ʙᴀᴄᴋ",1));
                }
                case GEAR2 -> {
                    m.set(10,item("experience_bottle","Bottle o' Enchanting",1));
                    m.set(45,item("arrow","ᴘʀᴇᴠɪᴏᴜꜱ ᴘᴀɢᴇ",1));
                    m.set(49,item("arrow","ʙᴀᴄᴋ",1));
                }
                case FOOD -> {
                    m.set(10,item("cooked_beef","ꜱᴛᴇᴀᴋ",1));
                    m.set(11,item("golden_carrot","ɢᴏʟᴅᴇɴ ᴄᴀʀʀᴏᴛ",1));
                    m.set(49,item("arrow","ʙᴀᴄᴋ",1));
                }
                case END -> {m.set(10,item("ender_chest","ᴇɴᴅᴇʀ ᴄʜᴇꜱᴛ",1));m.set(49,item("arrow","ʙᴀᴄᴋ",1));}
                case NETHER -> {m.set(10,item("blaze_rod","ʙʟᴀᴢᴇ ʀᴏᴅ",1));m.set(49,item("arrow","ʙᴀᴄᴋ",1));}
                case CONFIRM -> {
                    m.set(10,pane("red","ꜱᴇᴛ ᴛᴏ 1"));
                    m.set(11,pane("red","ʀᴇᴍᴏᴠᴇ 10"));
                    m.set(12,pane("red","ʀᴇᴍᴏᴠᴇ 1"));
                    m.set(13,item(wrongConfirm?"obsidian":selling,"x",showAmount?amount:1));
                    m.set(14,pane("lime","ᴀᴅᴅ 1"));
                    m.set(15,pane("lime","ᴀᴅᴅ 10"));
                    m.set(16,pane("lime","ꜱᴇᴛ ᴛᴏ 64"));
                    m.set(21,pane("red","ᴄᴀɴᴄᴇʟ"));
                    m.set(23,pane("lime","ᴄᴏɴꜰɪʀᴍ"));
                }
                default -> {}
            }
            return m;
        }
        void click(int slot){
            clicks++;trail.add(slot);
            var it=menu().get(slot);
            switch(screen){
                case TOP -> {
                    if(slot==4 && rocketsOnTop){held.merge("firework_rocket",64,Integer::sum);return;}
                    screen=switch(slot){case 10->END;case 12->NETHER;case 14->GEAR;case 16->FOOD;default->TOP;};
                }
                case CONFIRM -> {
                    String t=it.text();
                    if(slot==21){cancels++;screen=back;return;}
                    if(slot==23){
                        confirms++;held.merge(wrongConfirm?"obsidian":selling,amount,Integer::sum);
                        screen=closeAfterBuy?CLOSED:back;return;
                    }
                    int r=Shop.after(it,amount);
                    if(r>0 && !it.equals(FILL))amount=r;
                    assert t!=null;
                }
                default -> {
                    if(it.text().startsWith("back")){screen=TOP;return;}
                    if(screen==GEAR && slot==53 && paged){screen=GEAR2;return;}
                    if(screen==GEAR2 && slot==45){screen=GEAR;return;}
                    if(!it.pane() && !it.empty() && !it.id().equals("arrow")){
                        back=screen;screen=CONFIRM;selling=it.id();amount=1;
                    }
                }
            }
        }
    }
    /** The driver's part: menu, decide, click; a closed or REOPEN menu is /shop sent again. */
    static int run(Shop s,Donut d){
        for(int step=0;step<200;step++){
            if(d.screen==Donut.CLOSED){
                if(d.held(s)>=s.want)return Shop.DONE;
                s.reopened();d.screen=Donut.TOP;continue;
            }
            int a=s.next(d.menu(),d.held(s));
            if(a==Shop.DONE || a==Shop.FAIL)return a;
            if(a==Shop.REOPEN){s.reopened();d.screen=Donut.TOP;continue;}
            d.click(a);
        }
        return Shop.WAIT;
    }
    public static void main(String[] args){
        assert Shop.plain("ꜱᴇᴛ ᴛᴏ 64").equals("set to 64");
        assert Shop.plain("§a+10").equals("+10");
        assert Shop.plain("  ʙᴏᴛᴛʟᴇ ᴏ' ᴇɴᴄʜᴀɴᴛɪɴɢ ").equals("bottle o enchanting");
        assert Shop.plain("ᴄᴏɴꜰɪʀᴍ").equals("confirm");
        assert Shop.after(pane("lime","Set to 64"),5)==64 && Shop.after(pane("lime","Add 10"),60)==64;
        assert Shop.after(pane("red","Remove 10"),5)==1 && Shop.after(pane("lime","+1"),3)==4;
        assert Shop.after(pane("lime","16"),1)==16 && Shop.after(item("stone","16",1),1)==-1;
        assert Shop.after(item("experience_bottle","Experience Bottle",1),1)==-1;
        System.out.println("Small-caps names and amount buttons passed");

        var d=new Donut();
        var bottles=Shop.bottles(0);
        assert run(bottles,d)==Shop.DONE;
        assert d.held.get("experience_bottle")==64 && d.cancels==0 && d.confirms==1;
        assert d.trail.equals(List.of(14,15,16,23)):d.trail;
        System.out.println("Bottles: Gear, bottle, Set to 64, Confirm "+d.trail);

        d=new Donut();
        var food=Shop.food(0);
        assert run(food,d)==Shop.DONE;
        assert d.held.get("golden_carrot")==32 && d.cancels==0 && d.confirms==1 && d.clicks<=8:d.trail;
        System.out.println("Food: golden carrots, 32 in "+d.clicks+" clicks "+d.trail);

        d=new Donut();d.showAmount=false;
        assert run(Shop.bottles(0),d)==Shop.DONE && d.held.get("experience_bottle")==64 && d.confirms==1:d.trail;
        System.out.println("Amount not shown on the item: one Set to 64, then Confirm "+d.trail);

        d=new Donut();d.closeAfterBuy=true;d.held.put("firework_rocket",5);
        assert run(Shop.rockets(5),d)==Shop.DONE && d.held.get("firework_rocket")==69 && d.confirms==1:d.trail;
        System.out.println("Menu closed after the purchase: done "+d.trail);

        d=new Donut();d.paged=true;
        assert run(Shop.bottles(0),d)==Shop.DONE && d.held.get("experience_bottle")==64:d.trail;
        assert d.trail.get(0)==14 && d.trail.get(1)==53:d.trail;
        System.out.println("Second Gear page "+d.trail);

        d=new Donut();
        var none=new Shop("elytra",List.of("elytra"),1,List.of("gear"));
        assert run(none,d)==Shop.FAIL && d.confirms==0 && d.cancels==0;
        assert !d.trail.contains(18) && !d.trail.contains(26):d.trail;
        assert none.failure.contains("not found"):none.failure;
        System.out.println("Not sold: tried "+d.trail.size()+" menus, bought nothing • "+none.failure);

        d=new Donut();d.wrongConfirm=true;
        var wrong=Shop.bottles(0);
        assert run(wrong,d)==Shop.FAIL && d.confirms==0 && wrong.failure.contains("another item");
        System.out.println("Confirm screen for another item: left without buying");

        d=new Donut();d.rocketsOnTop=true;d.held.put("firework_rocket",10);
        assert run(Shop.rockets(10),d)==Shop.DONE && d.trail.equals(List.of(4)):d.trail;
        System.out.println("Item in the top menu: one click");

        d=new Donut();d.held.put("experience_bottle",64);
        assert run(Shop.bottles(64),d)==Shop.DONE && d.held.get("experience_bottle")==128 && d.confirms==1;
        d=new Donut();d.held.put("experience_bottle",70);
        assert Shop.bottles(0).next(d.menu(),70)==Shop.DONE && d.clicks==0;
        System.out.println("Shop orders passed");

        assert Pitstop.bottles(0)==0 && Pitstop.bottles(1)==1 && Pitstop.bottles(14)==1 && Pitstop.bottles(15)==2;
        assert Pitstop.bottles(432-40)==28;
        assert Pitstop.due(100,100,20,6,5000)!=null && Pitstop.due(101,100,20,6,5000)==null;
        assert Pitstop.due(100,100,20,6,500)==null;
        assert Pitstop.due(400,100,6,6,5000).startsWith("hunger") && Pitstop.due(400,100,6,0,5000)==null;
        assert Pitstop.due(400,100,6,6,1500)==null;
        assert Pitstop.airworthy(432,100,432) && Pitstop.airworthy(140,100,432) && !Pitstop.airworthy(139,100,432);
        assert Pitstop.airworthy(340,300,432) && !Pitstop.airworthy(339,300,432);
        assert Pitstop.airworthy(190,180,200) && !Pitstop.airworthy(189,180,200);
        assert Pitstop.eat(16,20,20) && !Pitstop.eat(17,20,20) && Pitstop.eat(19,18,20) && !Pitstop.eat(20,10,20);
        System.out.println("Pitstop triggers, bottle counts and repair checks passed");

        // Real dangers only: id, files as a monster, aggressive, slime size.
        assert !Threat.dangerous("iron_golem",false,false,0) && Threat.dangerous("iron_golem",false,true,0);
        assert !Threat.dangerous("enderman",true,false,0) && Threat.dangerous("enderman",true,true,0);
        assert !Threat.dangerous("zombified_piglin",true,false,0) && !Threat.dangerous("wolf",false,false,0);
        assert !Threat.dangerous("spider",true,false,0) && Threat.dangerous("spider",true,true,0);
        assert Threat.dangerous("zombie",true,false,0) && Threat.dangerous("creeper",true,false,0);
        assert Threat.dangerous("phantom",false,false,0) && Threat.dangerous("ghast",false,false,0) && Threat.dangerous("shulker",false,false,0);
        assert Threat.dangerous("hoglin",false,false,0) && Threat.dangerous("magma_cube",false,false,1);
        assert !Threat.dangerous("slime",false,true,1) && Threat.dangerous("slime",false,false,2);
        assert Threat.dangerous("wither",true,false,0) && Threat.boss("ender_dragon") && !Threat.boss("zombie");
        for(String calm:new String[]{"cow","villager","horse","axolotl","snow_golem","llama","goat","dolphin"})
            assert !Threat.dangerous(calm,false,true,0):calm;
        assert !Threat.dangerous("modded_beast",true,false,0) && Threat.dangerous("modded_beast",true,true,0);
        System.out.println("Danger list: golems, endermen and wolves only when aggressive; tiny slimes ignored");
    }
}
