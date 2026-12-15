package cruise;

import java.util.*;
import java.util.regex.*;

/**
 * Buys one kind of item through a server's /shop chest menus. Free of game types, so tests drive it
 * with made-up menus.
 *
 * Tuned for DonutSMP, whose /shop is a category menu (End, Nether, Gear, Food), then a category page,
 * then a confirm screen: the item in the middle, red and green panes that change the amount
 * ("Remove 10", "Add 1", "Set to 64"), and Cancel and Confirm panes. It goes by names, never by fixed
 * slots, so a moved item or another server's layout still works, and it reads the small-caps letters
 * DonutSMP writes its names in. It never clicks Cancel or an item it was not asked to buy.
 */
final class Shop {
    /** One menu slot: item id without namespace ("experience_bottle"), display name, stack size. */
    record Item(String id,String name,int count){
        static final Item NONE=new Item("air","",0);
        boolean empty(){return count<=0 || id.equals("air");}
        boolean pane(){return id.endsWith("glass_pane");}
        String text(){return plain(name);}
    }
    /** Results of {@link #next} other than a slot to click. */
    static final int WAIT=-1,DONE=-2,FAIL=-3,REOPEN=-4;

    /** Foods worth buying, best first. */
    static final List<String> FOODS=List.of("golden_carrot","cooked_beef","cooked_porkchop","cooked_mutton",
        "cooked_salmon","baked_potato","bread","cooked_chicken","cooked_cod","carrot","apple");

    static Shop bottles(int have){
        return new Shop("experience bottles",List.of("experience_bottle"),have+64,
            List.of("gear","enchant","xp","exp","misc","util","tool","combat","pvp"));
    }
    static Shop rockets(int have){
        return new Shop("rockets",List.of("firework_rocket"),have+64,
            List.of("gear","firework","rocket","flight","misc","util","combat","pvp","end"));
    }
    static Shop food(int have){
        return new Shop("food",FOODS,have+32,List.of("food","farm","cook"));
    }

    final String label;
    /** Item ids that count, best first. */
    final List<String> wanted;
    /** Done once the player holds this many of the wanted items. */
    final int want;
    /** Words in category names, most likely first. */
    final List<String> hints;
    /** Why the order failed. */
    String failure="";
    /** The last click was Confirm: the driver waits for the items to arrive. */
    boolean confirming;

    private final Set<String> tried=new LinkedHashSet<>();
    private String category="",good="";
    private boolean inside,blind;
    private int pages,offers,purchases,adjusts,steps,expected=-1;

    Shop(String label,List<String> wanted,int want,List<String> hints){
        this.label=label;this.wanted=wanted;this.want=want;this.hints=hints;
    }

    /** The driver sent /shop again: the next menu is the top menu. */
    void reopened(){inside=false;pages=0;}

    /**
     * Decides the click for a menu that has settled.
     *
     * @param menu  the chest's own slots, not the player's inventory
     * @param have  wanted items the player holds now
     * @return the slot to left-click, or DONE, FAIL (see {@link #failure}) or REOPEN (close, send /shop again)
     */
    int next(List<Item> menu,int have){
        confirming=false;
        if(have>=want)return DONE;
        if(steps>=48)return fail("no purchase after "+steps+" menu clicks");
        int confirm=-1,target=-1;
        boolean cancel=false;
        for(var it:menu)cancel|=!it.empty() && (" "+it.text()).contains(" cancel");
        for(int i=0;i<menu.size();i++){
            var it=menu.get(i);
            if(it.empty())continue;
            // A confirm button is a pane, or sits beside Cancel: a "Buy ranks" link in a menu is neither.
            if(confirm<0 && confirms(it) && (it.pane() || cancel))confirm=i;
            if(!it.pane() && wanted.contains(it.id()) &&
               (target<0 || wanted.indexOf(it.id())<wanted.indexOf(menu.get(target).id())))target=i;
        }
        if(confirm>=0){
            if(target<0)return fail("confirm screen for another item");
            int goal=Math.max(1,Math.min(64,want-have));
            int shown=menu.get(target).count();
            // The amount buttons did not change the stack shown: this menu keeps the amount elsewhere.
            if(expected>=0 && shown!=expected)blind=true;
            expected=-1;
            if(!blind && shown!=goal && adjusts<12){
                int b=amount(menu,target,shown,goal);
                if(b>=0){adjusts++;expected=after(menu.get(b),shown);return click(b);}
            }
            if(purchases>=4)return fail("still short after 4 purchases");
            purchases++;adjusts=0;confirming=true;good=category;
            return click(confirm);
        }
        if(target>=0){
            if(offers>=6)return fail("still short after "+offers+" tries");
            offers++;good=category;
            return click(target);
        }
        if(inside){
            int next=-1;
            for(int i=0;i<menu.size() && next<0;i++)if(!menu.get(i).empty() && nextPage(menu.get(i)))next=i;
            if(next>=0 && pages<5){pages++;return click(next);}
            return REOPEN;
        }
        int pick=category(menu);
        if(pick<0)return fail(tried.isEmpty()?"no shop categories":label+" not found in /shop");
        category=menu.get(pick).text();tried.add(category);inside=true;pages=0;
        return click(pick);
    }

    private int click(int slot){steps++;return slot;}
    private int fail(String why){failure=why;return FAIL;}

    private int category(List<Item> menu){
        int best=-1,rank=Integer.MAX_VALUE;
        for(int i=0;i<menu.size();i++){
            var it=menu.get(i);
            if(it.empty() || it.pane())continue;
            String t=it.text();
            if(t.isEmpty() || navigation(t))continue;
            int r;
            if(!good.isEmpty() && t.equals(good))r=-1;
            else if(tried.contains(t))continue;
            else r=hint(t);
            if(r<rank){rank=r;best=i;}
        }
        // Unnamed-for-this categories are a last resort, and only a few of them.
        if(best>=0 && rank>=hints.size() && tried.size()>=6)return -1;
        return best;
    }
    private int hint(String t){
        String words=" "+t+" ";
        for(int k=0;k<hints.size();k++)if(words.contains(" "+hints.get(k)))return k;
        return hints.size();
    }

    private static final List<String> NAVIGATION=List.of("close","exit","back","return","previous","prev","next","page",
        "sell","search","sort","info","balance","help","cancel","confirm","settings","store","rank","vote","discord",
        "crate","key","auction","ah","order","spawner","kit");
    static boolean navigation(String t){
        String words=" "+t+" ";
        for(String w:NAVIGATION)if(words.contains(" "+w))return true;
        return false;
    }
    static boolean nextPage(Item it){
        String t=it.text(),raw=it.name();
        if(t.contains("prev") || t.contains("back"))return false;
        return (" "+t).contains(" next") || raw.contains("→") || raw.contains("»") || raw.contains(">>");
    }
    static boolean confirms(Item it){
        String t=" "+it.text()+" ";
        return t.contains(" confirm") || t.contains(" purchase") || t.startsWith(" buy ") && !AMOUNT.matcher(it.text()).find();
    }

    /** "Set to 64", "Add 10", "+1", "Remove 10", "-1"; a bare number on a pane sets the amount. */
    static final Pattern AMOUNT=Pattern.compile("(?:^| )(set(?: amount)?(?: to)?|add|plus|remove|minus|subtract|take|\\+|-) ?(\\d{1,4})(?: |$)");
    private static final Pattern NUMBER=Pattern.compile("^(\\d{1,4})$");
    /** The amount after clicking b with the shown amount, or -1 when b is no amount button. */
    static int after(Item b,int shown){
        if(b.empty())return -1;
        String t=b.text();
        var m=AMOUNT.matcher(t);
        if(m.find()){
            int n=Integer.parseInt(m.group(2));
            String op=m.group(1);
            if(op.startsWith("set"))return Math.max(1,Math.min(64,n));
            if(op.equals("add") || op.equals("plus") || op.equals("+"))return Math.min(64,shown+n);
            return Math.max(1,shown-n);
        }
        var bare=NUMBER.matcher(t);
        if(b.pane() && bare.find())return Math.max(1,Math.min(64,Integer.parseInt(bare.group(1))));
        return -1;
    }
    /** The amount button that brings the shown amount closest to goal, or -1 when none gets closer. */
    static int amount(List<Item> menu,int target,int shown,int goal){
        int best=-1,gap=Math.abs(goal-shown);
        boolean over=false;
        for(int i=0;i<menu.size();i++){
            if(i==target || confirms(menu.get(i)))continue;
            int r=after(menu.get(i),shown);
            if(r<0)continue;
            int g=Math.abs(goal-r);
            // Equal gaps: prefer staying at or under the goal, so no more is bought than asked.
            if(g<gap || g==gap && best>=0 && over && r<=goal){best=i;gap=g;over=r>goal;}
        }
        return best;
    }

    /** Lower case ASCII words: small caps mapped back, formatting codes and symbols dropped. */
    static String plain(String name){
        var out=new StringBuilder(name.length());
        boolean space=true;
        for(int i=0;i<name.length();i++){
            char c=name.charAt(i);
            if(c=='§'){i++;continue;}
            int k=SMALL.indexOf(c);
            if(k>=0)c=LATIN.charAt(k);
            c=Character.toLowerCase(c);
            boolean keep=c>='a' && c<='z' || c>='0' && c<='9' || c=='+' || c=='-';
            if(keep){out.append(c);space=false;}
            else if(!space){out.append(' ');space=true;}
        }
        int end=out.length();
        while(end>0 && out.charAt(end-1)==' ')end--;
        return out.substring(0,end);
    }
    /** Small-caps letters as name styling plugins write them, and the letters they stand for. */
    private static final String SMALL="ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫꞯʀꜱѕᴛᴜᴠᴡʏᴢ";
    private static final String LATIN="abcdefghijklmnopqqrsstuvwyz";
}
