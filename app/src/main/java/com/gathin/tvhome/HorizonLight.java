package com.gathin.tvhome;

import static com.gathin.tvhome.HorizonState.*;

/** Local reflections for the wallpaper only. The rest of the chrome keeps its own palette. */
final class HorizonLight {
    int hue=MINT,line=MINT;
    float amount,center=320;
    private int goalHue=MINT,goalLine=MINT;
    private float goalAmount,goalCenter=320;
    private float startAmount,startCenter;
    private int startLine,startHue;

    static int pigment(Item item) {
        switch(item.key){
            case YT:case "ru.sberdevices.startube":return 0xffff1026;
            case "ru.kinopoisk.tv":return 0xffff570a;
            case "ru.more.play":return 0xff9030ff;
            case "org.videolan.vlc":return 0xffff9417;
            case "com.zvuk.tvsalute":return 0xff00dc89;
            case "org.xbmc.kodi":return 0xff039ddb;
            case "org.amnezia.vpn":return 0xffffc24a;
            case RHS:return 0xff12eaca;
            case "com.tiktok.tv":return 0xff00dacc;
            default:return item.accent;
        }
    }
    static float tileCenter(int index,int size,boolean expanded){
        if(size<1)return 960;
        float extra=expanded&&size>=5?230:0;
        float pitch=(1774-extra)/size,width=pitch-22+extra;
        return INSET+index*pitch+(expanded&&width>=395?108:width*.5f);
    }
    boolean aim(HorizonState s){
        Item item=s.library&&!s.apps.isEmpty()?s.apps.get(s.appIndex):s.row==1&&!s.library?s.target():null;
        boolean active=item!=null&&!item.key.equals("library")&&s.panel.isEmpty()&&!s.ambient;
        int nextLine=s.accent();
        int nextHue=active?pigment(item):hue;
        float nextAmount=active?(s.cinema?.36f:s.library?.66f:s.quality==0?1f:s.quality==2?.58f:.92f):0;
        float nextCenter=!active?center:s.library?249+355*(s.appIndex%5):tileCenter(s.selected,s.dock.size(),!item.key.equals(RHS));
        if(nextHue==goalHue&&nextLine==goalLine&&nextAmount==goalAmount&&nextCenter==goalCenter)return false;
        startLine=line;startHue=amount==0?nextHue:hue;
        startAmount=amount;startCenter=amount==0?nextCenter:center;
        goalLine=nextLine;goalHue=nextHue;goalAmount=nextAmount;goalCenter=nextCenter;
        return true;
    }
    void at(float t){
        line=HorizonScene.mix(startLine,goalLine,t);
        hue=HorizonScene.mix(startHue,goalHue,t);
        amount=startAmount+(goalAmount-startAmount)*t;
        center=startCenter+(goalCenter-startCenter)*t;
    }
    static final int W=960,H=540;
    // Bake diffuse brightness, the sharp arc and the softer horizon into a single alpha channel.
    // This runs once per decoded wallpaper, never during a focus animation.
    static byte[] material(int[] rgb,boolean astra){
        byte[] out=new byte[W*H];
        for(int i=0;i<out.length;i++){
            int c=rgb[i];
            rgb[i]=((c>>16&255)*3+(c>>8&255)*5+(c&255)*2)/10;
        }
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int i=y*W+x,v=rgb[i];
            int dy=Math.abs(rgb[Math.min(H-1,y+1)*W+x]-rgb[Math.max(0,y-1)*W+x]);
            int dx=Math.abs(rgb[i+(x==W-1?0:1)]-rgb[i-(x==0?0:1)]);
            int ridge=Math.abs(2*v-rgb[Math.min(H-1,y+2)*W+x]-rgb[Math.max(0,y-2)*W+x]);
            int diffuse=Math.max(0,v-12);
            int opacity=Math.min(242,diffuse+Math.max(dx,dy)*4+ridge*4);
            if(astra){
                // Leave the star field still and keep a silver core inside the tinted rim.
                int offset=x-W/2;
                int arc=137+64*offset*offset/(W/2*W/2);
                opacity=opacity*Math.max(0,Math.min(18,y-arc+24))/18;
                if(v>145)opacity=opacity*(365-v)/220;
            }
            out[i]=(byte)opacity;
        }
        return out;
    }
}
